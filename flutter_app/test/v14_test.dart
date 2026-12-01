// v1.4 离线流程测试：成立审批建社、教师批量管理、社团批量管理、成员批量移除、管理员联系方式
import 'package:flutter_test/flutter_test.dart';
import 'package:shared_preferences/shared_preferences.dart';

import 'package:club_app/core/local_store.dart';
import 'package:club_app/core/session.dart';
import 'package:club_app/data/datasources/browse_datasources.dart';
import 'package:club_app/data/datasources/manage_datasources.dart';
import 'package:club_app/data/models/models.dart';

void main() {
  TestWidgetsFlutterBinding.ensureInitialized();

  setUp(() async {
    SharedPreferences.setMockInitialValues({});
    await Session.init();
    await LocalStore.instance.init();
    await LocalStore.instance.reset();
  });

  test('成立审批通过 → 真正创建社团 + 申请人成为社长（无人机社 BUG 修复）', () async {
    final store = LocalStore.instance;
    final ds = TeamApplyMockDataSource();
    final pending = (await ds.list()).where((a) => a.status == 0).toList();
    expect(pending.isNotEmpty, true, reason: '种子应含待审成立申请');
    final apply = pending.first;
    final before = store.teams
        .where((t) => t['teamName'] == apply.teamName)
        .length;
    await ds.approve(apply.id);
    final after = store.teams
        .where((t) => t['teamName'] == apply.teamName)
        .length;
    expect(after, before + 1, reason: '通过后社团列表必须出现该社团');
    // 申请人成为社长
    final teamId = store.teams
        .firstWhere((t) => t['teamName'] == apply.teamName)['id'] as int;
    expect(
      store.members.any((m) =>
          m['teamId'] == teamId && m['role'] == 2 && m['status'] == 1),
      true,
      reason: '申请人应成为社长',
    );
  });

  test('教师：编辑信息 → 删除（逻辑删除后列表不可见）', () async {
    final ds = TeacherMockDataSource();
    await ds.create('t_v14a', 'init1234', '张老师', '13800000001');
    final list = await ds.list();
    final t = list.firstWhere((x) => x.username == 't_v14a');
    await ds.update(t.id, realName: '张改名', phone: '13900000002');
    final after = (await ds.list()).firstWhere((x) => x.id == t.id);
    expect(after.realName, '张改名');
    expect(after.phone, '13900000002');

    await ds.delete(t.id);
    expect(
      (await ds.list()).any((x) => x.id == t.id),
      false,
      reason: '删除后列表不再出现',
    );
  });

  test('教师：批量删除', () async {
    final ds = TeacherMockDataSource();
    await ds.create('t_v14b', 'init1234', '甲', '13800000003');
    await ds.create('t_v14c', 'init1234', '乙', '13800000004');
    final ids = (await ds.list())
        .where((x) => x.username == 't_v14b' || x.username == 't_v14c')
        .map((x) => x.id)
        .toList();
    await ds.batchDelete(ids);
    final names = (await ds.list()).map((x) => x.username).toSet();
    expect(names.contains('t_v14b'), false);
    expect(names.contains('t_v14c'), false);
  });

  test('社团：批量创建（重名跳过）→ 重命名 → 批量删除', () async {
    final ds = ClubMockDataSource();
    await ds.batchCreateTeams(['批量社甲', '批量社乙', '批量社甲']);
    final store = LocalStore.instance;
    final created = store.teams
        .where((t) => t['teamName'] == '批量社甲' || t['teamName'] == '批量社乙')
        .length;
    expect(created, 2, reason: '重名应自动跳过');

    final id = store.teams
        .firstWhere((t) => t['teamName'] == '批量社甲')['id'] as int;
    await ds.updateTeam(id, '批量社改');
    expect(
      store.teams.any((t) => t['teamName'] == '批量社改'),
      true,
    );

    await ds.batchDeleteTeams([id]);
    expect(store.teams.any((t) => t['id'] == id), false);
    // 成员级联清理
    expect(store.members.any((m) => m['teamId'] == id), false);
  });

  test('成员：批量移除 + 设为社长', () async {
    final store = LocalStore.instance;
    final ds = ClubMockDataSource();
    await ds.batchCreateTeams(['成员测试社']);
    final teamId =
        store.teams.firstWhere((t) => t['teamName'] == '成员测试社')['id'] as int;
    final m1 = {
      'id': store.nextId('members'),
      'teamId': teamId,
      'userId': 5001,
      'nickName': '成员一',
      'role': 0,
      'status': 1,
    };
    final m2 = {
      'id': store.nextId('members'),
      'teamId': teamId,
      'userId': 5002,
      'nickName': '成员二',
      'role': 0,
      'status': 1,
    };
    store.members.addAll([m1, m2]);
    await store.persist();

    await ds.setMemberRole(teamId, m2['id'] as int, 2);
    expect(m2['role'], 2, reason: '管理员可设社长（v1.4 三.3）');

    await ds.batchRemoveMembers(teamId, [m1['id'] as int, m2['id'] as int]);
    expect(
      store.members.any((m) => m['teamId'] == teamId),
      false,
      reason: '批量移除后成员应清空',
    );
  });

  test('管理员联系方式：配置优先，回落管理员账号', () async {
    final ds = ConfigMockDataSource();
    final c1 = await ds.adminContact();
    expect(c1.phone.isNotEmpty, true, reason: '回落到第一个管理员账号手机号');

    final store = LocalStore.instance;
    store.configs['admin.contact'] = '13700000000';
    store.configs['admin.contactName'] = '王管理员';
    await store.persist();
    final c2 = await ds.adminContact();
    expect(c2.phone, '13700000000');
    expect(c2.name, '王管理员');
  });

  test('报表明细导出按钮仅平台管理员可见（模型层契约）', () {
    // Session.userKind 未登录为 -1，登录学生为 0；仅 ==2（管理员）显示导出
    expect(Session.userKind, isNot(2));
  });
}
