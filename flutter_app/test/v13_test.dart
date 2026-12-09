// v1.3 加入/退出申请 + 身份识别 + canManage 修复 + news 权限 离线回归测试
// 运行：flutter test test/v13_test.dart
import 'package:flutter_test/flutter_test.dart';
import 'package:shared_preferences/shared_preferences.dart';

import 'package:club_app/core/api_client.dart';
import 'package:club_app/core/local_store.dart';
import 'package:club_app/core/session.dart';
import 'package:club_app/data/datasources/admin_account_datasource.dart';
import 'package:club_app/data/datasources/apply_datasources.dart';
import 'package:club_app/data/datasources/browse_datasources.dart';

void main() {
  TestWidgetsFlutterBinding.ensureInitialized();

  setUp(() async {
    SharedPreferences.setMockInitialValues({});
    await Session.init();
    await LocalStore.instance.init();
    await LocalStore.instance.reset();
  });

  Future<void> login(int userId, String nickname,
      {int userKind = 0}) async {
    await Session.save(
      token: 'offline-test-token',
      userKind: userKind,
      profile: {
        'userId': userId,
        'username': 'u$userId',
        'nickname': nickname,
        'isAdmin': userKind == 2,
        'userKind': userKind,
      },
    );
  }

  test('权限清单扩展为 9 项（含 news 公告发布）', () {
    expect(kPermissionCatalog.length, 9);
    expect(kPermissionCatalog.last.key, 'news');
    expect(kPermissionCatalog.last.group, '系统设置');
    expect(kPermissionCatalog.last.sensitive, false);
    // 敏感项仍仅 2 个
    expect(
        kPermissionCatalog.where((e) => e.sensitive).map((e) => e.key),
        ['roster.import', 'report.export']);
    // news 无父模块
    expect(
        kPermissionCatalog.firstWhere((e) => e.key == 'news').parentKey,
        isNull);
  });

  test('花名册学生带手机号', () {
    final roster = LocalStore.instance.roster;
    expect(roster.isNotEmpty, true);
    expect(roster.first.containsKey('phone'), true);
    expect(roster.first['phone'].toString().isNotEmpty, true);
  });

  test('加入社团：提交申请 → 审批通过 → 成为成员（离线持久化）', () async {
    await login(1002, '李欣');
    // 李欣（userId 1002）申请 teamId 3（种子 joinApply 只有 team1/team2 的待审）
    final ds = JoinApplyMockDataSource();
    await ds.submit(3, '计算机2401', '李欣', '13800000102', '360101200001010012');

    final my = await ds.my();
    // 找到本次提交（teamId=3）的申请
    final apply = my.firstWhere((a) => a.teamId == 3);
    expect(apply.status, 0);
    expect(apply.idCardMask, '360***********0012');

    // 审批通过
    await ds.approve(apply.id);
    // 成为普通成员
    final members = LocalStore.instance.members;
    expect(
        members.any((m) =>
            m['teamId'] == 3 && m['userId'] == 1002 && m['status'] == 1 &&
            m['role'] == 0),
        true);
  });

  test('v1.11 社长/老师只看到本社团申请，且能筛已处理记录', () async {
    await login(1002, '李欣');
    final ds = JoinApplyMockDataSource();
    final all = await ds.list();
    expect(all.isNotEmpty, true);
    final firstTeam = all.first.teamId;
    final mine = await ds.list(teamId: firstTeam);
    expect(mine.every((a) => a.teamId == firstTeam), true);
    final pending = await ds.list(teamId: firstTeam, status: 0);
    if (pending.isNotEmpty) {
      await ds.approve(pending.first.id);
      final processed = (await ds.list(teamId: firstTeam))
          .where((a) => a.status != 0)
          .toList();
      expect(processed.isNotEmpty, true);
    }
  });

  test('加入申请：重复待审被拒绝', () async {
    await login(1002, '李欣');
    final ds = JoinApplyMockDataSource();
    await ds.submit(3, '计算机2401', '李欣', '13800000102', '360101200001010012');
    expect(
        () => ds.submit(
            3, '计算机2401', '李欣', '13800000102', '360101200001010012'),
        throwsA(isA<ApiException>()));
  });

  test('加入申请：手机号/身份证格式校验', () async {
    await login(1002, '李欣');
    final ds = JoinApplyMockDataSource();
    expect(
        () => ds.submit(3, '计算机2401', '李欣', '123', '360101200001010012'),
        throwsA(isA<ApiException>()));
    expect(
        () => ds.submit(3, '计算机2401', '李欣', '13811112222', 'bad'),
        throwsA(isA<ApiException>()));
  });

  test('退出申请：提交 → 审批通过 → 成员 status=0', () async {
    await login(1001, '张明');
    // 张明（userId 1001）是程序设计社团（teamId 1）社长（role=2），无退出待审记录
    final ds = QuitApplyMockDataSource();
    await ds.submit(1, reason: '课程冲突');
    final list = await ds.list(teamId: 1, status: 0);
    // 精确找到张明自己的退出申请（种子含一条 user1002 的待审）
    final mine = list.firstWhere(
        (a) => a.userId == 1001,
        orElse: () => throw StateError('未找到张明的退出申请'));
    await ds.approve(mine.id);
    final members = LocalStore.instance.members;
    expect(
        members.any((m) =>
            m['teamId'] == 1 && m['userId'] == 1001 && m['status'] == 0),
        true);
  });

  test('canManage 修复：普通成员非社长不计入管理社团', () async {
    await login(1002, '李欣'); // 程序设计社团 role=0 普通成员
    final managed = await ClubMockDataSource().myManaged();
    expect(managed, isEmpty);
  });

  test('canManage 修复：社长/指导教师计入管理社团', () async {
    await login(1001, '张明'); // 程序设计社团 role=2 社长
    final managed = await ClubMockDataSource().myManaged();
    expect(managed.any((m) => m.teamId == 1 && m.role == 2), true);
  });
}
