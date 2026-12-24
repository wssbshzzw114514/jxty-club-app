// 仓储装配层：按数据模式（自动探测 / 仅离线 / 仅联网）选择 mock / api 数据源实现
// 说明：各 DataSource 抽象接口即仓储边界，viewmodels 仅依赖抽象接口
//
// v1.7 起装配结果可以重装：改完服务器地址后调用 reload() 会重新探测并替换全部数据源，
// 不需要杀进程重启；探测失败也不再静默回落到内置数据，而是把原因交回给界面显示。
import 'package:dio/dio.dart';

import '../../core/api_client.dart';
import '../../core/app_log.dart';
import '../../core/local_store.dart';
import '../../core/session.dart';
import '../datasources/admin_account_datasource.dart';
import '../datasources/apply_datasources.dart';
import '../datasources/browse_datasources.dart';
import '../datasources/manage_datasources.dart';
import '../datasources/v110_datasources.dart';

/// 后端探测结果：成功时带服务端版本，失败时带可读原因
class ProbeResult {
  final bool ok;
  final String apiBase;
  final int? statusCode;
  final String? version;
  final String? error;

  const ProbeResult({
    required this.ok,
    required this.apiBase,
    this.statusCode,
    this.version,
    this.error,
  });

  /// 给用户看的一句话
  String get message {
    if (ok) {
      return version == null || version!.isEmpty
          ? '已连接服务端'
          : '已连接服务端 v$version';
    }
    return error ?? '连接失败';
  }

  @override
  String toString() => 'ProbeResult(ok=$ok, apiBase=$apiBase, error=$error)';
}

class Repos {
  static late AuthDataSource auth;
  static late HomeDataSource home;
  static late ClubDataSource club;
  static late NewsDataSource news;
  static late SignupDataSource signup;
  static late NotificationDataSource notification;
  static late StatsDataSource stats;
  static late TeamApplyDataSource teamApply;
  static late RosterDataSource roster;
  static late TeacherDataSource teacher;
  static late AttendanceDataSource attendance;
  static late LeaveDataSource leave;
  static late ReportDataSource report;
  static late ConfigDataSource config;
  /// v1.2 管理员账号与权限（仅超管）
  static late AdminAccountDataSource adminAccount;
  /// v1.3 加入/退出社团申请
  static late JoinApplyDataSource joinApply;
  static late QuitApplyDataSource quitApply;

  /// v1.10 追平服务端 v1.9~v1.12.2 的能力
  static late RosterV110DataSource rosterV110;
  static late OrgV110DataSource orgV110;
  static late AttendanceV110DataSource attendanceV110;
  static late ReportV110DataSource reportV110;
  static late ConfigV110DataSource configV110;

  /// 当前实际生效的数据源是否为离线内置测试数据
  static bool isOffline = false;

  /// 最近一次探测结果（登录页/设置页用来显示"为什么连不上"）
  static ProbeResult? lastProbe;

  /// 是否已经装配过（未装配时不能访问上面的仓储）
  static bool _installed = false;

  static bool get installed => _installed;

  /// 首次装配：按当前设置选择数据源
  static Future<void> init() async {
    await reload();
  }

  /// 重新装配全部数据源，并返回本次探测结果
  ///
  /// - `online`：只连服务器，连不上就报错，不回落内置数据
  /// - `offline`：只用内置测试数据
  /// - `auto`：探测服务器，通则联网，不通则离线（结果会写入 [lastProbe] 供界面提示）
  static Future<ProbeResult> reload() async {
    final mode = Session.dataMode;
    final apiBase = Session.apiBase;
    if (mode == 'online') {
      final probe = await probeBackend();
      lastProbe = probe;
      isOffline = false;
      _installApi();
      AppLog.i('Repos', '数据源已装配 mode=online apiBase=$apiBase 探测=${probe.ok ? '成功 v${probe.version ?? '-'}' : '失败 ${probe.error}'}');
      return probe;
    }

    // 离线（含 auto 探测失败）必须先加载种子/持久化数据，否则重置与写操作无数据可用
    await LocalStore.instance.init();

    if (mode == 'offline') {
      final probe = ProbeResult(ok: false, apiBase: apiBase, error: '当前为离线演示模式');
      lastProbe = probe;
      isOffline = true;
      _installMock();
      AppLog.i('Repos', '数据源已装配 mode=offline apiBase=$apiBase（内置演示数据）');
      return probe;
    }

    final probe = await probeBackend();
    lastProbe = probe;
    isOffline = !probe.ok;
    if (probe.ok) {
      _installApi();
    } else {
      _installMock();
    }
    AppLog.i('Repos', '数据源已装配 mode=auto apiBase=$apiBase 实际=${isOffline ? '离线演示' : '联网'} 探测=${probe.ok ? '成功 v${probe.version ?? '-'}' : '失败 ${probe.error}'}');
    return probe;
  }

  /// 探测后端是否可达，并把失败原因结构化
  static Future<ProbeResult> probeBackend({String? apiBase, int timeoutMs = 4000}) async {
    final base = (apiBase ?? Session.apiBase).trim();
    if (base.isEmpty) {
      return const ProbeResult(ok: false, apiBase: '', error: '还没有填写服务器地址');
    }
    if (!base.startsWith('http://') && !base.startsWith('https://')) {
      return ProbeResult(ok: false, apiBase: base, error: '地址需以 http:// 或 https:// 开头');
    }
    try {
      final dio = Dio(BaseOptions(
        connectTimeout: Duration(milliseconds: timeoutMs),
        receiveTimeout: Duration(milliseconds: timeoutMs),
      ));
      final res = await dio.get<dynamic>('$base/api/auth/providers');
      final code = res.statusCode ?? 0;
      if (code < 200 || code >= 300) {
        return ProbeResult(
          ok: false,
          apiBase: base,
          statusCode: code,
          error: '服务端返回 HTTP $code',
        );
      }
      String? version;
      final data = res.data;
      if (data is Map && data['data'] is Map) {
        final v = (data['data'] as Map)['version'];
        if (v != null) version = v.toString();
      }
      AppLog.i('Repos', '探测后端成功 base=$base 服务端版本=${version ?? '未知'}');
      return ProbeResult(ok: true, apiBase: base, statusCode: code, version: version);
    } on DioException catch (e) {
      final reason = _describeDioError(e);
      AppLog.w('Repos', '探测后端失败 base=$base 原因=$reason type=${e.type.name} status=${e.response?.statusCode ?? '-'}');
      return ProbeResult(
        ok: false,
        apiBase: base,
        statusCode: e.response?.statusCode,
        error: reason,
      );
    } catch (e) {
      AppLog.w('Repos', '探测后端失败 base=$base 原因=$e');
      return ProbeResult(ok: false, apiBase: base, error: '连接失败：$e');
    }
  }

  static String _describeDioError(DioException e) {
    switch (e.type) {
      case DioExceptionType.connectionTimeout:
      case DioExceptionType.sendTimeout:
      case DioExceptionType.receiveTimeout:
        return '连接超时：手机与服务器是否在同一网络？地址是否正确？';
      case DioExceptionType.connectionError:
        return '无法连接该地址：请确认服务端已启动、端口已放行';
      case DioExceptionType.badResponse:
        final code = e.response?.statusCode;
        if (code == 404) {
          return '地址可达但没有这个接口（HTTP 404），请确认地址末尾不要多写路径';
        }
        return '服务端返回 HTTP ${code ?? '未知'}';
      case DioExceptionType.cancel:
        return '请求已取消';
      default:
        return '网络错误：${e.message ?? '请检查连接'}';
    }
  }

  static void _installMock() {
    _installed = true;
    // v2.2.2 F-02：离线演示模式不显示"无法连接服务器"横幅，且不走在线密码校验
    ApiClient.connectionProblem.value = null;
    apiClient = null;
    auth = AuthMockDataSource();
    home = HomeMockDataSource();
    club = ClubMockDataSource();
    news = NewsMockDataSource();
    signup = SignupMockDataSource();
    notification = NotificationMockDataSource();
    stats = StatsMockDataSource();
    teamApply = TeamApplyMockDataSource();
    roster = RosterMockDataSource();
    teacher = TeacherMockDataSource();
    attendance = AttendanceMockDataSource();
    leave = LeaveMockDataSource();
    report = ReportMockDataSource();
    config = ConfigMockDataSource();
    adminAccount = AdminAccountMockDataSource();
    joinApply = JoinApplyMockDataSource();
    quitApply = QuitApplyMockDataSource();
    rosterV110 = RosterV110MockDataSource(LocalStore.instance);
    orgV110 = OrgV110MockDataSource(LocalStore.instance);
    attendanceV110 = AttendanceV110MockDataSource(LocalStore.instance);
    reportV110 = ReportV110MockDataSource(LocalStore.instance);
    configV110 = ConfigV110MockDataSource(LocalStore.instance);
  }

  /// 当前使用的 API 客户端（离线模式下为 null）。
  /// 高危操作确认需要调 /api/user/verify-password 校验密码，用它发请求。
  static ApiClient? apiClient;

  static void _installApi() {
    _installed = true;
    final api = ApiClient();
    apiClient = api;
    auth = AuthApiDataSource(api);
    home = HomeApiDataSource(api);
    club = ClubApiDataSource(api);
    news = NewsApiDataSource(api);
    signup = SignupApiDataSource(api);
    notification = NotificationApiDataSource(api);
    stats = StatsApiDataSource(api);
    teamApply = TeamApplyApiDataSource(api);
    roster = RosterApiDataSource(api);
    teacher = TeacherApiDataSource(api);
    attendance = AttendanceApiDataSource(api);
    leave = LeaveApiDataSource(api);
    report = ReportApiDataSource(api);
    config = ConfigApiDataSource(api);
    adminAccount = AdminAccountApiDataSource(api);
    joinApply = JoinApplyApiDataSource(api);
    quitApply = QuitApplyApiDataSource(api);
    rosterV110 = RosterV110ApiDataSource(api);
    orgV110 = OrgV110ApiDataSource(api);
    attendanceV110 = AttendanceV110ApiDataSource(api);
    reportV110 = ReportV110ApiDataSource(api);
    configV110 = ConfigV110ApiDataSource(api);
  }
}
