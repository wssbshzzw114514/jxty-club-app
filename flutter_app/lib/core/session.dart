// 登录态本地持久化：token / userKind / 用户资料
import 'dart:convert';

import 'package:shared_preferences/shared_preferences.dart';

import 'config.dart';

class Session {
  static SharedPreferences? _sp;
  static const _kApiBase = 'apiBase';
  static const _kMode = 'dataMode';

  static Future<void> init() async {
    _sp = await SharedPreferences.getInstance();
  }

  /// 当前后端地址：用户在"服务器设置"里改过则用改后的，否则用打包默认值
  static String get apiBase => _sp?.getString(_kApiBase) ?? AppConfig.apiBase;

  static Future<void> setApiBase(String value) async {
    final v = value.trim().replaceAll(RegExp(r'/+$'), '');
    if (v.isEmpty) return;
    await _sp?.setString(_kApiBase, v);
  }

  /// 数据模式：auto（探测后端）/ offline（内置测试数据）/ online（仅联网）
  static String get dataMode => _sp?.getString(_kMode) ?? 'auto';

  static Future<void> setDataMode(String mode) async {
    await _sp?.setString(_kMode, mode);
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
  }
}
