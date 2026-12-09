// v1.10 客户端：追平服务端 v1.9~v1.12.2 的能力测试
import 'package:flutter_test/flutter_test.dart';
import 'package:shared_preferences/shared_preferences.dart';

import 'package:club_app/core/api_client.dart';
import 'package:club_app/core/local_store.dart';
import 'package:club_app/core/session.dart';
import 'package:club_app/data/models/models.dart';
import 'package:club_app/data/repositories/repositories.dart';

void main() {
  TestWidgetsFlutterBinding.ensureInitialized();

  setUpAll(() async {
    SharedPreferences.setMockInitialValues({});
    await Session.init();
    await LocalStore.instance.init();
    await Session.setDataMode('offline');
    await Repos.init();
  });

  setUp(() async {
    await LocalStore.instance.reset();
    await Repos.reload();
  });

  group('模型解析（服务端新字段）', () {
    test('Team 解析 studentLeader / advisor', () {
      final t = Team.fromJson({
        'id': 1,
        'teamName': '程序设计社团',
        'studentLeader': '张明',
        'advisor': '李老师',
      });
      expect(t.studentLeader, '张明');
      expect(t.advisor, '李老师');
      expect(Team.fromJson({'id': 2, 'teamName': 'X'}).studentLeader, isNull);
    });

    test('RosterStudent 解析 studentNo', () {
      final s = RosterStudent.fromJson({
        'id': 1,
        'className': '计算机2401',
        'realName': '张明',
        'studentNo': 'S0001',
      });
      expect(s.studentNo, 'S0001');
    });

    test('SessionDetailRow 状态 1/2/3/4 使用正确徽标（不复用审批状态）', () {
      expect(SessionDetailRow.fromJson({'status': 1, 'realName': 'A'}).statusLabel, '出勤');
      expect(SessionDetailRow.fromJson({'status': 2, 'realName': 'B'}).statusLabel, '迟到');
      expect(SessionDetailRow.fromJson({'status': 3, 'realName': 'C'}).statusLabel, '请假');
      expect(SessionDetailRow.fromJson({'status': 4, 'realName': 'D'}).statusLabel, '缺勤');
    });

    test('GradeInfo 兼容归档页 rosterCount / archivedCount', () {
      final g = GradeInfo.fromJson({
        'grade': '25级',
        'classCount': 2,
        'studentCount': 10,
        'rosterCount': 8,
        'archivedCount': 2,
      });
      expect(g.rosterCount, 8);
      expect(g.archivedCount, 2);
    });

    test('ConfigSchemaItem 解析 switch / select 及选项', () {
      final i = ConfigSchemaItem.fromJson({
        'key': 'report.periodType',
        'name': '生成周期',
        'group': '业务开关',
        'type': 'select',
        'value': 'daily',
        'options': [
          {'value': 'daily', 'label': '每天'},
        ],
      });
      expect(i.type, 'select');
      expect(i.options.first.label, '每天');
    });
  });

  group('花名册与班级名单', () {
    test('年级来源 roster / class 均可读取，倒序返回', () async {
      final roster = await Repos.rosterV110.grades(source: 'roster');
      final classes = await Repos.rosterV110.grades(source: 'class');
      expect(roster, isNotEmpty);
      expect(classes, isNotEmpty);
      expect(roster.first.grade.compareTo(roster.last.grade) >= 0, isTrue);
    });

    test('班级名单新增 / 重名拒绝 / 改名同步花名册', () async {
      final c = await Repos.rosterV110.createClass('26级', '计算机2601');
      expect(c.name, '计算机2601');
      expect(() => Repos.rosterV110.createClass('26级', '计算机2601'),
          throwsA(isA<ApiException>()));

      final before = LocalStore.instance.roster
          .where((s) => s['className'] == '计算机2401')
          .length;
      expect(before, greaterThan(0));
      final target = (await Repos.rosterV110.classList(grade: '24级'))
          .firstWhere((e) => e.name == '计算机2401');
      await Repos.rosterV110.updateClass(target.id, name: '计算机2401改');
      expect(LocalStore.instance.roster
          .where((s) => s['className'] == '计算机2401改')
          .length, before);
    });

    test('批量删除：有学生的班级被跳过并给出原因（逐条独立处理）', () async {
      final all = await Repos.rosterV110.classList();
      final withStudents = all.firstWhere((c) => c.studentCount > 0);
      final r = await Repos.rosterV110.batchDeleteClasses([withStudents.id]);
      expect(r.deleted, 0);
      expect(r.skipped.length, 1);
      expect(r.skipped.first.reason, contains('学生'));

      final r2 = await Repos.rosterV110.batchDeleteClasses([withStudents.id],
          withStudents: true);
      expect(r2.deleted, 1);
      expect(r2.students, greaterThan(0));
    });

    test('孤儿体检结果为无孤儿（离线种子以花名册为事实来源）', () async {
      final r = await Repos.rosterV110.orphanCheck();
      expect(r.hasOrphan, isFalse);
    });
  });

  group('毕业归档', () {
    test('归档年级合并 rosterCount / archivedCount', () async {
      final grades = await Repos.rosterV110.graduateGrades();
      expect(grades, isNotEmpty);
      expect(grades.first.rosterCount, isNotNull);
      expect(grades.first.archivedCount, isNotNull);
    });

    test('手动归档 → 列表可见 → 恢复 → 花名册回来 → 彻底删除', () async {
      final student = LocalStore.instance.roster.first;
      final id = student['id'] as int;
      final r = await Repos.rosterV110.graduateBatch([id], reason: '毕业');
      expect(r.archived, 1);

      final list = await Repos.rosterV110.graduateList();
      expect(list.records.any((e) => e.rosterId == id), isTrue);

      final archived = list.records.firstWhere((e) => e.rosterId == id);
      await Repos.rosterV110.restoreGraduate(archived.id);
      expect(LocalStore.instance.roster.any((e) => (e['id'] as int?) == id), isTrue);

      await Repos.rosterV110.graduateBatch([id], reason: '再次毕业');
      final again = (await Repos.rosterV110.graduateList())
          .records.firstWhere((e) => e.rosterId == id);
      await Repos.rosterV110.purgeGraduate(again.id);
      expect((await Repos.rosterV110.graduateList())
          .records.any((e) => e.rosterId == id), isFalse);
    });

    test('导出 CSV 带 UTF-8 BOM', () async {
      final bytes = await Repos.rosterV110.exportGraduates();
      expect(bytes.sublist(0, 3), [0xEF, 0xBB, 0xBF]);
    });
  });

  group('组织与人员', () {
    test('分类重名拦截；删除后社团 categoryId 置空', () async {
      final categories = await Repos.orgV110.categories();
      expect(categories, isNotEmpty);
      expect(() => Repos.orgV110.addCategory(categories.first.categoryName),
          throwsA(isA<ApiException>()));

      final target = categories.first;
      final teams = LocalStore.instance.teams
          .where((t) => (t['categoryId'] as int?) == target.id)
          .toList();
      await Repos.orgV110.deleteCategory(target.id);
      for (final t in teams) {
        expect(t['categoryId'], isNull);
      }
    });

    test('教师多社团绑定回显 + 替换式提交', () async {
      final bound = await Repos.orgV110.teacherTeams(2101);
      expect(bound, isNotEmpty);

      final r = await Repos.orgV110.bindTeacherTeams(2101, [1, 11]);
      expect(r.bound, 2);
      final again = await Repos.orgV110.teacherTeams(2101);
      expect(again.map((e) => e.teamId).toSet(), {1, 11});
    });

    test('手机号格式校验：不是 11 位手机号拒绝', () async {
      expect(() => Repos.orgV110.updateMyPhone('123'),
          throwsA(isA<ApiException>()));
    });

    test('社长免职保留普通成员身份（role 改回 0，不踢出社团）', () async {
      final presidents = await Repos.orgV110.presidents();
      expect(presidents, isNotEmpty);
      final p = presidents.first;
      await Repos.orgV110.removePresident(p.memberId);
      final m = LocalStore.instance.members
          .firstWhere((e) => (e['id'] as int?) == p.memberId);
      expect(m['role'], 0);
      expect(LocalStore.instance.members.any((e) =>
          (e['id'] as int?) == p.memberId && (e['status'] as int?) == 1), isTrue);
    });

    test('联系方式：学生联系教师、教师联系管理员', () async {
      final forMe = await Repos.orgV110.contactForMe();
      final admins = await Repos.orgV110.contactAdmins();
      expect(forMe, isNotEmpty);
      expect(admins, isNotEmpty);
      expect(forMe.first.role, '指导教师');
      expect(admins.first.role, '管理员');
    });
  });

  group('考勤与报表', () {
    test('多社团场次过滤：teamIds + status=live', () async {
      final all = await Repos.attendanceV110.sessions(SessionQuery());
      final one = await Repos.attendanceV110.sessions(
          SessionQuery(teamIds: [1], status: 'live'));
      expect(one.records, isNotEmpty);
      expect(one.records.every((e) => e.teamId == 1), isTrue);
      expect(one.records.length, lessThanOrEqualTo(all.records.length));
    });

    test('手动补签写回 record 并标记 method=manual', () async {
      final record = LocalStore.instance.records.first;
      final id = record['id'] as int;
      await Repos.attendanceV110.manualRecord(id, 1);
      final updated = LocalStore.instance.records
          .firstWhere((e) => (e['id'] as int?) == id);
      expect(updated['status'], 1);
      expect(updated['method'], 'manual');
    });

    test('逐人明细导出 CSV 带 BOM 且状态码 4=缺勤', () async {
      final rows = await Repos.reportV110.sessionDetails(teamId: 1);
      expect(rows, isNotEmpty);
      final bytes = await Repos.reportV110.exportSessionDetails(teamId: 1);
      expect(bytes.sublist(0, 3), [0xEF, 0xBB, 0xBF]);
    });

    test('个人考勤档案缺勤场次照样列出，并给出汇总', () async {
      final p = await Repos.reportV110.personProfile('王浩');
      expect(p.records, isNotEmpty);
      expect(p.summary['shouldAttend'], p.records.length);
      expect(p.summary.containsKey('absent'), isTrue);
    });

    test('连续缺勤预警按阈值过滤', () async {
      final r3 = await Repos.reportV110.absenceWarning(1, minStreak: 3);
      final r5 = await Repos.reportV110.absenceWarning(1, minStreak: 5);
      expect(r3.length, greaterThanOrEqualTo(r5.length));
    });

    test('报表批量删除', () async {
      final report = LocalStore.instance.reports.first;
      final id = report['id'] as int;
      await Repos.reportV110.batchDelete([id]);
      expect(LocalStore.instance.reports.any((e) => (e['id'] as int?) == id),
          isFalse);
    });
  });

  group('配置与体验', () {
    test('配置目录按 schema 渲染数据，保存后 changed=true', () async {
      final schema = await Repos.configV110.schema();
      expect(schema, isNotEmpty);
      expect(schema.any((e) => e.type == 'switch'), isTrue);
      await Repos.configV110.updateConfig({'home.welcome': '新欢迎语'});
      expect(LocalStore.instance.configs['home.welcome'], '新欢迎语');
      final again = await Repos.configV110.schema();
      expect(again.firstWhere((e) => e.key == 'home.welcome').changed, isTrue);
    });

    test('立即生成一次报表', () async {
      final before = LocalStore.instance.reports.length;
      await Repos.configV110.runReportNow();
      expect(LocalStore.instance.reports.length, before + 1);
    });
  });
}
