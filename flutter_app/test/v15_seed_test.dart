// v1.5 扩充种子数据测试：两端新增管理员/教师/社团/学生/成员关系，role=1 彻底删除
import 'package:flutter_test/flutter_test.dart';
import 'package:shared_preferences/shared_preferences.dart';

import 'package:club_app/core/api_client.dart';
import 'package:club_app/core/local_store.dart';
import 'package:club_app/core/session.dart';
import 'package:club_app/data/datasources/browse_datasources.dart';

void main() {
  TestWidgetsFlutterBinding.ensureInitialized();

  setUp(() async {
    SharedPreferences.setMockInitialValues({});
    await Session.init();
    await LocalStore.instance.init();
    await LocalStore.instance.reset();
  });

  test('种子规模：管理员>=6、社团>=8、花名册>=10、教师>=5', () {
    final store = LocalStore.instance;
    expect(store.admins.length, greaterThanOrEqualTo(6),
        reason: '1 超管 + 1 演示管理员 + 4 新增普通管理员');
    expect(store.teams.length, greaterThanOrEqualTo(8),
        reason: '现有 3 个社团 + 新增 5 个');
    expect(store.roster.length, greaterThanOrEqualTo(10),
        reason: '现有 3 名学生 + 新增 7 名');
    expect(store.teachers.length, greaterThanOrEqualTo(5),
        reason: '现有 1 名教师 + 新增 4 名');
  });

  test('成员角色：role=1 彻底删除，仅保留 0/2/3', () {
    final members = LocalStore.instance.members;
    expect(members.isNotEmpty, true);
    expect(members.every((m) => m['role'] != 1), true,
        reason: '所有成员角色不得为已删除的 role=1');
    expect(members.every((m) => [0, 2, 3].contains(m['role'])), true);
  });

  test('普通管理员 ops_all 可登录：非超管且含 team 权限', () async {
    final result = await AuthMockDataSource().teacherLogin('ops_all', '123456');
    expect(result.isSuper, false);
    expect(result.isAdmin, true);
    expect(result.permissions, contains('team'));
  });

  test('停用管理员 disabled_admin 登录抛 403', () async {
    await expectLater(
      AuthMockDataSource().teacherLogin('disabled_admin', '123456'),
      throwsA(isA<ApiException>().having((e) => e.code, 'code', 403)),
    );
  });

  test('新增教师账号均可登录（含未绑定社团的教师）', () async {
    final auth = AuthMockDataSource();
    for (final username in [
      'teacher_wang',
      'teacher_zhao',
      'teacher_li',
      'teacher_unbound',
    ]) {
      final result = await auth.teacherLogin(username, '123456');
      expect(result.userKind, 1);
      expect(result.isAdmin, false);
    }
  });

  test('team5 存在 role=2 学生社长；新增社团均有成员关系可用', () {
    final store = LocalStore.instance;
    expect(
      store.members.any((m) =>
          m['teamId'] == 5 && m['role'] == 2 && m['status'] == 1),
      true,
      reason: 'team5 应有启用状态的学生社长',
    );
    expect(
      store.members.any((m) => m['teamId'] == 11 && m['role'] == 2),
      true,
      reason: '摄影社应有社长',
    );
  });
}
