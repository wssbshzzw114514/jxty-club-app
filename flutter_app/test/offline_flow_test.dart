// v1.1 离线模式回归测试：覆盖内置账号登录、社团、考勤、请假、报表、持久化
// 运行：flutter test test/offline_flow_test.dart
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

  Future<void> login(int userKind, int userId, String name) async {
    await Session.save(
      token: 'offline-test-token',
      userKind: userKind,
      profile: {
        'userId': userId,
        'username': name,
        'nickname': name,
        'isAdmin': userKind == 2,
        'userKind': userKind,
      },
    );
  }

  test('种子数据：班级/社团/学生已扩充，admin + teacher 存在', () {
    final s = LocalStore.instance;
    // v1.5 扩充测试数据后：4 班级 / 8 社团 / 10 学生
    expect(s.classes.length, greaterThanOrEqualTo(4));
    expect(s.teams.length, greaterThanOrEqualTo(8));
    expect(s.roster.length, greaterThanOrEqualTo(10));
    expect(s.accounts.any((a) => a['username'] == 'admin'), isTrue);
    expect(s.accounts.any((a) => a['username'] == 'teacher'), isTrue);
  });

  test('离线登录：三类账号成功、错误凭证拒绝', () async {
    final auth = AuthMockDataSource();
    final admin = await auth.teacherLogin('admin', '123456');
    expect(admin.userKind, 2);
    expect(admin.token, startsWith('offline-'));
    final teacher = await auth.teacherLogin('teacher', '123456');
    expect(teacher.userKind, 1);
    // v1.8：学生先绑定（核验身份 + 设置手机号密码），再用手机号密码登录
    final bound = await auth.studentBind(
        '计算机2401', '张明', '360101200901010011', '13900001001', 'stu12345');
    expect(bound.userKind, 0);
    expect(bound.userId, 1001);
    expect(bound.bound, isTrue);

    final student = await auth.studentLogin('13900001001', 'stu12345');
    expect(student.userKind, 0);
    expect(student.userId, 1001);

    expect(() => auth.teacherLogin('admin', 'wrong'), throwsA(isA<ApiException>()));
    // 身份不匹配时绑定失败
    expect(() => auth.studentBind(
        '计算机2401', '张明', '000000000000000000', '13900001002', 'stu12345'),
        throwsA(isA<ApiException>()));
    // 手机号密码错误时登录失败
    expect(() => auth.studentLogin('13900001001', 'wrongpass'),
        throwsA(isA<ApiException>()));
  });

  test('学生加入社团后持久化，退出后成员关系移除', () async {
    // 王浩(1003) 种子中只在篮球社(2)，用吉他社(3)测试加入/退出
    await login(0, 1003, '王浩');
    final club = ClubMockDataSource();
    expect((await club.myTeams()).any((t) => t.id == 3), isFalse);
    await club.join(3);
    expect((await club.myTeams()).any((t) => t.id == 3), isTrue);
    // 模拟重启：重新读取持久化状态
    await LocalStore.instance.init();
    expect((await club.myTeams()).any((t) => t.id == 3), isTrue);
    await club.quit(3);
    expect((await club.myTeams()).any((t) => t.id == 3), isFalse);
  });

  test('考勤：发起场次 → 签到 → 重复拒绝 → 报表含出勤', () async {
    await login(1, 2, 'teacher');
    final attendance = AttendanceMockDataSource();
    final session = await attendance.createSession(1, '离线测试例会', 30, 10);
    expect(session.code.length, 6);
    expect(LocalStore.instance.sessions.any((s) => s['id'] == session.id), isTrue);

    await login(0, 1001, '张明');
    final first = await attendance.checkin(code: session.code);
    expect(first.status, 1);
    expect(() => attendance.checkin(code: session.code), throwsA(isA<ApiException>()));

    await login(1, 2, 'teacher');
    final detail = await attendance.sessionDetail(session.id);
    expect(detail.members.any((m) => m.userId == 1001 && m.status == 1), isTrue);

    final report = ReportMockDataSource();
    await report.generate();
    final reports = await report.list();
    expect(reports.records.isNotEmpty, isTrue);
    final rd = await report.detail(reports.records.first.id);
    expect(rd.items.isNotEmpty, isTrue);
  });

  test('请假审批持久化，报表统计请假', () async {
    await login(0, 1002, '李欣');
    final leave = LeaveMockDataSource();
    await leave.apply(1, '2026-12-01 09:00:00', '2026-12-01 11:00:00', '离线测试请假');
    await login(1, 2, 'teacher');
    final pending = await leave.list(status: 0);
    expect(pending.isNotEmpty, isTrue);
    await leave.approve(pending.first.id);
    // my() 按当前登录用户过滤，切回学生身份再查
    await login(0, 1002, '李欣');
    final mine = await leave.my();
    expect(mine.any((l) => l.status == 1), isTrue);

    await LocalStore.instance.init();
    expect(LocalStore.instance.leaves.any((l) => l['status'] == 1), isTrue);
  });

  test('配置更新与恢复演示数据', () async {
    final config = ConfigMockDataSource();
    await config.update({'home.welcome': 'v1.1 离线测试欢迎语'});
    expect((await config.getAll())['home.welcome'], 'v1.1 离线测试欢迎语');
    await LocalStore.instance.init();
    expect((await config.getAll())['home.welcome'], 'v1.1 离线测试欢迎语');
    await LocalStore.instance.reset();
    expect((await config.getAll())['home.welcome'], isNot('v1.1 离线测试欢迎语'));
  });
}
