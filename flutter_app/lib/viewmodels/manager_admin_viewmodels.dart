// 教师&社长域、管理员域视图模型
import 'package:flutter/foundation.dart' hide Category;

import '../core/api_client.dart';
import '../core/session.dart';
import '../data/models/models.dart';
import '../data/repositories/repositories.dart';

/// 管理端：当前选中社团 + 成员 + 活动管理 + 报名名单
class ManagerViewModel extends ChangeNotifier {
  List<Team> myTeams = [];
  Team? currentTeam;
  List<Member> members = [];
  bool loading = false;
  String? error;

  /// 平台管理员（管理员/超管）无需加入社团即可直管任意社团
  bool get isPlatformAdmin => Session.userKind == 2;

  Future<void> loadTeams() async {
    loading = true;
    notifyListeners();
    try {
      myTeams = isPlatformAdmin
          ? (await Repos.club.teamList(currentPage: 1)).records
          : await Repos.club.myTeams();
      error = null;
      if (currentTeam == null && myTeams.isNotEmpty) {
        currentTeam = myTeams.first;
      }
      if (currentTeam != null) await loadMembers();
    } catch (e) {
      error = e.toString();
    }
    loading = false;
    notifyListeners();
  }

  void selectTeam(Team team) {
    currentTeam = team;
    loadMembers();
  }

  Future<void> loadMembers() async {
    if (currentTeam == null) return;
    try {
      members = await Repos.club.members(currentTeam!.id);
    } catch (e) {
      error = e.toString();
    }
    notifyListeners();
  }

  Future<String?> removeMember(int memberId) async {
    if (currentTeam == null) return '未选择社团';
    try {
      await Repos.club.removeMember(currentTeam!.id, memberId);
      await loadMembers();
      return null;
    } catch (e) {
      return e.toString();
    }
  }

  /// v1.4 批量移出成员
  Future<String?> batchRemoveMembers(List<int> memberIds) async {
    if (currentTeam == null) return '未选择社团';
    try {
      await Repos.club.batchRemoveMembers(currentTeam!.id, memberIds);
      await loadMembers();
      return null;
    } catch (e) {
      return e.toString();
    }
  }

  /// v1.4 设置成员角色（0 普通 / 1 管理员 / 2 社长）
  Future<String?> setMemberRole(int memberId, int role) async {
    if (currentTeam == null) return '未选择社团';
    try {
      await Repos.club.setMemberRole(currentTeam!.id, memberId, role);
      await loadMembers();
      return null;
    } catch (e) {
      return e.toString();
    }
  }

  /// 撤回移除：把成员重新加入（按 userId）
  Future<String?> restoreMember(int userId) async {
    if (currentTeam == null) return '未选择社团';
    try {
      await Repos.club.addMember(currentTeam!.id, userId, role: 0);
      await loadMembers();
      return null;
    } catch (e) {
      return e.toString();
    }
  }

  /// 活动发布/管理：复用基座 /api/club/{teamId}/news（经社团数据源活动 CRUD）
  Future<List<News>> teamActivities() async {
    if (currentTeam == null) return [];
    try {
      final page = await Repos.news.list(newsType: 'activity');
      return page.records.where((n) => n.teamId == currentTeam!.id).toList();
    } on ApiException {
      return [];
    }
  }

  Future<List<Member>> signupMembers(int newsId) async {
    try {
      return await Repos.signup.signupList(newsId);
    } on ApiException {
      return [];
    }
  }
}

/// 考勤中心（§2.4）：发起场次 / 场次详情轮询 / 手动点名 / 历史
class AttendanceViewModel extends ChangeNotifier {
  AttendanceSession? current;
  SessionDetail? detail;
  bool loading = false;
  String? error;
  List<AttendanceSession> history = [];

  Future<String?> createSession(
      int teamId, String title, int minutes, int? lateMinutes) async {
    loading = true;
    notifyListeners();
    try {
      current = await Repos.attendance
          .createSession(teamId, title, minutes, lateMinutes);
      error = null;
      loading = false;
      notifyListeners();
      return null;
    } catch (e) {
      error = e.toString();
      loading = false;
      notifyListeners();
      return error;
    }
  }

  Future<void> loadDetail(int sessionId) async {
    try {
      detail = await Repos.attendance.sessionDetail(sessionId);
      error = null;
    } catch (e) {
      error = e.toString();
    }
    notifyListeners();
  }

  /// v2.2.2 F-05：返回错误串（null 表示成功），并优先取当前打开场次的 detail.id
  Future<String?> close() async {
    final id = detail?.session.id ?? current?.id;
    if (id == null) return '场次不存在';
    try {
      await Repos.attendance.closeSession(id);
      await loadDetail(id);
      return null;
    } catch (e) {
      error = e.toString();
      notifyListeners();
      return error;
    }
  }

  /// v1.8：场次级手动点名（可为未签到成员新建记录）
  /// v2.2.2 F-05：返回错误串（null 表示成功），供界面串行锁与提示使用
  Future<String?> manualMark(int userId, int status) async {
    if (detail == null) return '场次不存在';
    try {
      await Repos.attendance.manualMark(detail!.session.id, userId, status);
      await loadDetail(detail!.session.id);
      return null;
    } catch (e) {
      error = e.toString();
      notifyListeners();
      return error;
    }
  }

  Future<void> loadHistory(int teamId) async {
    loading = true;
    notifyListeners();
    try {
      history = await Repos.attendance.teamSessions(teamId);
      error = null;
    } catch (e) {
      error = e.toString();
      history = [];
    }
    loading = false;
    notifyListeners();
  }
}

/// 学生扫码签到（§2.4）
class CheckinViewModel extends ChangeNotifier {
  bool loading = false;
  CheckinResult? result;
  String? error;

  Future<void> checkin({String? code, String? qrToken}) async {
    loading = true;
    result = null;
    error = null;
    notifyListeners();
    try {
      result = await Repos.attendance.checkin(code: code, qrToken: qrToken);
    } catch (e) {
      error = e.toString();
    }
    loading = false;
    notifyListeners();
  }
}

/// 请假审批（§2.5）
class LeaveManageViewModel extends ChangeNotifier {
  List<LeaveRequest> pending = [];
  bool loading = false;
  String? error;

  Future<void> load({int? teamId}) async {
    loading = true;
    notifyListeners();
    try {
      final all = await Repos.leave.list(teamId: teamId);
      pending = all.where((l) => l.status == 0).toList();
      error = null;
    } catch (e) {
      error = e.toString();
    }
    loading = false;
    notifyListeners();
  }

  Future<void> approve(int id) async {
    await Repos.leave.approve(id);
    await load();
  }

  Future<void> reject(int id) async {
    await Repos.leave.reject(id);
    await load();
  }
}

/// 报表查询（§2.6）
class ReportViewModel extends ChangeNotifier {
  List<Report> reports = [];
  ReportDetail? detail;
  bool loading = false;
  String? error;
  String? periodType;

  Future<void> load({int? teamId}) async {
    loading = true;
    notifyListeners();
    try {
      final page = await Repos.report
          .list(teamId: teamId, periodType: periodType);
      reports = page.records;
      error = null;
    } catch (e) {
      error = e.toString();
      reports = [];
    }
    loading = false;
    notifyListeners();
  }

  void filterByPeriod(String? type) {
    periodType = type;
    load();
  }

  Future<void> loadDetail(int id) async {
    loading = true;
    notifyListeners();
    try {
      detail = await Repos.report.detail(id);
      error = null;
    } catch (e) {
      error = e.toString();
    }
    loading = false;
    notifyListeners();
  }
}

/// 管理员：工作台总览 + 社团成立审批
class AdminHomeViewModel extends ChangeNotifier {
  StatsOverview? stats;
  List<TeamApply> applies = [];
  bool loading = false;

  Future<void> load() async {
    loading = true;
    notifyListeners();
    try {
      stats = await Repos.stats.overview();
    } on ApiException {
      stats = null;
    }
    try {
      applies = await Repos.teamApply.list();
    } on ApiException {
      applies = [];
    }
    loading = false;
    notifyListeners();
  }

  Future<void> approve(int id) async {
    await Repos.teamApply.approve(id);
    await load();
  }

  Future<void> reject(int id) async {
    await Repos.teamApply.reject(id);
    await load();
  }
}

/// 管理员账号与权限（v1.2，仅超管）
class AdminAccountViewModel extends ChangeNotifier {
  List<AdminAccount> accounts = [];
  List<PermissionItem> catalog = [];
  bool loading = false;
  String? error;

  Future<void> load() async {
    loading = true;
    notifyListeners();
    try {
      catalog = await Repos.adminAccount.permissions();
      accounts = await Repos.adminAccount.list();
      error = null;
    } catch (e) {
      error = e.toString();
      accounts = [];
    }
    loading = false;
    notifyListeners();
  }

  /// 按 group 分组返回权限项（保持清单声明顺序）
  Map<String, List<PermissionItem>> get grouped {
    final map = <String, List<PermissionItem>>{};
    for (final item in catalog) {
      map.putIfAbsent(item.group, () => []).add(item);
    }
    return map;
  }

  /// 权限 key → 展示名
  String labelOf(String key) {
    for (final item in catalog) {
      if (item.key == key) return item.name;
    }
    return key;
  }

  Future<String?> create({
    required String username,
    required String password,
    required String realName,
    String? phone,
    required List<String> permissions,
  }) async {
    try {
      await Repos.adminAccount.create(
        username: username,
        password: password,
        realName: realName,
        phone: phone,
        permissions: permissions,
      );
      await load();
      return null;
    } catch (e) {
      return e.toString();
    }
  }

  Future<String?> update(
    int id, {
    required String realName,
    String? phone,
    required List<String> permissions,
    int? status,
  }) async {
    try {
      await Repos.adminAccount.update(id,
          realName: realName,
          phone: phone,
          permissions: permissions,
          status: status);
      await load();
      return null;
    } catch (e) {
      return e.toString();
    }
  }

  Future<String?> resetPassword(int id, String password) async {
    try {
      await Repos.adminAccount.resetPassword(id, password);
      return null;
    } catch (e) {
      return e.toString();
    }
  }

  Future<String?> setStatus(int id, int status) async {
    try {
      await Repos.adminAccount.setStatus(id, status);
      await load();
      return null;
    } catch (e) {
      return e.toString();
    }
  }

  Future<String?> delete(int id) async {
    try {
      await Repos.adminAccount.delete(id);
      await load();
      return null;
    } catch (e) {
      return e.toString();
    }
  }
}

/// 花名册（§2.2）
class RosterViewModel extends ChangeNotifier {
  List<String> semesters = ['2025-2026-1'];
  List<String> classes = [];
  List<RosterStudent> students = [];
  String? selectedClass;
  String selectedSemester = '2025-2026-1';
  String keyword = '';
  int? selectedTeamId;
  bool loading = false;
  String? error;

  Future<void> init() async {
    loading = true;
    notifyListeners();
    try {
      final remoteSemesters = await Repos.roster.semesters();
      if (remoteSemesters.isNotEmpty) {
        semesters = remoteSemesters;
        selectedSemester = remoteSemesters.first;
      }
      classes = await Repos.roster.classes();
      await loadStudents();
    } catch (e) {
      error = e.toString();
    }
    loading = false;
    notifyListeners();
  }

  Future<void> loadStudents() async {
    try {
      final page = await Repos.roster.list(
        className: selectedClass,
        realName: keyword,
        semester: selectedSemester,
        teamId: selectedTeamId,
      );
      students = page.records;
      error = null;
    } catch (e) {
      error = e.toString();
    }
    notifyListeners();
  }

  void selectSemester(String s) {
    selectedSemester = s;
    loadStudents();
  }

  Future<List<String>> names(String className) => Repos.roster.names(className);

  void selectClass(String? c) {
    selectedClass = c;
    loadStudents();
  }

  void selectTeam(int? teamId) {
    selectedTeamId = teamId;
    loadStudents();
  }

  void search(String kw) {
    keyword = kw;
    loadStudents();
  }

  Future<RosterImportResult> import(String path, String name,
          {String mode = 'append', List<int>? bytes}) =>
      Repos.roster.import(path, name, mode: mode, bytes: bytes);

  Future<String?> addStudent(String className, String realName, String idCard) async {
    try {
      await Repos.roster.addStudent(className, realName, idCard);
      await loadStudents();
      return null;
    } catch (e) {
      return e.toString();
    }
  }

  /// v1.7 编辑学生
  Future<String?> updateStudent(int id,
      {String? semester,
      String? className,
      String? realName,
      String? gender,
      String? phone,
      String? idCard,
      int? status}) async {
    try {
      await Repos.roster.updateStudent(id,
          semester: semester,
          className: className,
          realName: realName,
          gender: gender,
          phone: phone,
          idCard: idCard,
          status: status);
      await loadStudents();
      return null;
    } catch (e) {
      return e.toString();
    }
  }

  /// v1.7 删除学生
  Future<String?> deleteStudent(int id) async {
    try {
      await Repos.roster.deleteStudent(id);
      await loadStudents();
      return null;
    } catch (e) {
      return e.toString();
    }
  }

  /// v1.7 批量删除
  Future<String?> batchDelete(List<int> ids) async {
    if (ids.isEmpty) return '请先选择学生';
    try {
      await Repos.roster.batchDeleteStudents(ids);
      await loadStudents();
      return null;
    } catch (e) {
      return e.toString();
    }
  }

  /// v1.7 导出 CSV 字节
  Future<List<int>> exportCsv() => Repos.roster.exportCsv(
        semester: selectedSemester,
        className: selectedClass,
        realName: keyword,
        teamId: selectedTeamId,
      );

  /// v1.7 学生所属社团
  Future<List<RosterTeamLink>> studentTeams(int rosterId) => Repos.roster.teams(rosterId);

  Future<String?> addStudentTeam(int rosterId, int teamId, {int role = 0}) async {
    try {
      await Repos.roster.addTeam(rosterId, teamId, role: role);
      await loadStudents();
      return null;
    } catch (e) {
      return e.toString();
    }
  }

  Future<String?> removeStudentTeam(int rosterId, int memberId) async {
    try {
      await Repos.roster.removeTeam(rosterId, memberId);
      await loadStudents();
      return null;
    } catch (e) {
      return e.toString();
    }
  }

  Future<String?> setStudentTeamRole(int rosterId, int memberId, int role) async {
    try {
      await Repos.roster.setTeamRole(rosterId, memberId, role);
      await loadStudents();
      return null;
    } catch (e) {
      return e.toString();
    }
  }

  Future<void> toggle(RosterStudent s) async {
    if (s.status == 1) {
      await Repos.roster.disable(s.id);
    } else {
      await Repos.roster.enable(s.id);
    }
    await loadStudents();
  }
}

/// 教师管理（§2.3）
class TeacherViewModel extends ChangeNotifier {
  List<Teacher> teachers = [];
  bool loading = false;
  String? error;

  Future<void> load() async {
    loading = true;
    notifyListeners();
    try {
      teachers = await Repos.teacher.list();
      error = null;
    } catch (e) {
      error = e.toString();
      teachers = [];
    }
    loading = false;
    notifyListeners();
  }

  Future<String?> create(
      String username, String password, String realName, String phone) async {
    try {
      await Repos.teacher.create(username, password, realName, phone);
      await load();
      return null;
    } catch (e) {
      return e.toString();
    }
  }

  Future<void> bind(int teacherId, int teamId) async {
    await Repos.teacher.bindTeam(teacherId, teamId);
    await load();
  }

  Future<void> unbind(int teacherId, int teamId) async {
    await Repos.teacher.unbindTeam(teacherId, teamId);
    await load();
  }

  /// v1.4 编辑教师
  Future<String?> update(int id,
      {String? realName, String? phone, String? password}) async {
    try {
      await Repos.teacher.update(id, realName: realName, phone: phone, password: password);
      await load();
      return null;
    } catch (e) {
      return e.toString();
    }
  }

  /// v1.4 删除教师
  Future<String?> remove(int id) async {
    try {
      await Repos.teacher.delete(id);
      await load();
      return null;
    } catch (e) {
      return e.toString();
    }
  }

  /// v1.4 批量删除教师
  Future<String?> batchRemove(List<int> ids) async {
    try {
      await Repos.teacher.batchDelete(ids);
      await load();
      return null;
    } catch (e) {
      return e.toString();
    }
  }
}

/// 软件自定义与报表周期配置（§2.6、§2.7）
class ConfigViewModel extends ChangeNotifier {
  Map<String, dynamic> configs = {};
  ReportSchedule schedule = ReportSchedule();
  bool loading = false;
  String? error;

  Future<void> load() async {
    loading = true;
    notifyListeners();
    try {
      configs = await Repos.config.getAll();
      schedule = await Repos.config.getSchedule();
      error = null;
    } catch (e) {
      error = e.toString();
    }
    loading = false;
    notifyListeners();
  }

  Future<String?> saveConfigs(Map<String, dynamic> updates) async {
    try {
      await Repos.config.update(updates);
      await load();
      return null;
    } catch (e) {
      return e.toString();
    }
  }

  Future<String?> saveSchedule(ReportSchedule s) async {
    try {
      await Repos.config.saveSchedule(s);
      schedule = s;
      notifyListeners();
      return null;
    } catch (e) {
      return e.toString();
    }
  }

  /// 轮播图 URL 列表（carousel.* 配置键）
  List<String> get carouselUrls => configs.entries
      .where((e) => e.key.startsWith('carousel.'))
      .map((e) => e.value.toString())
      .where((s) => s.isNotEmpty)
      .toList();

  String get marquee =>
      (configs['notice.marquee'] ?? '').toString();

  String get welcome =>
      (configs['home.welcome'] ?? '').toString();
}
