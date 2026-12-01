// 管理类数据源：花名册 / 教师 / 考勤 / 请假 / 报表 / 配置（§2.2-§2.7）
import '../../core/api_client.dart';
import '../models/models.dart';
import 'base.dart';

/// 花名册（§2.2）
abstract class RosterDataSource {
  Future<List<String>> classes();
  Future<List<String>> names(String className);
  Future<RosterImportResult> import(String filePath, String fileName,
      {String mode = 'append', List<int>? bytes});
  Future<PageData<RosterStudent>> list(
      {String? className, String? realName, int currentPage = 1, String? semester});
  Future<void> addStudent(String className, String realName, String idCard);
  Future<void> disable(int id);
  Future<void> enable(int id);
}

class RosterApiDataSource extends ApiDataSource implements RosterDataSource {
  RosterApiDataSource(super.api);

  @override
  Future<List<String>> classes() async =>
      ((await api.get('/api/roster/classes') as Map)['classes'] as List)
          .map((e) => e.toString())
          .toList();

  @override
  Future<List<String>> names(String className) async =>
      ((await api.get('/api/roster/names', query: {'className': className})
              as Map)['names'] as List)
          .map((e) => e.toString())
          .toList();

  @override
  Future<RosterImportResult> import(String filePath, String fileName,
          {String mode = 'append', List<int>? bytes}) async =>
      RosterImportResult.fromJson(((bytes != null)
              ? await api.uploadBytes('/api/roster/import', bytes, fileName,
                  extra: {'mode': mode})
              : await api.upload('/api/roster/import', filePath, fileName,
                  extra: {'mode': mode}))
          as Map<String, dynamic>);

  @override
  Future<PageData<RosterStudent>> list(
          {String? className,
          String? realName,
          int currentPage = 1,
          String? semester}) async =>
      PageData.fromJson(
        (await api.get('/api/roster/list', query: {
          'currentPage': currentPage,
          'pageSize': 20,
          if (className != null && className.isNotEmpty) 'className': className,
          if (realName != null && realName.isNotEmpty) 'realName': realName,
          if (semester != null && semester.isNotEmpty) 'semester': semester,
        }) as Map)
            .cast<String, dynamic>(),
        RosterStudent.fromJson,
      );

  @override
  Future<void> addStudent(String className, String realName, String idCard) =>
      api.post('/api/roster/student',
          data: {'className': className, 'realName': realName, 'idCard': idCard});

  @override
  Future<void> disable(int id) => api.put('/api/roster/student/$id/disable');

  @override
  Future<void> enable(int id) => api.put('/api/roster/student/$id/enable');
}

class RosterMockDataSource implements RosterDataSource {
  @override
  Future<List<String>> classes() async =>
      ((await MockLoader.loadMap('roster_classes.json'))['classes'] as List)
          .map((e) => e.toString())
          .toList();

  @override
  Future<List<String>> names(String className) async =>
      ((await MockLoader.loadMap('roster_names.json'))['names'] as List)
          .map((e) => e.toString())
          .toList();

  @override
  Future<RosterImportResult> import(String filePath, String fileName,
          {String mode = 'append', List<int>? bytes}) async =>
      RosterImportResult.fromJson(await MockLoader.loadMap('roster_import.json'));

  @override
  Future<PageData<RosterStudent>> list(
      {String? className,
      String? realName,
      int currentPage = 1,
      String? semester}) async {
    var students = (await MockLoader.loadList('roster_list.json'))
        .map((e) => RosterStudent.fromJson((e as Map).cast<String, dynamic>()))
        .toList();
    if (className != null && className.isNotEmpty) {
      students = students.where((s) => s.className == className).toList();
    }
    if (realName != null && realName.isNotEmpty) {
      students = students.where((s) => s.realName.contains(realName)).toList();
    }
    return PageData(
        records: students,
        total: students.length,
        size: students.length,
        current: 1,
        pages: 1);
  }

  @override
  Future<void> addStudent(String className, String realName, String idCard) async {}

  @override
  Future<void> disable(int id) async {}

  @override
  Future<void> enable(int id) async {}
}

/// 教师管理（§2.3）
abstract class TeacherDataSource {
  Future<void> create(String username, String password, String realName, String phone);
  Future<List<Teacher>> list();
  Future<void> bindTeam(int id, int teamId);
  Future<void> unbindTeam(int id, int teamId);
}

class TeacherApiDataSource extends ApiDataSource implements TeacherDataSource {
  TeacherApiDataSource(super.api);

  @override
  Future<void> create(String username, String password, String realName,
          String phone) =>
      api.post('/api/teacher',
          data: {'username': username, 'password': password, 'realName': realName, 'phone': phone});

  @override
  Future<List<Teacher>> list() async => (await api.get('/api/teacher/list') as List)
      .map((e) => Teacher.fromJson((e as Map).cast<String, dynamic>()))
      .toList();

  @override
  Future<void> bindTeam(int id, int teamId) =>
      api.put('/api/teacher/$id/bind-team', data: {'teamId': teamId});

  @override
  Future<void> unbindTeam(int id, int teamId) =>
      api.put('/api/teacher/$id/unbind-team', data: {'teamId': teamId});
}

class TeacherMockDataSource implements TeacherDataSource {
  @override
  Future<void> create(String username, String password, String realName,
          String phone) async {}

  @override
  Future<List<Teacher>> list() async =>
      (await MockLoader.loadList('teacher_list.json'))
          .map((e) => Teacher.fromJson((e as Map).cast<String, dynamic>()))
          .toList();

  @override
  Future<void> bindTeam(int id, int teamId) async {}

  @override
  Future<void> unbindTeam(int id, int teamId) async {}
}

/// 考勤（§2.4）
abstract class AttendanceDataSource {
  Future<AttendanceSession> createSession(
      int teamId, String title, int minutes, int? lateMinutes);
  Future<SessionDetail> sessionDetail(int id);
  Future<void> closeSession(int id);
  Future<CheckinResult> checkin({String? code, String? qrToken});
  Future<void> manualMark(int recordId, int status);
  Future<PageData<AttendanceRecord>> myRecords({int currentPage = 1});
  Future<List<AttendanceSession>> teamSessions(int teamId);
}

class AttendanceApiDataSource extends ApiDataSource implements AttendanceDataSource {
  AttendanceApiDataSource(super.api);

  @override
  Future<AttendanceSession> createSession(
          int teamId, String title, int minutes, int? lateMinutes) async =>
      AttendanceSession.fromJson((await api.post('/api/attendance/session', data: {
        'teamId': teamId,
        'title': title,
        'minutes': minutes,
        if (lateMinutes != null) 'lateMinutes': lateMinutes,
      }) as Map)
          .cast<String, dynamic>());

  @override
  Future<SessionDetail> sessionDetail(int id) async =>
      SessionDetail.fromJson(
          (await api.get('/api/attendance/session/$id') as Map)
              .cast<String, dynamic>());

  @override
  Future<void> closeSession(int id) => api.put('/api/attendance/session/$id/close');

  @override
  Future<CheckinResult> checkin({String? code, String? qrToken}) async =>
      CheckinResult.fromJson((await api.post('/api/attendance/checkin',
              data: {if (code != null) 'code': code, if (qrToken != null) 'qrToken': qrToken})
          as Map)
          .cast<String, dynamic>());

  @override
  Future<void> manualMark(int recordId, int status) =>
      api.put('/api/attendance/record/$recordId/manual', data: {'status': status});

  @override
  Future<PageData<AttendanceRecord>> myRecords({int currentPage = 1}) async =>
      PageData.fromJson(
        (await api.get('/api/attendance/my',
                query: {'currentPage': currentPage, 'pageSize': 20}) as Map)
            .cast<String, dynamic>(),
        AttendanceRecord.fromJson,
      );

  @override
  Future<List<AttendanceSession>> teamSessions(int teamId) async =>
      (await api.get('/api/attendance/team/$teamId/sessions') as List)
          .map((e) => AttendanceSession.fromJson((e as Map).cast<String, dynamic>()))
          .toList();
}

class AttendanceMockDataSource implements AttendanceDataSource {
  @override
  Future<AttendanceSession> createSession(
      int teamId, String title, int minutes, int? lateMinutes) async {
    final json = await MockLoader.loadMap('attendance_session_create.json');
    return AttendanceSession.fromJson({
      ...json,
      'teamId': teamId,
      'title': title,
      'lateMinutes': lateMinutes,
    });
  }

  @override
  Future<SessionDetail> sessionDetail(int id) async =>
      SessionDetail.fromJson(await MockLoader.loadMap('attendance_session_detail.json'));

  @override
  Future<void> closeSession(int id) async {}

  @override
  Future<CheckinResult> checkin({String? code, String? qrToken}) async {
    final value = (code ?? qrToken ?? '').replaceAll('attend://', '');
    if (value.length < 6) throw ApiException(400, '签到码无效');
    if (value == '000000') throw ApiException(410, '签到已过期');
    if (value == '999999') throw ApiException(400, '已签到');
    return CheckinResult.fromJson(await MockLoader.loadMap('attendance_checkin.json'));
  }

  @override
  Future<void> manualMark(int recordId, int status) async {}

  @override
  Future<PageData<AttendanceRecord>> myRecords({int currentPage = 1}) async {
    final list = (await MockLoader.loadList('attendance_my.json'))
        .map((e) => AttendanceRecord.fromJson((e as Map).cast<String, dynamic>()))
        .toList();
    return PageData(
        records: list, total: list.length, size: list.length, current: 1, pages: 1);
  }

  @override
  Future<List<AttendanceSession>> teamSessions(int teamId) async =>
      (await MockLoader.loadList('attendance_team_sessions.json'))
          .map((e) => AttendanceSession.fromJson((e as Map).cast<String, dynamic>()))
          .toList();
}

/// 请假（§2.5）
abstract class LeaveDataSource {
  Future<void> apply(int teamId, String startTime, String endTime, String reason);
  Future<List<LeaveRequest>> list({int? teamId, int? status});
  Future<void> approve(int id, {String? comment});
  Future<void> reject(int id, {String? comment});
  Future<List<LeaveRequest>> my();
}

class LeaveApiDataSource extends ApiDataSource implements LeaveDataSource {
  LeaveApiDataSource(super.api);

  @override
  Future<void> apply(int teamId, String startTime, String endTime, String reason) =>
      api.post('/api/leave/apply',
          data: {'teamId': teamId, 'startTime': startTime, 'endTime': endTime, 'reason': reason});

  @override
  Future<List<LeaveRequest>> list({int? teamId, int? status}) async =>
      (await api.get('/api/leave/list', query: {
        if (teamId != null) 'teamId': teamId,
        if (status != null) 'status': status,
      }) as List)
          .map((e) => LeaveRequest.fromJson((e as Map).cast<String, dynamic>()))
          .toList();

  @override
  Future<void> approve(int id, {String? comment}) =>
      api.put('/api/leave/$id/approve', data: {if (comment != null) 'comment': comment});

  @override
  Future<void> reject(int id, {String? comment}) =>
      api.put('/api/leave/$id/reject', data: {if (comment != null) 'comment': comment});

  @override
  Future<List<LeaveRequest>> my() async => (await api.get('/api/leave/my') as List)
      .map((e) => LeaveRequest.fromJson((e as Map).cast<String, dynamic>()))
      .toList();
}

class LeaveMockDataSource implements LeaveDataSource {
  final List<LeaveRequest> _mine = [];

  @override
  Future<void> apply(int teamId, String startTime, String endTime, String reason) async {
    _mine.add(LeaveRequest(
        id: DateTime.now().millisecondsSinceEpoch,
        teamId: teamId,
        userId: 0,
        nickName: '我',
        startTime: startTime,
        endTime: endTime,
        reason: reason));
  }

  @override
  Future<List<LeaveRequest>> list({int? teamId, int? status}) async =>
      (await MockLoader.loadList('leave_list.json'))
          .map((e) => LeaveRequest.fromJson((e as Map).cast<String, dynamic>()))
          .toList();

  @override
  Future<void> approve(int id, {String? comment}) async {}

  @override
  Future<void> reject(int id, {String? comment}) async {}

  @override
  Future<List<LeaveRequest>> my() async => List.of(_mine);
}

/// 考勤报表（§2.6）
abstract class ReportDataSource {
  Future<void> generate({String? from, String? to});
  Future<PageData<Report>> list(
      {int? teamId, String? periodType, String? from, String? to, int currentPage = 1});
  Future<ReportDetail> detail(int id);
}

class ReportApiDataSource extends ApiDataSource implements ReportDataSource {
  ReportApiDataSource(super.api);

  @override
  Future<void> generate({String? from, String? to}) => api.post('/api/report/generate',
      data: {if (from != null) 'from': from, if (to != null) 'to': to});

  @override
  Future<PageData<Report>> list(
          {int? teamId, String? periodType, String? from, String? to, int currentPage = 1}) async =>
      PageData.fromJson(
        (await api.get('/api/report/list', query: {
          'currentPage': currentPage,
          'pageSize': 20,
          if (teamId != null) 'teamId': teamId,
          if (periodType != null) 'periodType': periodType,
          if (from != null) 'from': from,
          if (to != null) 'to': to,
        }) as Map)
            .cast<String, dynamic>(),
        Report.fromJson,
      );

  @override
  Future<ReportDetail> detail(int id) async =>
      ReportDetail.fromJson((await api.get('/api/report/detail/$id') as Map)
          .cast<String, dynamic>());
}

class ReportMockDataSource implements ReportDataSource {
  @override
  Future<void> generate({String? from, String? to}) async {}

  @override
  Future<PageData<Report>> list(
      {int? teamId, String? periodType, String? from, String? to, int currentPage = 1}) async {
    var reports = (await MockLoader.loadList('report_list.json'))
        .map((e) => Report.fromJson((e as Map).cast<String, dynamic>()))
        .toList();
    if (teamId != null) reports = reports.where((r) => r.teamId == teamId).toList();
    if (periodType != null) {
      reports = reports.where((r) => r.periodType == periodType).toList();
    }
    return PageData(
        records: reports,
        total: reports.length,
        size: reports.length,
        current: 1,
        pages: 1);
  }

  @override
  Future<ReportDetail> detail(int id) async =>
      ReportDetail.fromJson(await MockLoader.loadMap('report_detail.json'));
}

/// 软件自定义与报表周期配置（§2.6、§2.7）
abstract class ConfigDataSource {
  Future<Map<String, dynamic>> getAll();
  Future<void> update(Map<String, dynamic> configs);
  Future<ReportSchedule> getSchedule();
  Future<void> saveSchedule(ReportSchedule schedule);
}

class ConfigApiDataSource extends ApiDataSource implements ConfigDataSource {
  ConfigApiDataSource(super.api);

  @override
  Future<Map<String, dynamic>> getAll() async =>
      (await api.get('/api/config') as Map).cast<String, dynamic>();

  @override
  Future<void> update(Map<String, dynamic> configs) =>
      api.put('/api/config', data: {'configs': configs});

  @override
  Future<ReportSchedule> getSchedule() async =>
      ReportSchedule.fromJson((await api.get('/api/config/report-schedule') as Map)
          .cast<String, dynamic>());

  @override
  Future<void> saveSchedule(ReportSchedule schedule) =>
      api.put('/api/config/report-schedule', data: schedule.toJson());
}

class ConfigMockDataSource implements ConfigDataSource {
  @override
  Future<Map<String, dynamic>> getAll() async =>
      (await MockLoader.loadMap('config.json')).cast<String, dynamic>();

  @override
  Future<void> update(Map<String, dynamic> configs) async {}

  @override
  Future<ReportSchedule> getSchedule() async =>
      ReportSchedule.fromJson(await MockLoader.loadMap('config_report_schedule.json'));

  @override
  Future<void> saveSchedule(ReportSchedule schedule) async {}
}
