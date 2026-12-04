// 管理类数据源：花名册 / 教师 / 考勤 / 请假 / 报表 / 配置（§2.2-§2.7）
import 'dart:convert';
import 'dart:math';

import '../../core/api_client.dart';
import '../../core/local_store.dart';
import '../../core/session.dart';
import '../models/models.dart';
import 'base.dart';

/// 当前登录用户 id（Session.userId getter 由双模式改造提供，这里做兼容读取）
int _currentUserId() {
  final v = Session.profile['userId'];
  return v is int ? v : 0;
}

String _nowText() => DateTime.now().toLocal().toString().substring(0, 19);
String _timeText(DateTime d) =>
    '${_dateText(d)} ${d.hour.toString().padLeft(2, '0')}:${d.minute.toString().padLeft(2, '0')}:${d.second.toString().padLeft(2, '0')}';
String _dateText(DateTime d) =>
    '${d.year.toString().padLeft(4, '0')}-${d.month.toString().padLeft(2, '0')}-${d.day.toString().padLeft(2, '0')}';

/// 解析 `yyyy-MM-dd HH:mm:ss`（兼容 ISO 字符串），失败返回 null
DateTime? _parseTime(dynamic value) {
  if (value == null) return null;
  final s = value.toString().trim();
  if (s.isEmpty) return null;
  try {
    return DateTime.parse(s.replaceFirst(' ', 'T'));
  } catch (_) {
    return null;
  }
}

/// 花名册（§2.2）
abstract class RosterDataSource {
  Future<List<String>> classes();

  /// v1.7 学期列表（服务端返回，首个为当前学期）
  Future<List<String>> semesters();
  Future<List<String>> names(String className);
  Future<RosterImportResult> import(String filePath, String fileName,
      {String mode = 'append', List<int>? bytes});
  /// v1.8：keyword 为统一模糊搜索（姓名 / 班级 / 手机号任一命中）
  Future<PageData<RosterStudent>> list(
      {String? className,
      String? realName,
      String? keyword,
      int currentPage = 1,
      String? semester,
      int? teamId});
  Future<void> addStudent(String className, String realName, String idCard);

  /// v1.7 编辑学生（留空/为 null 的字段不修改）
  Future<void> updateStudent(int id,
      {String? semester,
      String? className,
      String? realName,
      String? gender,
      String? phone,
      String? idCard,
      int? status});

  /// v1.7 删除学生
  Future<void> deleteStudent(int id);

  /// v1.7 批量删除学生
  Future<void> batchDeleteStudents(List<int> ids);

  /// v1.7 导出 CSV（返回文件字节）
  Future<List<int>> exportCsv(
      {String? semester, String? className, String? realName, int? status, int? teamId});

  /// v1.7 学生所属社团
  Future<List<RosterTeamLink>> teams(int rosterId);
  Future<void> addTeam(int rosterId, int teamId, {int role = 0});
  Future<void> removeTeam(int rosterId, int memberId);
  Future<void> setTeamRole(int rosterId, int memberId, int role);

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
  Future<List<String>> semesters() async {
    final data = await api.get('/api/roster/semesters') as Map;
    final list = (data['semesters'] as List? ?? []).map((e) => e.toString()).toList();
    final current = data['current']?.toString();
    if (current != null && current.isNotEmpty && !list.contains(current)) {
      list.insert(0, current);
    }
    return list;
  }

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
          String? keyword,
          int currentPage = 1,
          String? semester,
          int? teamId}) async =>
      PageData.fromJson(
        (await api.get('/api/roster/list', query: {
          'currentPage': currentPage,
          'pageSize': 20,
          if (className != null && className.isNotEmpty) 'className': className,
          if (realName != null && realName.isNotEmpty) 'realName': realName,
          if (keyword != null && keyword.isNotEmpty) 'keyword': keyword,
          if (semester != null && semester.isNotEmpty) 'semester': semester,
          if (teamId != null && teamId > 0) 'teamId': teamId,
        }) as Map)
            .cast<String, dynamic>(),
        RosterStudent.fromJson,
      );

  @override
  Future<void> addStudent(String className, String realName, String idCard) =>
      api.post('/api/roster/student',
          data: {'className': className, 'realName': realName, 'idCard': idCard});

  @override
  Future<void> updateStudent(int id,
          {String? semester,
          String? className,
          String? realName,
          String? gender,
          String? phone,
          String? idCard,
          int? status}) =>
      api.put('/api/roster/student/$id', data: {
        if (semester != null) 'semester': semester,
        if (className != null) 'className': className,
        if (realName != null) 'realName': realName,
        if (gender != null) 'gender': gender,
        if (phone != null) 'phone': phone,
        if (idCard != null && idCard.isNotEmpty) 'idCard': idCard,
        if (status != null) 'status': '$status',
      });

  @override
  Future<void> deleteStudent(int id) => api.delete('/api/roster/student/$id');

  @override
  Future<void> batchDeleteStudents(List<int> ids) =>
      api.post('/api/roster/batch-delete', data: {'ids': ids});

  @override
  Future<List<int>> exportCsv(
          {String? semester,
          String? className,
          String? realName,
          int? status,
          int? teamId}) =>
      api.download('/api/roster/export', query: {
        if (semester != null && semester.isNotEmpty) 'semester': semester,
        if (className != null && className.isNotEmpty) 'className': className,
        if (realName != null && realName.isNotEmpty) 'realName': realName,
        if (status != null) 'status': status,
        if (teamId != null && teamId > 0) 'teamId': teamId,
      });

  @override
  Future<List<RosterTeamLink>> teams(int rosterId) async {
    final data = await api.get('/api/roster/$rosterId/teams');
    final list = data is List ? data : <dynamic>[];
    return list
        .map((e) => RosterTeamLink.fromJson((e as Map).cast<String, dynamic>()))
        .toList();
  }

  @override
  Future<void> addTeam(int rosterId, int teamId, {int role = 0}) =>
      api.post('/api/roster/$rosterId/teams', data: {'teamId': teamId, 'role': '$role'});

  @override
  Future<void> removeTeam(int rosterId, int memberId) =>
      api.delete('/api/roster/$rosterId/teams/$memberId');

  @override
  Future<void> setTeamRole(int rosterId, int memberId, int role) =>
      api.put('/api/roster/$rosterId/teams/$memberId', data: {'role': '$role'});

  @override
  Future<void> disable(int id) => api.put('/api/roster/student/$id/disable');

  @override
  Future<void> enable(int id) => api.put('/api/roster/student/$id/enable');
}

class RosterMockDataSource implements RosterDataSource {
  final LocalStore _store = LocalStore.instance;

  @override
  Future<List<String>> classes() async {
    final set = <String>{..._store.classes};
    for (final s in _store.roster) {
      final c = s['className']?.toString();
      if (c != null && c.isNotEmpty) set.add(c);
    }
    return set.toList();
  }

  @override
  Future<List<String>> semesters() async => const ['2025-2026-1'];

  @override
  Future<List<String>> names(String className) async => _store.roster
      .where((s) => s['className'] == className && s['status'] == 1)
      .map((s) => s['realName'].toString())
      .toList();

  @override
  Future<RosterImportResult> import(String filePath, String fileName,
      {String mode = 'append', List<int>? bytes}) async {
    var total = 0;
    final errors = <({int row, String msg})>[];
    if (bytes != null) {
      final lines = const Utf8Decoder().convert(bytes).split(RegExp(r'\r?\n'));
      if (mode == 'replace') _store.roster.clear();
      for (var i = 0; i < lines.length; i++) {
        final parts = lines[i].split(',').map((e) => e.trim()).toList();
        if (parts.length < 3 || parts[0].isEmpty || parts[1].isEmpty || parts[2].isEmpty) {
          if (parts.every((p) => p.isEmpty)) continue;
          total++;
          errors.add((row: i + 1, msg: '字段不足，需要 班级,姓名,身份证号'));
          continue;
        }
        total++;
        final id = _store.nextId('roster');
        _store.roster.add({
          'id': id,
          'className': parts[0],
          'realName': parts[1],
          'idCard': parts[2],
          'userId': 1000 + id,
          'status': 1,
          'createTime': _nowText(),
        });
        if (!_store.classes.contains(parts[0])) _store.classes.add(parts[0]);
      }
      await _store.persist();
    }
    return RosterImportResult(
      total: total,
      success: total - errors.length,
      failed: errors.length,
      errors: errors,
    );
  }

  @override
  Future<PageData<RosterStudent>> list(
      {String? className,
      String? realName,
      String? keyword,
      int currentPage = 1,
      String? semester,
      int? teamId}) async {
    var rows = _store.roster;
    if (className != null && className.isNotEmpty) {
      rows = rows.where((s) => s['className'] == className).toList();
    }
    if (realName != null && realName.isNotEmpty) {
      rows = rows.where((s) => (s['realName'] ?? '').toString().contains(realName)).toList();
    }
    // v1.8：统一关键字模糊搜索（姓名 / 班级 / 手机号任一命中）
    if (keyword != null && keyword.isNotEmpty) {
      final kw = keyword.trim();
      rows = rows
          .where((s) =>
              (s['realName'] ?? '').toString().contains(kw) ||
              (s['className'] ?? '').toString().contains(kw) ||
              (s['phone'] ?? '').toString().contains(kw))
          .toList();
    }
    if (teamId != null && teamId > 0) {
      final userIds = _store.members
          .where((m) => m['teamId'] == teamId && m['status'] == 1)
          .map((m) => m['userId'])
          .toSet();
      rows = rows.where((s) => userIds.contains(s['userId'])).toList();
    }
    final students = rows.map((e) => RosterStudent.fromJson(e)).toList();
    return PageData(
        records: students,
        total: students.length,
        size: students.length,
        current: currentPage,
        pages: 1);
  }

  @override
  Future<void> addStudent(String className, String realName, String idCard) async {
    final id = _store.nextId('roster');
    _store.roster.add({
      'id': id,
      'className': className.trim(),
      'realName': realName.trim(),
      'idCard': idCard.trim(),
      'userId': 1000 + id,
      'status': 1,
      'createTime': _nowText(),
    });
    if (!_store.classes.contains(className.trim())) _store.classes.add(className.trim());
    await _store.persist();
  }

  @override
  Future<void> updateStudent(int id,
      {String? semester,
      String? className,
      String? realName,
      String? gender,
      String? phone,
      String? idCard,
      int? status}) async {
    final row = _store.roster.firstWhere((x) => x['id'] == id,
        orElse: () => <String, dynamic>{});
    if (row.isEmpty) throw ApiException(404, '学生不存在');
    if (className != null) row['className'] = className;
    if (realName != null) row['realName'] = realName;
    if (gender != null) row['gender'] = gender;
    if (phone != null) row['phone'] = phone;
    if (idCard != null && idCard.isNotEmpty) row['idCard'] = idCard;
    if (status != null) row['status'] = status;
    if (semester != null) row['semester'] = semester;
    await _store.persist();
  }

  @override
  Future<void> deleteStudent(int id) async {
    _store.roster.removeWhere((x) => x['id'] == id);
    await _store.persist();
  }

  @override
  Future<void> batchDeleteStudents(List<int> ids) async {
    _store.roster.removeWhere((x) => ids.contains(x['id']));
    await _store.persist();
  }

  @override
  Future<List<int>> exportCsv(
      {String? semester,
      String? className,
      String? realName,
      int? status,
      int? teamId}) async {
    var rows = _store.roster;
    if (className != null && className.isNotEmpty) {
      rows = rows.where((s) => s['className'] == className).toList();
    }
    if (realName != null && realName.isNotEmpty) {
      rows = rows.where((s) => (s['realName'] ?? '').toString().contains(realName)).toList();
    }
    if (status != null) {
      rows = rows.where((s) => s['status'] == status).toList();
    }
    final buffer = StringBuffer('\uFEFF班级,姓名,性别,手机号,身份证,状态\r\n');
    for (final row in rows) {
      buffer.write([
        row['className'],
        row['realName'],
        row['gender'] ?? '',
        row['phone'] ?? '',
        (row['idCard'] ?? '').toString().isEmpty ? '未录入' : '已录入',
        row['status'] == 1 ? '启用' : '停用',
      ].join(','));
      buffer.write('\r\n');
    }
    // 必须用 UTF-8 字节，直接取 codeUnits 会在写文件时把中文写成 UTF-16
    return utf8.encode(buffer.toString());
  }

  @override
  Future<List<RosterTeamLink>> teams(int rosterId) async {
    final userId = 1000 + rosterId;
    final rows = _store.members
        .where((m) => m['userId'] == userId)
        .map((m) {
      final teamId = m['teamId'];
      final team = _store.teams.firstWhere((t) => t['id'] == teamId,
          orElse: () => <String, dynamic>{});
      return RosterTeamLink(
        memberId: (m['id'] as num?)?.toInt() ?? 0,
        teamId: (teamId as num?)?.toInt() ?? 0,
        teamName: (team['name'] ?? '已删除社团').toString(),
        role: (m['role'] as num?)?.toInt() ?? 0,
        status: (m['status'] as num?)?.toInt() ?? 1,
      );
    }).toList();
    return rows;
  }

  @override
  Future<void> addTeam(int rosterId, int teamId, {int role = 0}) async {
    final userId = 1000 + rosterId;
    final exists = _store.members
        .any((m) => m['userId'] == userId && m['teamId'] == teamId && m['status'] == 1);
    if (exists) throw ApiException(400, '该学生已在此社团中');
    _store.members.add({
      'id': _store.nextId('members'),
      'teamId': teamId,
      'userId': userId,
      'role': role,
      'status': 1,
      'joinTime': _nowText(),
    });
    await _store.persist();
  }

  @override
  Future<void> removeTeam(int rosterId, int memberId) async {
    final row = _store.members.firstWhere((m) => m['id'] == memberId,
        orElse: () => <String, dynamic>{});
    if (row.isEmpty) throw ApiException(404, '成员记录不存在');
    row['status'] = 0;
    await _store.persist();
  }

  @override
  Future<void> setTeamRole(int rosterId, int memberId, int role) async {
    final row = _store.members.firstWhere((m) => m['id'] == memberId,
        orElse: () => <String, dynamic>{});
    if (row.isEmpty) throw ApiException(404, '成员记录不存在');
    row['role'] = role;
    await _store.persist();
  }

  @override
  Future<void> disable(int id) async => _setStatus(id, 0);

  @override
  Future<void> enable(int id) async => _setStatus(id, 1);

  Future<void> _setStatus(int id, int status) async {
    final s = _store.roster.firstWhere((x) => x['id'] == id,
        orElse: () => <String, dynamic>{});
    if (s.isNotEmpty) {
      s['status'] = status;
      await _store.persist();
    }
  }
}

/// 教师管理（§2.3）
abstract class TeacherDataSource {
  Future<void> create(String username, String password, String realName, String phone);
  Future<List<Teacher>> list();
  Future<void> bindTeam(int id, int teamId);
  Future<void> unbindTeam(int id, int teamId);
  /// v1.4 编辑教师信息（姓名/手机号/可选密码）
  Future<void> update(int id, {String? realName, String? phone, String? password});
  /// v1.4 删除教师（逻辑删除）
  Future<void> delete(int id);
  /// v1.4 批量删除教师
  Future<void> batchDelete(List<int> ids);
}

class TeacherApiDataSource extends ApiDataSource implements TeacherDataSource {
  TeacherApiDataSource(super.api);

  @override
  Future<void> create(String username, String password, String realName,
          String phone) =>
      api.post('/api/teacher',
          data: {'username': username, 'password': password, 'realName': realName, 'phone': phone});

  @override
  Future<List<Teacher>> list() async {
    final data = await api.get('/api/teacher/list');
    final list = data is Map ? (data['records'] as List? ?? []) : (data as List);
    return list
        .map((e) => Teacher.fromJson((e as Map).cast<String, dynamic>()))
        .toList();
  }

  @override
  Future<void> bindTeam(int id, int teamId) =>
      api.put('/api/teacher/$id/bind-team', data: {'teamId': teamId});

  @override
  Future<void> unbindTeam(int id, int teamId) =>
      api.put('/api/teacher/$id/unbind-team', data: {'teamId': teamId});

  @override
  Future<void> update(int id, {String? realName, String? phone, String? password}) =>
      api.put('/api/teacher/$id', data: {
        if (realName != null) 'realName': realName,
        if (phone != null) 'phone': phone,
        if (password != null) 'password': password,
      });

  @override
  Future<void> delete(int id) => api.delete('/api/teacher/$id');

  @override
  Future<void> batchDelete(List<int> ids) =>
      api.post('/api/teacher/batch-delete', data: {'ids': ids});
}

class TeacherMockDataSource implements TeacherDataSource {
  final LocalStore _store = LocalStore.instance;

  @override
  Future<void> create(String username, String password, String realName,
      String phone) async {
    final id = _store.nextId('teachers');
    _store.teachers.add({
      'id': id,
      'username': username.trim(),
      'password': password,
      'realName': realName.trim(),
      'phone': phone,
      'createTime': _nowText(),
    });
    if (!_store.accounts.any((a) => a['username'] == username.trim())) {
      _store.accounts.add({
        'id': _store.nextId('accounts'),
        'username': username.trim(),
        'password': password,
        'userId': 2000 + id,
        'nickname': realName.trim(),
        'userKind': 1,
      });
    }
    await _store.persist();
  }

  @override
  Future<List<Teacher>> list() async => _store.teachers
      .where((e) => (e['deleted'] ?? 0) != 1)
      .map((e) => Teacher.fromJson(e))
      .toList();

  @override
  Future<void> bindTeam(int id, int teamId) async => _setTeam(id, teamId);

  @override
  Future<void> unbindTeam(int id, int teamId) async => _setTeam(id, null);

  @override
  Future<void> update(int id, {String? realName, String? phone, String? password}) async {
    final t = _store.teachers.firstWhere((x) => x['id'] == id,
        orElse: () => <String, dynamic>{});
    if (t.isEmpty) return;
    if (realName != null && realName.trim().isNotEmpty) t['realName'] = realName.trim();
    if (phone != null) t['phone'] = phone.trim();
    if (password != null && password.isNotEmpty) t['password'] = password;
    // 同步登录账号：教师改名/改密后仍可用新凭据登录
    final acc = _store.accounts.firstWhere(
        (a) => a['username'] == t['username'],
        orElse: () => <String, dynamic>{});
    if (acc.isNotEmpty) {
      acc['password'] = t['password'];
      acc['nickname'] = t['realName'];
    }
    await _store.persist();
  }

  @override
  Future<void> delete(int id) async => _markDeleted(id);

  @override
  Future<void> batchDelete(List<int> ids) async {
    for (final id in ids) {
      await _markDeleted(id, persist: false);
    }
    await _store.persist();
  }

  Future<void> _markDeleted(int id, {bool persist = true}) async {
    final t = _store.teachers.firstWhere((x) => x['id'] == id,
        orElse: () => <String, dynamic>{});
    if (t.isNotEmpty) {
      t['deleted'] = 1;
      // 同步禁用登录账号
      final acc = _store.accounts.firstWhere(
          (a) => a['username'] == t['username'],
          orElse: () => <String, dynamic>{});
      if (acc.isNotEmpty) acc['disabled'] = 1;
    }
    if (persist) await _store.persist();
  }

  Future<void> _setTeam(int id, int? teamId) async {
    final t = _store.teachers.firstWhere((x) => x['id'] == id,
        orElse: () => <String, dynamic>{});
    if (t.isNotEmpty) {
      t['teamId'] = teamId;
      await _store.persist();
    }
  }
}

/// 考勤（§2.4）
abstract class AttendanceDataSource {
  Future<AttendanceSession> createSession(
      int teamId, String title, int minutes, int? lateMinutes);
  Future<SessionDetail> sessionDetail(int id);
  Future<void> closeSession(int id);
  Future<CheckinResult> checkin({String? code, String? qrToken});
  /// v1.8：场次级手动点名（可为未签到的成员新建记录）
  /// [sessionId] 场次ID，[userId] 社团成员的用户ID，[status] 1出勤 2迟到 3请假
  Future<void> manualMark(int sessionId, int userId, int status);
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
  Future<void> manualMark(int sessionId, int userId, int status) =>
      api.post('/api/attendance/session/$sessionId/manual',
          data: {'userId': userId, 'status': status});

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
  final LocalStore _store = LocalStore.instance;

  String _teamName(int teamId) {
    final t = _store.teams.firstWhere((x) => x['id'] == teamId,
        orElse: () => <String, dynamic>{'teamName': ''});
    return (t['teamName'] ?? '').toString();
  }

  /// 6 位签到码：避开 000000 / 999999 并与进行中场次去重
  String _genCode() {
    final random = Random();
    late String code;
    do {
      code = random.nextInt(1000000).toString().padLeft(6, '0');
    } while (code == '000000' ||
        code == '999999' ||
        _store.sessions.any((s) => s['status'] == 1 && s['code'] == code));
    return code;
  }

  @override
  Future<AttendanceSession> createSession(
      int teamId, String title, int minutes, int? lateMinutes) async {
    final id = _store.nextId('sessions');
    final now = DateTime.now().toLocal();
    final expire = now.add(Duration(minutes: minutes > 0 ? minutes : 15));
    final startText = _timeText(now);
    final session = <String, dynamic>{
      'id': id,
      'teamId': teamId,
      'teamName': _teamName(teamId),
      'title': title,
      'code': _genCode(),
      'qrToken': 'offline-$id-${expire.toIso8601String()}',
      'serverTime': startText,
      'startTime': startText,
      'expireTime': _timeText(expire),
      'lateMinutes': lateMinutes ?? 5,
      'status': 1,
    };
    _store.sessions.add(session);
    // 应到成员先落一条 status=0 的记录，报表据此统计缺勤
    for (final m in _store.members
        .where((m) => m['teamId'] == teamId && m['status'] == 1)) {
      final uid = m['userId'] as int? ?? 0;
      if (_store.records.any((r) => r['sessionId'] == id && r['userId'] == uid)) continue;
      _store.records.add({
        'id': _store.nextId('records'),
        'sessionId': id,
        'userId': uid,
        'teamName': session['teamName'],
        'title': title,
        'status': 0,
        'method': null,
        'checkinTime': null,
      });
    }
    await _store.persist();
    return AttendanceSession.fromJson(session);
  }

  @override
  Future<SessionDetail> sessionDetail(int id) async {
    final s = _store.sessions.firstWhere((x) => x['id'] == id,
        orElse: () => <String, dynamic>{});
    if (s.isEmpty) throw ApiException(404, '场次不存在');
    final members = _store.members
        .where((m) => m['teamId'] == s['teamId'] && m['status'] == 1)
        .map((m) {
      final uid = m['userId'] as int? ?? 0;
      final rec = _store.records.cast<Map<String, dynamic>?>().firstWhere(
            (r) => r != null && r['sessionId'] == id && r['userId'] == uid,
            orElse: () => null,
          );
      return <String, dynamic>{
        'userId': uid,
        'nickName': m['nickName'] ?? '用户$uid',
        'status': rec?['status'] ?? 0,
        'method': rec?['method'],
        'checkinTime': rec?['checkinTime'],
      };
    }).toList();
    return SessionDetail.fromJson({
      ...s,
      'members': members,
      'serverTime': s['serverTime'] ?? _nowText(),
    });
  }

  @override
  Future<void> closeSession(int id) async {
    final s = _store.sessions.firstWhere((x) => x['id'] == id,
        orElse: () => <String, dynamic>{});
    if (s.isNotEmpty) {
      s['status'] = 0;
      await _store.persist();
    }
  }

  @override
  Future<CheckinResult> checkin({String? code, String? qrToken}) async {
    var token = qrToken?.trim();
    if (token != null && token.startsWith('attend://')) {
      token = token.substring('attend://'.length);
    }
    final Map<String, dynamic>? found = _store.sessions.cast<Map<String, dynamic>?>().firstWhere(
      (s) {
        if (s == null) return false;
        if (token != null && token.isNotEmpty) {
          final m = RegExp(r'^offline-(\d+)-').firstMatch(token);
          if (m != null) return s['id'] == int.tryParse(m.group(1)!);
          return s['code'] == token;
        }
        final c = code?.trim();
        return c != null && c.isNotEmpty && s['code'] == c;
      },
      orElse: () => null,
    );
    if (found == null) throw ApiException(400, '签到码无效');
    final s = found;
    if (s['status'] != 1) throw ApiException(410, '签到已过期');

    final now = DateTime.now().toLocal();
    final start = _parseTime(s['startTime']);
    final expire = _parseTime(s['expireTime']);
    if (expire != null && now.isAfter(expire)) throw ApiException(410, '签到已过期');
    if (start != null && now.isBefore(start)) throw ApiException(400, '签到尚未开始');

    final uid = _currentUserId();
    if (uid == 0) throw ApiException(401, '请先登录');
    final isMember = _store.members.any((m) =>
        m['teamId'] == s['teamId'] && m['userId'] == uid && m['status'] == 1);
    if (!isMember) throw ApiException(400, '你不属于该社团，无法签到');
    final duplicated = _store.records.any((r) =>
        r['sessionId'] == s['id'] &&
        r['userId'] == uid &&
        [1, 2, 3].contains(r['status']));
    if (duplicated) throw ApiException(400, '已签到');

    final lateMinutes = s['lateMinutes'] as int? ?? 5;
    final status = (start != null && now.difference(start).inMinutes > lateMinutes) ? 2 : 1;
    final method = (code != null && code.trim().isNotEmpty) ? 'code' : 'qr';
    final checkTime = _nowText();
    var record = _store.records.cast<Map<String, dynamic>?>().firstWhere(
          (r) => r != null && r['sessionId'] == s['id'] && r['userId'] == uid,
          orElse: () => null,
        );
    record ??= <String, dynamic>{
      'id': _store.nextId('records'),
      'sessionId': s['id'],
      'userId': uid,
      'teamName': s['teamName'],
      'title': s['title'],
      'status': 0,
      'method': null,
      'checkinTime': null,
    };
    if (_store.records.every((r) => r['id'] != record!['id'])) _store.records.add(record);
    record['status'] = status;
    record['method'] = method;
    record['checkinTime'] = checkTime;
    record['teamName'] = s['teamName'];
    record['title'] = s['title'];
    await _store.persist();
    return CheckinResult(status: status, checkinTime: checkTime, serverTime: checkTime);
  }

  @override
  Future<void> manualMark(int sessionId, int userId, int status) async {
    // 与服务端场次级手动点名同语义：已有记录就改状态，没有就新建一条
    final rows = _store.records
        .where((x) => x['sessionId'] == sessionId && x['userId'] == userId)
        .toList();
    if (rows.isNotEmpty) {
      rows.first['status'] = status;
      rows.first['method'] = 'manual';
    } else {
      _store.records.add({
        'id': _store.nextId('records'),
        'sessionId': sessionId,
        'userId': userId,
        'status': status,
        'method': 'manual',
        'checkinTime': _nowText(),
        'createTime': _nowText(),
      });
    }
    await _store.persist();
  }

  @override
  Future<PageData<AttendanceRecord>> myRecords({int currentPage = 1}) async {
    final uid = _currentUserId();
    final rows = _store.records
        .where((r) => r['userId'] == uid)
        .map((e) => AttendanceRecord.fromJson(e))
        .toList();
    const pageSize = 20;
    final from = (currentPage - 1) * pageSize;
    return PageData(
      records: rows.skip(from).take(pageSize).toList(),
      total: rows.length,
      size: pageSize,
      current: currentPage,
      pages: (rows.length / pageSize).ceil(),
    );
  }

  @override
  Future<List<AttendanceSession>> teamSessions(int teamId) async => _store.sessions
      .where((s) => s['teamId'] == teamId)
      .map((e) => AttendanceSession.fromJson(e))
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
  final LocalStore _store = LocalStore.instance;

  @override
  Future<void> apply(int teamId, String startTime, String endTime, String reason) async {
    final uid = _currentUserId();
    if (uid == 0) throw ApiException(401, '请先登录');
    final team = _store.teams.firstWhere((t) => t['id'] == teamId,
        orElse: () => <String, dynamic>{'teamName': ''});
    _store.leaves.add({
      'id': _store.nextId('leaves'),
      'teamId': teamId,
      'teamName': team['teamName'],
      'userId': uid,
      'nickName': Session.nickname.isEmpty ? '我' : Session.nickname,
      'startTime': startTime,
      'endTime': endTime,
      'reason': reason,
      'status': 0,
      'comment': null,
      'createTime': _nowText(),
    });
    await _store.persist();
  }

  @override
  Future<List<LeaveRequest>> list({int? teamId, int? status}) async {
    var rows = _store.leaves;
    if (teamId != null) rows = rows.where((l) => l['teamId'] == teamId).toList();
    if (status != null) rows = rows.where((l) => l['status'] == status).toList();
    return rows.map((e) => LeaveRequest.fromJson(e)).toList();
  }

  @override
  Future<void> approve(int id, {String? comment}) async => _setStatus(id, 1, comment);

  @override
  Future<void> reject(int id, {String? comment}) async => _setStatus(id, 2, comment);

  @override
  Future<List<LeaveRequest>> my() async => _store.leaves
      .where((l) => l['userId'] == _currentUserId())
      .map((e) => LeaveRequest.fromJson(e))
      .toList();

  Future<void> _setStatus(int id, int status, String? comment) async {
    final l = _store.leaves.firstWhere((x) => x['id'] == id,
        orElse: () => <String, dynamic>{});
    if (l.isNotEmpty) {
      l['status'] = status;
      if (comment != null) l['comment'] = comment;
      await _store.persist();
    }
  }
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
  final LocalStore _store = LocalStore.instance;

  /// 请假时间段是否与场次时间段重叠
  bool _overlap(dynamic startValue, dynamic endValue, DateTime sStart, DateTime sEnd) {
    final start = _parseTime(startValue);
    final end = _parseTime(endValue);
    if (start == null || end == null) return false;
    return start.isBefore(sEnd) && end.isAfter(sStart);
  }

  @override
  Future<void> generate({String? from, String? to}) async {
    final cfg = _store.configs;
    final periodType =
        (cfg['report.periodType'] ?? cfg['periodType'] ?? 'daily').toString();
    final now = DateTime.now().toLocal();
    final periodStart = switch (periodType) {
      'weekly' => _dateText(now.subtract(const Duration(days: 6))),
      'monthly' => _dateText(DateTime(now.year, now.month, 1)),
      _ => _dateText(now),
    };
    final fromDay = from?.trim().isNotEmpty == true ? from!.trim().substring(0, 10) : '';
    final toDay = to?.trim().isNotEmpty == true ? to!.trim().substring(0, 10) : '';

    bool inRange(dynamic value) {
      final d = _parseTime(value);
      if (d == null) return true;
      final day = _dateText(d);
      if (fromDay.isNotEmpty && day.compareTo(fromDay) < 0) return false;
      if (toDay.isNotEmpty && day.compareTo(toDay) > 0) return false;
      return true;
    }

    for (final team in _store.teams) {
      final sessions = _store.sessions
          .where((s) => s['teamId'] == team['id'] && inRange(s['startTime']))
          .toList();
      final items = <Map<String, dynamic>>[];
      for (final m in _store.members
          .where((m) => m['teamId'] == team['id'] && m['status'] == 1)) {
        final uid = m['userId'] as int? ?? 0;
        var attended = 0;
        var late = 0;
        var absent = 0;
        var leave = 0;
        for (final s in sessions) {
          final status = _store.records.cast<Map<String, dynamic>?>().firstWhere(
                (r) => r != null && r['sessionId'] == s['id'] && r['userId'] == uid,
                orElse: () => null,
              )?['status'] ?? 0;
          final sStart = _parseTime(s['startTime']) ?? DateTime(2000);
          final sEnd = _parseTime(s['expireTime']) ??
              sStart.add(const Duration(minutes: 15));
          final hasLeave = _store.leaves.any((l) =>
              l['userId'] == uid &&
              l['status'] == 1 &&
              _overlap(l['startTime'], l['endTime'], sStart, sEnd));
          if (status == 1) {
            attended++;
          } else if (status == 2) {
            late++;
          } else if (hasLeave) {
            leave++;
          } else {
            absent++;
          }
        }
        final should = sessions.length;
        items.add({
          'userId': uid,
          'nickName': m['nickName'] ?? '用户$uid',
          'shouldAttend': should,
          'attended': attended,
          'absent': absent,
          'late': late,
          'leave': leave,
          'rate': should == 0 ? 0.0 : attended * 100.0 / should,
        });
      }
      _store.reports.add({
        'id': _store.nextId('reports'),
        'teamId': team['id'],
        'teamName': team['teamName'],
        'periodStart': fromDay.isNotEmpty ? fromDay : periodStart,
        'periodEnd': toDay.isNotEmpty ? toDay : _dateText(now),
        'periodType': periodType,
        'createTime': _nowText(),
        'items': items,
      });
    }
    await _store.persist();
  }

  @override
  Future<PageData<Report>> list(
      {int? teamId, String? periodType, String? from, String? to, int currentPage = 1}) async {
    var rows = _store.reports;
    if (teamId != null) rows = rows.where((r) => r['teamId'] == teamId).toList();
    if (periodType != null) {
      rows = rows.where((r) => r['periodType'] == periodType).toList();
    }
    final reports = rows.map((e) => Report.fromJson(e)).toList();
    return PageData(
      records: reports,
      total: reports.length,
      size: reports.length,
      current: currentPage,
      pages: 1,
    );
  }

  @override
  Future<ReportDetail> detail(int id) async {
    final r = _store.reports.firstWhere((x) => x['id'] == id,
        orElse: () => <String, dynamic>{});
    if (r.isEmpty) throw ApiException(404, '报表不存在');
    return ReportDetail.fromJson(r);
  }
}

/// 软件自定义与报表周期配置（§2.6、§2.7）
abstract class ConfigDataSource {
  Future<Map<String, dynamic>> getAll();
  Future<void> update(Map<String, dynamic> configs);
  Future<ReportSchedule> getSchedule();
  Future<void> saveSchedule(ReportSchedule schedule);
  /// v1.4：管理员联系方式（学生"联系管理员成立社团"用）
  Future<({String name, String phone})> adminContact();
}

class ConfigApiDataSource extends ApiDataSource implements ConfigDataSource {
  ConfigApiDataSource(super.api);

  @override
  Future<({String name, String phone})> adminContact() async {
    final data = (await api.get('/api/config/admin-contact') as Map)
        .cast<String, dynamic>();
    return (
      name: (data['name'] ?? '社团管理员').toString(),
      phone: (data['phone'] ?? '').toString(),
    );
  }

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
  final LocalStore _store = LocalStore.instance;

  @override
  Future<({String name, String phone})> adminContact() async {
    final cfg = _store.configs;
    final phone = (cfg['admin.contact'] ?? '').toString();
    final name = (cfg['admin.contactName'] ?? '社团管理员').toString();
    if (phone.isNotEmpty) {
      return (name: name, phone: phone);
    }
    // 回落：取第一个管理员账号的手机号
    final admins = _store.admins;
    if (admins.isNotEmpty) {
      final a = admins.first;
      return (
        name: (a['realName'] ?? name).toString(),
        phone: (a['phone'] ?? '').toString(),
      );
    }
    return (name: name, phone: '');
  }

  @override
  Future<Map<String, dynamic>> getAll() async => Map.of(_store.configs);

  @override
  Future<void> update(Map<String, dynamic> configs) async {
    _store.configs.addAll(configs);
    await _store.persist();
  }

  @override
  Future<ReportSchedule> getSchedule() async {
    final cfg = _store.configs;
    return ReportSchedule.fromJson({
      'cron': cfg['cron'] ?? cfg['report.cron'] ?? '0 0 2 * * *',
      'periodType': cfg['periodType'] ?? cfg['report.periodType'] ?? 'daily',
      'enabled': cfg['enabled'] ?? cfg['report.enabled'] ?? true,
    });
  }

  @override
  Future<void> saveSchedule(ReportSchedule schedule) async {
    final json = schedule.toJson();
    _store.configs.addAll({
      ...json,
      'report.cron': json['cron']!,
      'report.periodType': json['periodType']!,
      'report.enabled': json['enabled']!,
    });
    await _store.persist();
  }
}
