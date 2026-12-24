// 登录态本地持久化：token / userKind / 用户资料
import 'dart:convert';

import 'package:flutter/foundation.dart';
import 'package:shared_preferences/shared_preferences.dart';

import 'app_log.dart';
import 'config.dart';

/// 社团目录变更 / 切到花名册 Tab 时自增，供花名册等页面刷新社团下拉。
/// go_router 的 StatefulShellRoute 会保留各分支 State，仅靠 initState 会读到旧社团列表。
final ValueNotifier<int> clubCatalogVersion = ValueNotifier<int>(0);

/// v2.2.2：切换服务器地址 / 账号 / 清除登录态时自增，ClubApp 据此重建全部 ViewModel，
/// 避免上一个账号的社团、通知、成员、报表残留在页面上。
final ValueNotifier<int> sessionEpoch = ValueNotifier<int>(0);

class Session {
  static SharedPreferences? _sp;
  static const _kApiBase = 'apiBase';
  static const _kMode = 'dataMode';

  static Future<void> init() async {
    _sp = await SharedPreferences.getInstance();
  }

  /// 当前后端地址：用户在"服务器设置"里改过则用改后的，否则用打包默认值
  static String get apiBase => _sp?.getString(_kApiBase) ?? AppConfig.apiBase;

  static Future<void> setApiBase(String value, {bool clearSession = false}) async {
    final v = value.trim().replaceAll(RegExp(r'/+$'), '');
    if (v.isEmpty) return;
    await _sp?.setString(_kApiBase, v);
    if (clearSession) {
      await clear();
    }
    sessionEpoch.value++;
    AppLog.i('Session', '服务器地址已保存：$v${clearSession ? '（已清除登录态）' : ''}');
  }

  /// 数据模式：auto（探测后端）/ offline（内置测试数据）/ online（仅联网）
  static String get dataMode => _sp?.getString(_kMode) ?? 'auto';

  static Future<void> setDataMode(String mode) async {
    await _sp?.setString(_kMode, mode);
    AppLog.i('Session', '数据模式切换为：$mode');
  }

  static String? get token => _sp?.getString('token');

  /// 0 学生 / 1 教师 / 2 管理员，未登录为 -1
  static int get userKind => _sp?.getInt('userKind') ?? -1;

  static Map<String, dynamic> get profile {
    final raw = _sp?.getString('profile');
    if (raw == null || raw.isEmpty) return {};
    try {
      return jsonDecode(raw) as Map<String, dynamic>;
    } catch (_) {
      return {};
    }
  }

  static String get nickname =>
      (profile['nickname'] ?? profile['realName'] ?? profile['username'] ?? '')
          .toString();

  /// 当前登录用户 id（离线数据源按此过滤 members/records 等）
  static int get userId {
    final v = profile['userId'];
    return v is int ? v : 0;
  }

  /// 是否超级管理员（契约 §1.2：sys_user.is_super == 1）
  static bool get isSuper {
    final v = profile['isSuper'];
    return v == 1 || v == true || v == '1';
  }

  /// 当前管理员的模块权限列表；超管视为全量（`*`）
  static List<String> get permissions {
    if (isSuper) return const ['*'];
    final v = profile['permissions'];
    if (v is Iterable) {
      return v
          .map((e) => e.toString().trim())
          .where((e) => e.isNotEmpty)
          .toList();
    }
    if (v is String) {
      return v
          .split(',')
          .map((e) => e.trim())
          .where((e) => e.isNotEmpty)
          .toList();
    }
    return const [];
  }

  /// 是否拥有某个模块/操作权限（契约 §5.3）
  /// - 超管恒 true；`*` 视为全量
  /// - 敏感项（含 `.`，如 `roster.import`）需父模块同时授权
  static bool hasPermission(String key) {
    if (isSuper) return true;
    final perms = permissions;
    if (perms.contains('*')) return true;
    if (!perms.contains(key)) return false;
    final dot = key.indexOf('.');
    if (dot > 0) return perms.contains(key.substring(0, dot));
    return true;
  }

  static Future<void> save({
    required String token,
    required int userKind,
    required Map<String, dynamic> profile,
  }) async {
    await _sp?.setString('token', token);
    await _sp?.setInt('userKind', userKind);
    await _sp?.setString('profile', jsonEncode(profile));
  }

  static Future<void> clear() async {
    await _sp?.remove('token');
    await _sp?.remove('userKind');
    await _sp?.remove('profile');
    sessionEpoch.value++;
  }
}
