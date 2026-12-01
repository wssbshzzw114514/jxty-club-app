// v1.2 管理员账号与权限数据源（契约 §2）：仅超管可用
import '../../core/api_client.dart';
import '../../core/local_store.dart';
import '../../core/session.dart';
import '../models/models.dart';
import 'base.dart';

String _nowText() => DateTime.now().toLocal().toString().substring(0, 19);

/// 可选权限清单（契约 §1.1），离线模式与接口异常时的兜底。
/// group / name / sensitive 与后端 `PermissionCatalog` 保持一致，
/// 共 6 组，顺序即首次出现顺序：
/// 学生管理 → 教师管理 → 社团管理 → 考勤管理 → 数据报表 → 系统设置
const List<PermissionItem> kPermissionCatalog = [
  PermissionItem(key: 'roster', name: '花名册', group: '学生管理'),
  PermissionItem(
      key: 'roster.import', name: '花名册导入', group: '学生管理', sensitive: true),
  PermissionItem(key: 'teacher', name: '教师管理', group: '教师管理'),
  PermissionItem(key: 'team', name: '社团管理', group: '社团管理'),
  PermissionItem(key: 'attendance', name: '考勤', group: '考勤管理'),
  PermissionItem(key: 'report', name: '报表', group: '数据报表'),
  PermissionItem(
      key: 'report.export', name: '报表导出', group: '数据报表', sensitive: true),
  PermissionItem(key: 'config', name: '软件配置', group: '系统设置'),
  PermissionItem(key: 'news', name: '公告发布', group: '系统设置'),
];

/// 管理员账号管理（`/api/admin-account`）
abstract class AdminAccountDataSource {
  Future<List<AdminAccount>> list();

  Future<void> create({
    required String username,
    required String password,
    required String realName,
    String? phone,
    required List<String> permissions,
  });

  Future<void> update(
    int id, {
    required String realName,
    String? phone,
    required List<String> permissions,
    int? status,
  });

  Future<void> resetPassword(int id, String password);

  Future<void> setStatus(int id, int status);

  Future<void> delete(int id);

  Future<List<PermissionItem>> permissions();
}

class AdminAccountApiDataSource extends ApiDataSource
    implements AdminAccountDataSource {
  AdminAccountApiDataSource(super.api);

  @override
  Future<List<AdminAccount>> list() async =>
      (await api.get('/api/admin-account/list') as List)
          .map((e) => AdminAccount.fromJson((e as Map).cast<String, dynamic>()))
          .toList();

  @override
  Future<void> create({
    required String username,
    required String password,
    required String realName,
    String? phone,
    required List<String> permissions,
  }) =>
      api.post('/api/admin-account', data: {
        'username': username,
        'password': password,
        'realName': realName,
        'phone': phone ?? '',
        'permissions': permissions,
      });

  @override
  Future<void> update(
    int id, {
    required String realName,
    String? phone,
    required List<String> permissions,
    int? status,
  }) =>
      api.put('/api/admin-account/$id', data: {
        'realName': realName,
        'phone': phone ?? '',
        'permissions': permissions,
        if (status != null) 'status': status,
      });

  @override
  Future<void> resetPassword(int id, String password) =>
      api.put('/api/admin-account/$id/password', data: {'password': password});

  @override
  Future<void> setStatus(int id, int status) =>
      api.put('/api/admin-account/$id/status', data: {'status': status});

  @override
  Future<void> delete(int id) => api.delete('/api/admin-account/$id');

  @override
  Future<List<PermissionItem>> permissions() async =>
      (await api.get('/api/admin-account/permissions') as List)
          .map((e) =>
              PermissionItem.fromJson((e as Map).cast<String, dynamic>()))
          .toList();
}

/// 离线实现：读写 LocalStore.instance.admins，校验规则对齐契约 §2
class AdminAccountMockDataSource implements AdminAccountDataSource {
  final LocalStore _store = LocalStore.instance;

  void _requireSuper() {
    if (!Session.isSuper) {
      throw ApiException(403, '仅超级管理员可管理管理员账号');
    }
  }

  Map<String, dynamic>? _find(int id) {
    for (final row in _store.admins) {
      if (row['id'] == id) return row;
    }
    return null;
  }

  /// 目标为超管时禁止编辑/禁用/删除（契约 §2 校验规则）
  Map<String, dynamic> _editableTarget(int id) {
    final row = _find(id);
    if (row == null) throw ApiException(404, '管理员不存在');
    if (row['isSuper'] == 1 || row['isSuper'] == true) {
      throw ApiException(403, '不能修改超级管理员');
    }
    return row;
  }

  void _validatePermissions(List<String> permissions) {
    final allowed = kPermissionCatalog.map((e) => e.key).toSet();
    for (final key in permissions) {
      if (!allowed.contains(key)) throw ApiException(400, '权限项不存在');
      final item = kPermissionCatalog.firstWhere((e) => e.key == key);
      final parent = item.parentKey;
      if (parent != null && !permissions.contains(parent)) {
        throw ApiException(400, '权限项 $key 需同时拥有 $parent');
      }
    }
  }

  void _validatePassword(String password) {
    if (password.trim().length < 6) {
      throw ApiException(400, '密码至少 6 位');
    }
  }

  @override
  Future<List<AdminAccount>> list() async {
    _requireSuper();
    return _store.admins
        .where((e) => e['deleted'] != 1)
        .map((e) => AdminAccount.fromJson(e))
        .toList();
  }

  @override
  Future<void> create({
    required String username,
    required String password,
    required String realName,
    String? phone,
    required List<String> permissions,
  }) async {
    _requireSuper();
    final name = username.trim();
    if (name.isEmpty) throw ApiException(400, '请输入登录账号');
    if (realName.trim().isEmpty) throw ApiException(400, '请输入姓名');
    _validatePassword(password);
    _validatePermissions(permissions);
    if (_store.admins.any((a) => a['username'] == name)) {
      throw ApiException(400, '用户名已存在');
    }
    _store.admins.add({
      'id': _store.nextId('admins'),
      'username': name,
      'password': password,
      'realName': realName.trim(),
      'phone': phone?.trim() ?? '',
      'isSuper': 0,
      'isAdmin': 1,
      'userKind': 2,
      'status': 1,
      'permissions': permissions.join(','),
      'createTime': _nowText(),
    });
    await _store.persist();
  }

  @override
  Future<void> update(
    int id, {
    required String realName,
    String? phone,
    required List<String> permissions,
    int? status,
  }) async {
    _requireSuper();
    final row = _editableTarget(id);
    if (realName.trim().isEmpty) throw ApiException(400, '请输入姓名');
    _validatePermissions(permissions);
    row['realName'] = realName.trim();
    row['phone'] = phone?.trim() ?? '';
    row['permissions'] = permissions.join(',');
    if (status != null) row['status'] = status;
    await _store.persist();
  }

  @override
  Future<void> resetPassword(int id, String password) async {
    _requireSuper();
    final row = _editableTarget(id);
    _validatePassword(password);
    row['password'] = password;
    await _store.persist();
  }

  @override
  Future<void> setStatus(int id, int status) async {
    _requireSuper();
    final row = _editableTarget(id);
    row['status'] = status;
    await _store.persist();
  }

  @override
  Future<void> delete(int id) async {
    _requireSuper();
    _editableTarget(id);
    // 软删：保留记录并置为禁用，避免历史数据断链
    final row = _find(id)!;
    row['status'] = 0;
    row['deleted'] = 1;
    await _store.persist();
  }

  @override
  Future<List<PermissionItem>> permissions() async => kPermissionCatalog;
}
