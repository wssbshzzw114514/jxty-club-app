// v1.7 回归测试：数据源可切换 / 花名册编辑与社团归属 / 管理员直管
// 运行：flutter test test/v17_test.dart
import 'package:flutter_test/flutter_test.dart';
import 'package:shared_preferences/shared_preferences.dart';

import 'package:club_app/core/local_store.dart';
import 'package:club_app/core/session.dart';
import 'package:club_app/data/repositories/repositories.dart';
import 'package:club_app/viewmodels/manager_admin_viewmodels.dart';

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
    await Session.clear();
    await Session.setDataMode('offline');
    await Repos.reload();
  });

  group('数据源探测（v1.6 配了地址却读不到服务器数据的根因）', () {
    test('地址格式不对：直接给出明确原因，不发请求', () async {
      final result = await Repos.probeBackend(apiBase: '192.168.1.10:8888');
      expect(result.ok, false);
      expect(result.error, contains('http'));
    });

    test('地址为空：提示没有填写服务器地址', () async {
      final result = await Repos.probeBackend(apiBase: '');
      expect(result.ok, false);
      expect(result.error, contains('地址'));
    });

    test('连不上：返回可读错误而不是静默回落', () async {
      final result = await Repos.probeBackend(apiBase: 'http://127.0.0.1:1', timeoutMs: 800);
      expect(result.ok, false);
      expect(result.error, isNotNull);
      expect(result.error!.isNotEmpty, true);
    });

    test('仅联网模式：连不上也不使用内置数据', () async {
      await Session.setApiBase('http://127.0.0.1:1');
      await Session.setDataMode('online');
      final result = await Repos.reload();
      expect(result.ok, false);
      expect(Repos.isOffline, false, reason: 'online 模式不允许静默回落到演示数据');
      expect(Repos.lastProbe?.ok, false);

      // 恢复离线，避免影响后续用例
      await Session.setDataMode('offline');
      await Repos.reload();
      expect(Repos.isOffline, true);
    });

    test('离线模式：明确标记为离线演示数据', () async {
      final result = await Repos.reload();
      expect(Repos.isOffline, true);
      expect(result.ok, false);
      expect(result.error, contains('离线'));
    });
  });

  group('花名册编辑与社团归属（与服务端 WebUI 对齐）', () {
    test('编辑学生：姓名/班级/性别/手机号生效', () async {
      final vm = RosterViewModel();
      await vm.init();
      final first = vm.students.first;

      final err = await vm.updateStudent(
        first.id,
        realName: '改名测试',
        className: '测试班级X',
        gender: '女',
        phone: '13800000000',
      );
      expect(err, null);

      final updated = (await Repos.roster.list()).records
          .firstWhere((e) => e.id == first.id);
      expect(updated.realName, '改名测试');
      expect(updated.className, '测试班级X');
      expect(updated.gender, '女');
      expect(updated.phone, '13800000000');
    });

    test('删除学生：列表中不再出现', () async {
      final vm = RosterViewModel();
      await vm.init();
      final target = vm.students.first;

      final err = await vm.deleteStudent(target.id);
      expect(err, null);

      final after = await Repos.roster.list();
      expect(after.records.any((e) => e.id == target.id), false);
    });

    test('批量删除：一次删除多名', () async {
      final vm = RosterViewModel();
      await vm.init();
      final ids = vm.students.take(2).map((e) => e.id).toList();
      final err = await vm.batchDelete(ids);
      expect(err, null);
      final after = await Repos.roster.list();
      expect(after.records.any((e) => ids.contains(e.id)), false);
    });

    test('加入社团 → 改角色 → 移出', () async {
      final vm = RosterViewModel();
      await vm.init();
      final student = vm.students.first;
      final teamId = LocalStore.instance.teams.first['id'] as int;

      // 先清掉该生已有成员关系，保证用例可重复
      for (final link in await Repos.roster.teams(student.id)) {
        await Repos.roster.removeTeam(student.id, link.memberId);
      }

      final addErr = await vm.addStudentTeam(student.id, teamId, role: 2);
      expect(addErr, null);

      var links = await Repos.roster.teams(student.id);
      final active = links.where((l) => l.status == 1).toList();
      expect(active.length, 1);
      expect(active.first.teamId, teamId);
      expect(active.first.role, 2);
      expect(active.first.roleLabel, '社长');

      final roleErr = await vm.setStudentTeamRole(student.id, active.first.memberId, 3);
      expect(roleErr, null);
      links = await Repos.roster.teams(student.id);
      final afterRole = links.firstWhere((l) => l.memberId == active.first.memberId);
      expect(afterRole.role, 3);
      expect(afterRole.roleLabel, '指导教师');

      final rmErr = await vm.removeStudentTeam(student.id, active.first.memberId);
      expect(rmErr, null);
      links = await Repos.roster.teams(student.id);
      expect(links.firstWhere((l) => l.memberId == active.first.memberId).status, 0,
          reason: '移出是逻辑删除，记录保留');
    });

    test('重复加入同一社团被拒绝', () async {
      final vm = RosterViewModel();
      await vm.init();
      final student = vm.students.first;
      final teamId = LocalStore.instance.teams.first['id'] as int;
      for (final link in await Repos.roster.teams(student.id)) {
        await Repos.roster.removeTeam(student.id, link.memberId);
      }
      expect(await vm.addStudentTeam(student.id, teamId), null);
      final second = await vm.addStudentTeam(student.id, teamId);
      expect(second, isNotNull);
    });

    test('按社团筛选花名册', () async {
      final vm = RosterViewModel();
      await vm.init();
      final teamId = LocalStore.instance.teams.first['id'] as int;
      vm.selectTeam(teamId);
      await vm.loadStudents();
      // 筛选结果里每个学生都应确实属于该社团
      for (final s in vm.students) {
        final links = await Repos.roster.teams(s.id);
        expect(links.any((l) => l.teamId == teamId && l.status == 1), true);
      }
    });

    test('导出 CSV：带 BOM 与表头', () async {
      final vm = RosterViewModel();
      await vm.init();
      final bytes = await vm.exportCsv();
      expect(bytes.length, greaterThan(10));
      // UTF-8 BOM: EF BB BF
      expect(bytes.take(3).toList(), [0xEF, 0xBB, 0xBF]);
    });
  });

  group('管理员直管入口（APP 侧）', () {
    test('管理员 loadTeams 得到全部社团，普通社长只看自己管理的', () async {
      await Session.save(
        token: 't',
        userKind: 2,
        profile: {'userId': 9001, 'isSuper': true, 'permissions': '*'},
      );
      final adminVm = ManagerViewModel();
      await adminVm.loadTeams();
      expect(adminVm.isPlatformAdmin, true);
      expect(adminVm.myTeams.length, LocalStore.instance.teams.length);

      await Session.clear();
      await Session.save(
        token: 't2',
        userKind: 0,
        profile: {'userId': 1001},
      );
      final presidentVm = ManagerViewModel();
      await presidentVm.loadTeams();
      expect(presidentVm.isPlatformAdmin, false);
      expect(presidentVm.myTeams.length, lessThan(LocalStore.instance.teams.length));
    });
  });
}
