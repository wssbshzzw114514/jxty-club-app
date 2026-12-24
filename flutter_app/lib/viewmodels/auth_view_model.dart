// 认证视图模型：登录/退出、角色判定、登录态持久化
import 'package:flutter/foundation.dart';

import '../../core/app_log.dart';
import '../../core/session.dart';
import '../data/models/models.dart';
import '../data/repositories/repositories.dart';

class AuthViewModel extends ChangeNotifier {
  bool _loading = false;
  String? _error;
  List<Team> _myTeams = [];
  List<ManagedTeam> _managedTeams = [];

  bool get isLoggedIn => Session.token != null && Session.token!.isNotEmpty;
  int get userKind => Session.userKind;
  String get nickname => Session.nickname;
  bool get loading => _loading;
  String? get error => _error;
  List<Team> get myTeams => _myTeams;
  List<ManagedTeam> get managedTeams => _managedTeams;

  /// 是否具备管理端入口：教师(1)、管理员(2)，或学生担任某社团的社长(2)/指导教师(3)。
  /// v1.3 修复：普通社团成员不再进管理端（原 `_myTeams.isNotEmpty` 会把所有入团学生都判为可管理）。
  bool get canManage => userKind != 0 || _managedTeams.isNotEmpty;

  /// 登录后首页路由
  String get homePath {
    if (userKind == 2) return '/admin';
    if (userKind == 1) return '/manager';
    return canManage ? '/manager' : '/student';
  }

  /// 启动时恢复会话并拉取「我加入的社团」与「我管理的社团」（决定角色路由）
  Future<void> restore() async {
    if (!isLoggedIn) return;
    try {
      _myTeams = await Repos.club.myTeams();
    } catch (e) {
      AppLog.w('Auth', '恢复会话拉取「我加入的社团」失败：$e');
      _myTeams = [];
    }
    try {
      _managedTeams = await Repos.club.myManaged();
    } catch (e) {
      AppLog.w('Auth', '恢复会话拉取「我管理的社团」失败：$e');
      _managedTeams = [];
    }
    notifyListeners();
  }

  /// v1.8：学生首次绑定（核验身份 + 设置手机号与密码）
  Future<bool> studentBind(String className, String realName, String idCard,
          String phone, String password) =>
      _doLogin(() =>
          Repos.auth.studentBind(className, realName, idCard, phone, password));

  /// v1.8：学生日常登录（手机号 + 密码）
  Future<bool> studentLogin(String phone, String password) =>
      _doLogin(() => Repos.auth.studentLogin(phone, password));

  /// v1.8：仅核对身份（忘记密码时用来确认身份，再走重新绑定）
  Future<bool> studentVerify(String className, String realName, String idCard) async {
    _loading = true;
    _error = null;
    notifyListeners();
    try {
      final ok = await Repos.auth.studentVerify(className, realName, idCard);
      _loading = false;
      notifyListeners();
      return ok;
    } catch (e) {
      _error = e.toString();
      _loading = false;
      notifyListeners();
      return false;
    }
  }

  Future<bool> teacherLogin(String username, String password) =>
      _doLogin(() => Repos.auth.teacherLogin(username, password));

  Future<bool> _doLogin(Future<LoginResult> Function() action) async {
    _loading = true;
    _error = null;
    notifyListeners();
    try {
      final result = await action();
      await Session.save(
          token: result.token,
          userKind: result.userKind >= 0
              ? result.userKind
              : (result.isAdmin ? 2 : 1),
          profile: result.profile);
      await restore();
      // v2.2.2：切换账号时重建所有 ViewModel，避免旧账号的社团/通知/报表残留
      sessionEpoch.value++;
      AppLog.i('Auth', '登录成功 userKind=${Session.userKind} userId=${Session.userId}');
      _loading = false;
      notifyListeners();
      return true;
    } catch (e) {
      _error = e.toString();
      AppLog.w('Auth', '登录失败：$_error');
      _loading = false;
      notifyListeners();
      return false;
    }
  }

  Future<void> logout() async {
    AppLog.i('Auth', '退出登录 userId=${Session.userId}');
    await Session.clear();
    _myTeams = [];
    _managedTeams = [];
    notifyListeners();
  }
}
