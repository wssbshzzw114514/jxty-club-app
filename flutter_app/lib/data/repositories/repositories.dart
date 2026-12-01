// 仓储装配层：按数据模式（自动探测 / 仅离线 / 仅联网）选择 mock / api 数据源实现
// 说明：各 DataSource 抽象接口即仓储边界，viewmodels 仅依赖抽象接口
import 'package:dio/dio.dart';

import '../../core/api_client.dart';
import '../../core/local_store.dart';
import '../../core/session.dart';
import '../datasources/admin_account_datasource.dart';
import '../datasources/apply_datasources.dart';
import '../datasources/browse_datasources.dart';
import '../datasources/manage_datasources.dart';

class Repos {
  static late final AuthDataSource auth;
  static late final HomeDataSource home;
  static late final ClubDataSource club;
  static late final NewsDataSource news;
  static late final SignupDataSource signup;
  static late final NotificationDataSource notification;
  static late final StatsDataSource stats;
  static late final TeamApplyDataSource teamApply;
  static late final RosterDataSource roster;
  static late final TeacherDataSource teacher;
  static late final AttendanceDataSource attendance;
  static late final LeaveDataSource leave;
  static late final ReportDataSource report;
  static late final ConfigDataSource config;
  /// v1.2 管理员账号与权限（仅超管）
  static late final AdminAccountDataSource adminAccount;
  /// v1.3 加入/退出社团申请
  static late final JoinApplyDataSource joinApply;
  static late final QuitApplyDataSource quitApply;

  /// 当前实际生效的数据源是否为离线内置测试数据
  static bool isOffline = false;

  static Future<void> init() async {
    final mode = Session.dataMode;

    if (mode == 'online') {
      isOffline = false;
      _installApi();
      return;
    }

    // 离线（含 auto 探测失败）必须先加载种子/持久化数据，否则重置与写操作无数据可用
    await LocalStore.instance.init();

    if (mode == 'offline') {
      isOffline = true;
      _installMock();
      return;
    }

    // auto：短超时探测后端，通 → API，不通 → 离线 mock
    final reachable = await _probeBackend();
    isOffline = !reachable;
    if (reachable) {
      _installApi();
    } else {
      _installMock();
    }
  }

  /// 探测后端是否可达；任何异常都视为不通
  static Future<bool> _probeBackend() async {
    try {
      final dio = Dio(BaseOptions(
        connectTimeout: const Duration(milliseconds: 2500),
        receiveTimeout: const Duration(milliseconds: 2500),
      ));
      final res = await dio.get<dynamic>(
          '${Session.apiBase}/api/auth/providers');
      final code = res.statusCode ?? 0;
      return code >= 200 && code < 300;
    } catch (_) {
      return false;
    }
  }

  static void _installMock() {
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
  }

  static void _installApi() {
    final api = ApiClient();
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
  }
}
