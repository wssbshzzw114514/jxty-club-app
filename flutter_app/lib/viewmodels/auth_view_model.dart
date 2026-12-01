// 认证视图模型：登录/退出、角色判定、登录态持久化
import 'package:flutter/foundation.dart';

import '../../core/session.dart';
import '../data/models/models.dart';
import '../data/repositories/repositories.dart';

class AuthViewModel extends ChangeNotifier {
  bool _loading = false;
  String? _error;
  List<Team> _myTeams = [];

  bool get isLoggedIn => Session.token != null && Session.token!.isNotEmpty;
  int get userKind => Session.userKind;
  String get nickname => Session.nickname;
  bool get loading => _loading;
  String? get error => _error;
  List<Team> get myTeams => _myTeams;

  /// 是否具备管理端入口：教师(1)、管理员(2)，或学生但管理着社团
  bool get canManage => userKind != 0 || _myTeams.isNotEmpty;

  /// 登录后首页路由
  String get homePath {
    if (userKind == 2) return '/admin';
    if (userKind == 1) return '/manager';
    return canManage ? '/manager' : '/student';
  }

  /// 启动时恢复会话并拉取我的社团（决定角色路由）
  Future<void> restore() async {
    if (!isLoggedIn) return;
    try {
      _myTeams = await Repos.club.myTeams();
    } catch (_) {
      _myTeams = [];
    }
    notifyListeners();
  }

  Future<bool> studentLogin(String className, String realName, String idCard) =>
      _doLogin(() => Repos.auth.studentLogin(className, realName, idCard));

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
      _loading = false;
      notifyListeners();
      return true;
    } catch (e) {
      _error = e.toString();
      _loading = false;
      notifyListeners();
      return false;
    }
  }

  Future<void> logout() async {
    await Session.clear();
    _myTeams = [];
    notifyListeners();
  }
}
