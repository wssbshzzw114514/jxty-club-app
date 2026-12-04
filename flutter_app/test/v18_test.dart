// v1.8 客户端用例：身份识别改造 / 批量加成员 / 归档找回 / 角色入口裁剪
import 'package:flutter_test/flutter_test.dart';
import 'package:shared_preferences/shared_preferences.dart';

import 'package:club_app/core/local_store.dart';
import 'package:club_app/core/session.dart';
import 'package:club_app/data/datasources/browse_datasources.dart';
import 'package:club_app/data/datasources/manage_datasources.dart';
import 'package:club_app/data/models/models.dart';

void main() {
  TestWidgetsFlutterBinding.ensureInitialized();

  setUpAll(() async {
    SharedPreferences.setMockInitialValues({});
    await Session.init();
    await LocalStore.instance.init();
    await Session.setDataMode('offline');
  });

  setUp(() async {
    await LocalStore.instance.reset();
  });

  group('v1.8 学生身份识别：身份证核验绑定 + 手机号密码登录', () {
    test('首次绑定成功后可用手机号 + 密码登录', () async {
      final auth = AuthMockDataSource();
      // 演示花名册里 张明 对应 userId 1001
      final bound = await auth.studentBind(
          '计算机2401', '张明', '360101200901010011', '13900002001', 'stu12345');
      expect(bound.userKind, 0);
      expect(bound.userId, 1001);
      expect(bound.bound, isTrue);

      final logged = await auth.studentLogin('13900002001', 'stu12345');
      expect(logged.userId, 1001);
      expect(logged.userKind, 0);
    });

    test('身份证不匹配时绑定失败', () async {
      final auth = AuthMockDataSource();
      expect(
        () => auth.studentBind(
            '计算机2401', '张明', '000000000000000000', '13900002002', 'stu12345'),
        throwsA(isA<Exception>()),
      );
    });

    test('弱密码被拒绝：纯数字与纯字母都不行', () async {
      final auth = AuthMockDataSource();
      expect(
        () => auth.studentBind(
            '计算机2401', '李欣', '360101200901010012', '13900002003', '12345678'),
        throwsA(isA<Exception>()),
      );
      expect(
        () => auth.studentBind(
            '计算机2401', '李欣', '360101200901010012', '13900002003', 'abcdefgh'),
        throwsA(isA<Exception>()),
      );
    });

    test('手机号格式校验：不是 11 位手机号要报错', () async {
      final auth = AuthMockDataSource();
      expect(
        () => auth.studentBind(
            '计算机2401', '张明', '360101200901010011', '12345', 'stu12345'),
        throwsA(isA<Exception>()),
      );
    });

    test('密码错误时登录失败', () async {
      final auth = AuthMockDataSource();
      await auth.studentBind(
          '计算机2401', '张明', '360101200901010011', '13900002004', 'stu12345');
      expect(
        () => auth.studentLogin('13900002004', 'wrongpass'),
        throwsA(isA<Exception>()),
      );
    });

    test('未绑定时不能用手机号密码登录', () async {
      final auth = AuthMockDataSource();
      expect(
        () => auth.studentLogin('13900009999', 'whatever1'),
        throwsA(isA<Exception>()),
      );
    });

    test('studentVerify 只核对身份不登录', () async {
      final auth = AuthMockDataSource();
      expect(await auth.studentVerify('计算机2401', '张明', '360101200901010011'),
          isTrue);
      expect(await auth.studentVerify('计算机2401', '张明', '000000000000000000'),
          isFalse);
    });
  });

  group('v1.8 批量添加成员（需求 4）', () {
    test('批量加入多名学生，重复的自动跳过', () async {
      final club = ClubMockDataSource();
      final store = LocalStore.instance;
      // 挑一个还没有这两名学生的社团，避免撞上种子成员
      final roster = store.roster;
      final ids = roster.take(2).map((r) => r['id'] as int).toList();
      final userIds = roster.take(2).map((r) => r['userId'] as int).toList();
      final teamId = store.teams
          .firstWhere((t) {
            final tid = t['id'] as int;
            return !store.members.any((m) =>
                m['teamId'] == tid &&
                m['status'] == 1 &&
                userIds.contains(m['userId']));
          })['id'] as int;

      final added = await club.batchAddMembers(teamId, ids, role: 0);
      expect(added, 2);

      // 再次批量加入同两人：应全部跳过
      final again = await club.batchAddMembers(teamId, ids, role: 0);
      expect(again, 0);

      // 成员关系确实写进去了
      final members = store.members
          .where((m) => m['teamId'] == teamId && m['status'] == 1)
          .toList();
      expect(members.length, greaterThanOrEqualTo(2));
    });

    test('空列表不报错也不加人', () async {
      final club = ClubMockDataSource();
      final teamId = LocalStore.instance.teams.first['id'] as int;
      expect(await club.batchAddMembers(teamId, []), 0);
    });
  });

  group('v1.8 归档找回（需求 1）', () {
    test('删除的社团进归档，恢复后社团与成员都回来', () async {
      final store = LocalStore.instance;
      final club = ClubMockDataSource();
      final team = store.teams.first;
      final teamId = team['id'] as int;
      final teamName = team['teamName'].toString();

      // 删之前先放一个成员进去
      final roster = store.roster.first;
      final userId = roster['userId'] as int;
      await club.batchAddMembers(teamId, [roster['id'] as int], role: 0);
      final beforeCount = store.members
          .where((m) => m['teamId'] == teamId && m['status'] == 1)
          .length;

      // 模拟删除：挪到归档集合
      store.teams.removeWhere((t) => t['id'] == teamId);
      store.archives.add({
        'id': 900,
        'teamId': teamId,
        'teamName': teamName,
        'categoryId': team['categoryId'],
        'hasTop': team['hasTop'] ?? '0',
        'createTime': team['createTime'] ?? '2026-09-01 08:00:00',
        'members': [
          {'userId': userId, 'role': 0, 'status': 1, 'joinTime': '2026-09-01 08:00:00'}
        ],
      });
      await store.persist();

      // 归档列表能看到
      final archived = await club.archivedTeams();
      expect(archived.any((a) => a.teamName == teamName), isTrue);

      // 恢复
      await club.restoreTeam(900);
      final restored = store.teams.firstWhere((t) => t['teamName'] == teamName);
      final newId = restored['id'] as int;
      expect(newId, isNot(teamId)); // 用新 ID 重建
      final afterCount = store.members
          .where((m) => m['teamId'] == newId && m['status'] == 1)
          .length;
      expect(afterCount, greaterThanOrEqualTo(1));
      expect(beforeCount, greaterThanOrEqualTo(1));

      // 恢复后归档清空
      expect((await club.archivedTeams()).any((a) => a.id == 900), isFalse);
    });

    test('彻底删除归档记录', () async {
      final store = LocalStore.instance;
      final club = ClubMockDataSource();
      store.archives.add({'id': 901, 'teamId': 999, 'teamName': '待清除'});
      await store.persist();
      await club.purgeArchive(901);
      expect((await club.archivedTeams()).any((a) => a.id == 901), isFalse);
    });
  });

  group('v1.8 统一关键字模糊搜索（需求 3）', () {
    test('花名册关键字：姓名 / 班级 / 手机号任一命中', () async {
      final roster = RosterMockDataSource();
      final store = LocalStore.instance;
      final sample = store.roster.first;
      final name = sample['realName'].toString();
      final className = sample['className'].toString();
      final phone = (sample['phone'] ?? '').toString();

      final byName = await roster.list(keyword: name);
      expect(byName.records.any((s) => s.realName == name), isTrue);

      final byClass = await roster.list(keyword: className);
      expect(byClass.records.isNotEmpty, isTrue);
      expect(byClass.records.every((s) => s.className == className), isTrue);

      if (phone.isNotEmpty) {
        final byPhone = await roster.list(keyword: phone);
        expect(byPhone.records.any((s) => s.phone == phone), isTrue);
      }
    });

    test('关键字为空时返回全部', () async {
      final roster = RosterMockDataSource();
      final all = await roster.list();
      final none = await roster.list(keyword: '');
      expect(none.records.length, all.records.length);
    });
  });

  group('v1.8 模型：ArchivedTeam 与 LoginResult', () {
    test('ArchivedTeam 解析服务端返回', () {
      final a = ArchivedTeam.fromJson({
        'id': 3,
        'teamId': 12,
        'teamName': '吉他社',
        'leader': '张三',
        'location': '综合楼 302',
        'deletedByName': 'admin',
      });
      expect(a.id, 3);
      expect(a.teamId, 12);
      expect(a.teamName, '吉他社');
      expect(a.deletedByName, 'admin');
    });

    test('LoginResult 解析 mustChangePassword 与 bindStatus', () {
      final r = LoginResult.fromJson({
        'token': 't',
        'userId': 1,
        'username': 'u',
        'nickname': 'n',
        'isAdmin': 0,
        'userKind': 0,
        'mustChangePassword': 1,
        'bindStatus': 1,
      });
      expect(r.mustChangePassword, isTrue);
      expect(r.bound, isTrue);
    });
  });
}
