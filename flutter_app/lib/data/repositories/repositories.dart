// 仓储装配层：按 useMock 开关选择 mock / api 数据源实现
// 说明：各 DataSource 抽象接口即仓储边界，viewmodels 仅依赖抽象接口
import '../../core/api_client.dart';
import '../../core/config.dart';
import '../datasources/browse_datasources.dart';
import '../datasources/manage_datasources.dart';

class Repos {
  static late final AuthDataSource auth;
  static late final HomeDataSource home;
  static late final ClubDataSource club;
  static late final NewsDataSource news;
  static late final SignupDataSource signup;
  static late final NotificationDataSource notification;
  static late final StatsDataSource stats;
  static late final TeamApplyDataSource teamApply;
  static late final RosterDataSource roster;
  static late final TeacherDataSource teacher;
  static late final AttendanceDataSource attendance;
  static late final LeaveDataSource leave;
  static late final ReportDataSource report;
  static late final ConfigDataSource config;

  static void init() {
    final api = ApiClient();
    if (AppConfig.useMock) {
      auth = AuthMockDataSource();
      home = HomeMockDataSource();
      club = ClubMockDataSource();
      news = NewsMockDataSource();
      signup = SignupMockDataSource();
      notification = NotificationMockDataSource();
      stats = StatsMockDataSource();
      teamApply = TeamApplyMockDataSource();
      roster = RosterMockDataSource();
      teacher = TeacherMockDataSource();
      attendance = AttendanceMockDataSource();
      leave = LeaveMockDataSource();
      report = ReportMockDataSource();
      config = ConfigMockDataSource();
    } else {
      auth = AuthApiDataSource(api);
      home = HomeApiDataSource(api);
      club = ClubApiDataSource(api);
      news = NewsApiDataSource(api);
      signup = SignupApiDataSource(api);
      notification = NotificationApiDataSource(api);
      stats = StatsApiDataSource(api);
      teamApply = TeamApplyApiDataSource(api);
      roster = RosterApiDataSource(api);
      teacher = TeacherApiDataSource(api);
      attendance = AttendanceApiDataSource(api);
      leave = LeaveApiDataSource(api);
      report = ReportApiDataSource(api);
      config = ConfigApiDataSource(api);
    }
  }
}
