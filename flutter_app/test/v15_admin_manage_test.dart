// v1.5 管理员直管任意社团 + 全员可审批入团/退团 离线回归测试
// 运行：flutter test test/v15_admin_manage_test.dart
import 'package:flutter_test/flutter_test.dart';
import 'package:shared_preferences/shared_preferences.dart';

import 'package:club_app/core/local_store.dart';
import 'package:club_app/core/session.dart';
import 'package:club_app/data/datasources/apply_datasources.dart';
import 'package:club_app/data/repositories/repositories.dart';
import 'package:club_app/viewmodels/manager_admin_viewmodels.dart';

void main() {
  TestWidgetsFlutterBinding.ensureInitialized();

  setUpAll(() async {
    SharedPreferences.setMockInitialValues({});
    await Session.init();
    await LocalStore.instance.init();
    // Repos 内部为 late final，只能初始化一次；固定 offline 避免网络探测
    await Session.setDataMode('offline');
    await Repos.init();
  });

  setUp(() async {
    await LocalStore.instance.reset();
    await Session.clear();
  });

  test('A：超管 loadTeams() 得到全部社团（不受成员关系过滤）', () async {
    await Session.save(
      token: 't',
      userKind: 2,
      profile: {'userId': 9001, 'isSuper': true, 'permissions': '*'},
    );
    final vm = ManagerViewModel();
    await vm.loadTeams();
    expect(vm.isPlatformAdmin, true);
    expect(vm.myTeams.length, LocalStore.instance.teams.length,
        reason: '管理员应看到全部社团，而非仅自己加入的社团');
  });

  test('A2：社长账号仍只看到自己加入的社团', () async {
    // userId=1001 是社团 1 的社长（role=2），但未加入全部社团
    await Session.save(
      token: 't',
      userKind: 0,
      profile: {'userId': 1001},
    );
    final vm = ManagerViewModel();
    await vm.loadTeams();
    expect(vm.isPlatformAdmin, false);
    expect(vm.myTeams.isNotEmpty, true);
    // 非管理员只返回与本人存在成员关系的社团
    final myTeamIds = LocalStore.instance.members
        .where((m) => m['userId'] == 1001 && m['status'] == 1)
        .map((m) => m['teamId'])
        .toSet();
    expect(vm.myTeams.every((t) => myTeamIds.contains(t.id)), true);
  });

  test('B：社长账号可看到种子入团申请，审批后成员增加', () async {
    // userId=1001 为社团 1 的 role=2 成员（社长）
    await Session.save(
      token: 't',
      userKind: 0,
      profile: {'userId': 1001},
    );
    final ds = JoinApplyMockDataSource();
    final pending = await ds.list(status: 0);
    expect(pending.any((a) => a.id == 91), true,
        reason: '种子应含待审批入团申请 91');
    final apply = pending.firstWhere((a) => a.id == 91);
    // JoinApply 模型不暴露 userId，从底层种子行取申请人 id
    final raw = LocalStore.instance.joinApplies
        .firstWhere((a) => a['id'] == 91);
    final uid = raw['userId'] as int;
    int countMembers() => LocalStore.instance.members
        .where((m) =>
            m['teamId'] == apply.teamId &&
            m['userId'] == uid &&
            m['status'] == 1)
        .length;

    final before = countMembers();
    await ds.approve(91);
    final after = countMembers();
    expect(after, before + 1, reason: '审批通过后应新增对应成员');
  });
}
