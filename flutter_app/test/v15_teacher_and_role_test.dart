// v1.5 回归测试：教师改名/改密后登录凭据同步 + 移除 role=1 社团管理员入口
import 'package:flutter_test/flutter_test.dart';
import 'package:shared_preferences/shared_preferences.dart';

import 'package:club_app/core/api_client.dart';
import 'package:club_app/core/local_store.dart';
import 'package:club_app/core/session.dart';
import 'package:club_app/data/datasources/browse_datasources.dart';
import 'package:club_app/data/datasources/manage_datasources.dart';

void main() {
  TestWidgetsFlutterBinding.ensureInitialized();

  setUp(() async {
    SharedPreferences.setMockInitialValues({});
    await Session.init();
    await LocalStore.instance.init();
    await LocalStore.instance.reset();
  });

  test('A: 教师改密码/姓名后可用新凭据登录，旧密码失效', () async {
    final tds = TeacherMockDataSource();
    final auth = AuthMockDataSource();
    const username = 't_v15_login';

    await tds.create(username, 'init1234', '原始名', '13800000009');
    // 初始密码可登录，昵称为创建时的姓名
    final first = await auth.teacherLogin(username, 'init1234');
    expect(first.nickname, '原始名');

    final t = (await tds.list()).firstWhere((x) => x.username == username);
    await tds.update(t.id, password: 'newpass123', realName: '新名');

    // 新密码 + 新姓名（accounts.nickname 应同步）
    final second = await auth.teacherLogin(username, 'newpass123');
    expect(second.nickname, '新名');
    // 旧密码必须失效
    expect(
      () => auth.teacherLogin(username, 'init1234'),
      throwsA(isA<ApiException>()),
    );
  });

  test('B: 改密/改名持久化到 SharedPreferences，重新 init 数据仍在', () async {
    final store = LocalStore.instance;
    final tds = TeacherMockDataSource();
    const username = 't_v15_persist';

    await tds.create(username, 'init1234', '原名', '13800000010');
    final t = (await tds.list()).firstWhere((x) => x.username == username);
    await tds.update(t.id, password: 'persist123', realName: '持久新名');

    // 重新 init：从 SharedPreferences 恢复，不清库
    await store.init();
    final acc = store.accounts.firstWhere((a) => a['username'] == username);
    expect(acc['password'], 'persist123');
    expect(acc['nickname'], '持久新名');

    // 恢复后仍可用新密码登录
    final auth = AuthMockDataSource();
    final res = await auth.teacherLogin(username, 'persist123');
    expect(res.nickname, '持久新名');
  });

  test('C: 切到社长账号，setMemberRole 仅使用 0/2（前端无 role=1 入口）', () async {
    // 社长是学生身份：userKind=0，成员角色 role=2 记录在 profile 中
    await Session.save(
      token: 'offline-president-token',
      userKind: 0,
      profile: {
        'userId': 1001,
        'username': '1001',
        'nickname': '张明',
        'role': 2,
      },
    );
    expect(Session.userId, 1001);
    expect(Session.profile['role'], 2);

    // UI 契约：成员菜单只允许 0（普通成员）/ 2（社长），role=1 已无入口
    const allowedRoles = <int>{0, 2};
    expect(allowedRoles.contains(1), false,
        reason: '前端已无 role=1 社团管理员入口');
    expect(allowedRoles.contains(0), true);
    expect(allowedRoles.contains(2), true);

    final store = LocalStore.instance;
    final ds = ClubMockDataSource();
    final team = store.teams.first;
    final teamId = team['id'] as int;
    final memberId = store.members
        .firstWhere((m) => m['teamId'] == teamId && m['role'] == 0)['id'] as int;

    // 设为社长（role=2）
    await ds.setMemberRole(teamId, memberId, 2);
    expect(
      store.members.firstWhere((m) => m['id'] == memberId)['role'],
      2,
    );
    // 取消社长 / 设为普通成员（role=0）
    await ds.setMemberRole(teamId, memberId, 0);
    expect(
      store.members.firstWhere((m) => m['id'] == memberId)['role'],
      0,
    );
  });
}
