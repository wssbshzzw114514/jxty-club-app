// v1.2 管理员子账号与权限（契约 §1/§2/§5）离线回归测试
// 运行：flutter test test/admin_permission_test.dart
import 'package:flutter_test/flutter_test.dart';
import 'package:shared_preferences/shared_preferences.dart';

import 'package:club_app/core/api_client.dart';
import 'package:club_app/core/local_store.dart';
import 'package:club_app/core/router.dart';
import 'package:club_app/core/session.dart';
import 'package:club_app/data/datasources/admin_account_datasource.dart';
import 'package:club_app/data/datasources/browse_datasources.dart';
import 'package:club_app/views/shells.dart';

void main() {
  TestWidgetsFlutterBinding.ensureInitialized();

  setUp(() async {
    SharedPreferences.setMockInitialValues({});
    await Session.init();
    await LocalStore.instance.init();
    await LocalStore.instance.reset();
  });

  /// 以登录结果落盘会话（与 AuthViewModel 的保存逻辑一致）
  Future<void> saveSession({
    required int userId,
    required String username,
    String nickname = '',
    bool isSuper = false,
    List<String> permissions = const [],
  }) =>
      Session.save(
        token: 'offline-test-token',
        userKind: 2,
        profile: {
          'userId': userId,
          'username': username,
          'nickname': nickname.isEmpty ? username : nickname,
          'isAdmin': true,
          'userKind': 2,
          'isSuper': isSuper ? 1 : 0,
          'permissions': permissions,
        },
      );

  test('离线种子：内置超管 admin 与演示普通管理员 manager', () {
    final admins = LocalStore.instance.admins;
    final admin = admins.firstWhere((a) => a['username'] == 'admin');
    expect(admin['isSuper'], 1);
    expect(admin['permissions'], '*');
    final manager = admins.firstWhere((a) => a['username'] == 'manager');
    expect(manager['isSuper'], 0);
    expect(manager['permissions'], 'roster,teacher');
  });

  test('超管登录：返回 isSuper 与 * 权限', () async {
    final r = await AuthMockDataSource().teacherLogin('admin', '123456');
    expect(r.userKind, 2);
    expect(r.isSuper, isTrue);
    expect(r.permissions, contains('*'));
    expect(r.profile['isSuper'], 1);
  });

  test('普通管理员登录：权限按 permissions 列表返回', () async {
    final r = await AuthMockDataSource().teacherLogin('manager', '123456');
    expect(r.userKind, 2);
    expect(r.isSuper, isFalse);
    expect(r.permissions, ['roster', 'teacher']);
  });

  test('离线超管建号：可创建、校验密码与重名', () async {
    await saveSession(userId: 9001, username: 'admin', isSuper: true);
    final ds = AdminAccountMockDataSource();
    expect((await ds.permissions()).isNotEmpty, isTrue);

    await ds.create(
      username: 'roster_only',
      password: '123456',
      realName: '花名册管理员',
      phone: '13800000003',
      permissions: ['roster'],
    );
    final rows = await ds.list();
    final created = rows.firstWhere((a) => a.username == 'roster_only');
    expect(created.isSuper, isFalse);
    expect(created.status, 1);
    expect(created.permissions, ['roster']);

    // 重名 / 密码过短 / 未知权限 key
    await expectLater(
        ds.create(
            username: 'roster_only',
            password: '123456',
            realName: '重复',
            permissions: const []),
        throwsA(isA<ApiException>()));
    await expectLater(
        ds.create(
            username: 'short_pwd',
            password: '123',
            realName: '密码过短',
            permissions: const []),
        throwsA(isA<ApiException>()));
    await expectLater(
        ds.create(
            username: 'bad_perm',
            password: '123456',
            realName: '未知权限',
            permissions: const ['nope']),
        throwsA(isA<ApiException>()));
  });

  test('非超管调用管理接口返回 403', () async {
    await saveSession(userId: 9002, username: 'manager', permissions: ['roster']);
    final ds = AdminAccountMockDataSource();
    await expectLater(ds.list(), throwsA(isA<ApiException>()));
    await expectLater(
        ds.create(
            username: 'x_admin',
            password: '123456',
            realName: '越权',
            permissions: const []),
        throwsA(isA<ApiException>()));
  });

  test('hasPermission 边界：超管恒真、* 全量、敏感项需父模块', () async {
    await saveSession(userId: 9001, username: 'admin', isSuper: true);
    expect(Session.isSuper, isTrue);
    expect(Session.hasPermission('roster'), isTrue);
    expect(Session.hasPermission('report.export'), isTrue);
    expect(Session.hasPermission('anything'), isTrue);

    await saveSession(userId: 9002, username: 'manager', permissions: ['*']);
    expect(Session.isSuper, isFalse);
    expect(Session.hasPermission('config'), isTrue);

    await saveSession(userId: 9002, username: 'manager',
        permissions: ['roster', 'teacher']);
    expect(Session.hasPermission('roster'), isTrue);
    expect(Session.hasPermission('teacher'), isTrue);
    expect(Session.hasPermission('report'), isFalse);
    // 敏感项未授权
    expect(Session.hasPermission('roster.import'), isFalse);

    // 只有敏感项、缺父模块 → 仍判无权限
    await saveSession(userId: 9003, username: 'sensitive_only',
        permissions: ['roster.import', 'report.export']);
    expect(Session.hasPermission('roster'), isFalse);
    expect(Session.hasPermission('roster.import'), isFalse);
    expect(Session.hasPermission('report.export'), isFalse);

    // 父模块 + 敏感项齐备 → 通过
    await saveSession(userId: 9004, username: 'full_roster',
        permissions: ['roster', 'roster.import']);
    expect(Session.hasPermission('roster.import'), isTrue);
  });

  test('禁用账号无法登录；启用后恢复', () async {
    await saveSession(userId: 9001, username: 'admin', isSuper: true);
    final ds = AdminAccountMockDataSource();
    await ds.create(
      username: 'disabled_demo',
      password: '123456',
      realName: '待禁用',
      permissions: ['roster'],
    );
    final target = (await ds.list()).firstWhere((a) => a.username == 'disabled_demo');
    await ds.setStatus(target.id, 0);

    final auth = AuthMockDataSource();
    try {
      await auth.teacherLogin('disabled_demo', '123456');
      fail('禁用账号不应登录成功');
    } on ApiException catch (e) {
      expect(e.message, '账号已被禁用');
    }

    await ds.setStatus(target.id, 1);
    final ok = await auth.teacherLogin('disabled_demo', '123456');
    expect(ok.userKind, 2);
    expect(ok.permissions, ['roster']);
  });

  test('超管不可被编辑/禁用/删除', () async {
    await saveSession(userId: 9001, username: 'admin', isSuper: true);
    final ds = AdminAccountMockDataSource();
    await expectLater(ds.setStatus(9001, 0), throwsA(isA<ApiException>()));
    await expectLater(ds.delete(9001), throwsA(isA<ApiException>()));
    await expectLater(
        ds.update(9001, realName: '改名', permissions: const ['roster']),
        throwsA(isA<ApiException>()));
  });

  test('权限与账号持久化：重启后仍可生效', () async {
    await saveSession(userId: 9001, username: 'admin', isSuper: true);
    final ds = AdminAccountMockDataSource();
    await ds.create(
      username: 'persist_demo',
      password: '123456',
      realName: '持久化管理员',
      permissions: ['roster', 'roster.import'],
    );
    // 模拟重启：重新读取持久化状态
    await LocalStore.instance.init();
    final row = LocalStore.instance.admins
        .firstWhere((a) => a['username'] == 'persist_demo');
    expect(row['permissions'], 'roster,roster.import');

    // 登录后权限进入 Session，重启读回仍可判定
    final r = await AuthMockDataSource().teacherLogin('persist_demo', '123456');
    await Session.save(
        token: r.token, userKind: r.userKind, profile: r.profile);
    await Session.init();
    expect(Session.hasPermission('roster.import'), isTrue);
    expect(Session.hasPermission('report'), isFalse);
  });

  test('软删除后账号不再出现在列表且无法登录', () async {
    await saveSession(userId: 9001, username: 'admin', isSuper: true);
    final ds = AdminAccountMockDataSource();
    await ds.create(
      username: 'delete_demo',
      password: '123456',
      realName: '待删除',
      permissions: ['roster'],
    );
    final target = (await ds.list()).firstWhere((a) => a.username == 'delete_demo');
    await ds.delete(target.id);
    expect((await ds.list()).any((a) => a.username == 'delete_demo'), isFalse);
    await expectLater(AuthMockDataSource().teacherLogin('delete_demo', '123456'),
        throwsA(isA<ApiException>()));
  });

  test('底部导航按权限生成：仅花名册权限只有 工作台/花名册/更多', () async {
    await saveSession(userId: 9005, username: 'roster_only', permissions: ['roster']);
    expect(Session.hasPermission('roster'), isTrue);
    expect(Session.hasPermission('teacher'), isFalse);
    expect(Session.hasPermission('team'), isFalse);

    final tabs = buildAdminTabs(Session.hasPermission);
    expect(tabs.map((t) => t.label), ['工作台', '花名册', '更多']);
    // branchIndex 保持原分支下标，保证 goBranch 不错位
    expect(tabs.map((t) => t.branchIndex), [0, 3, 4]);
  });

  test('底部导航按权限生成：超管全量 5 个 tab，无权限仅 2 个', () async {
    await saveSession(userId: 9001, username: 'admin', isSuper: true);
    expect(buildAdminTabs(Session.hasPermission).length, 5);

    await saveSession(userId: 9006, username: 'no_perm', permissions: ['attendance']);
    final tabs = buildAdminTabs(Session.hasPermission);
    expect(tabs.map((t) => t.label), ['工作台', '更多']);
  });

  test('权限清单与后端 PermissionCatalog 对齐（key 顺序 / group / 敏感项）', () async {
    expect(kPermissionCatalog.map((e) => e.key), [
      'roster',
      'roster.import',
      'teacher',
      'team',
      'attendance',
      'report',
      'report.export',
      'config',
      'news',
    ]);
    // 6 组，顺序即首次出现顺序
    final groups = <String>[];
    for (final item in kPermissionCatalog) {
      if (!groups.contains(item.group)) groups.add(item.group);
    }
    expect(groups,
        ['学生管理', '教师管理', '社团管理', '考勤管理', '数据报表', '系统设置']);
    // 仅 roster.import 与 report.export 为敏感项，且各自父模块在前
    expect(kPermissionCatalog.where((e) => e.sensitive).map((e) => e.key),
        ['roster.import', 'report.export']);
    for (final item in kPermissionCatalog.where((e) => e.sensitive)) {
      expect(kPermissionCatalog.any((e) => e.key == item.parentKey), isTrue);
    }
    // 名称均非空，父模块解析与后端 parentOf 一致
    expect(kPermissionCatalog.every((e) => e.name.isNotEmpty), isTrue);
    expect(
        kPermissionCatalog
            .firstWhere((e) => e.key == 'roster.import')
            .parentKey,
        'roster');
    expect(
        kPermissionCatalog
            .firstWhere((e) => e.key == 'report.export')
            .parentKey,
        'report');
    // 离线清单与接口返回同源
    await saveSession(userId: 9001, username: 'admin', isSuper: true);
    final fromMock = await AdminAccountMockDataSource().permissions();
    expect(fromMock.length, kPermissionCatalog.length);
  });

  test('路由守卫：管理端路径到权限 key 的映射', () {
    expect(adminModuleFor('/admin/roster'), 'roster');
    expect(adminModuleFor('/admin/teachers'), 'teacher');
    expect(adminModuleFor('/admin/teams'), 'team');
    expect(adminModuleFor('/admin/applies'), 'team');
    expect(adminModuleFor('/admin/reports'), 'report');
    expect(adminModuleFor('/admin/report/12'), 'report');
    // 报表周期配置归 config，不能被 /admin/report 前缀误判
    expect(adminModuleFor('/admin/report-schedule'), 'config');
    expect(adminModuleFor('/admin/config'), 'config');
    // 工作台 / 更多 / 管理员账号不参与模块校验
    expect(adminModuleFor('/admin'), isNull);
    expect(adminModuleFor('/admin/more'), isNull);
    expect(adminModuleFor('/admin/accounts'), isNull);
  });
}
