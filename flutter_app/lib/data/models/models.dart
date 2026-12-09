// 数据模型：契约 §1 基座 + §2 新增接口的 fromJson 建模
part 'models_v110.dart';
/// 通用分页结构（基座）：{records,total,size,current,pages}
class PageData<T> {
  final List<T> records;
  final int total;
  final int size;
  final int current;
  final int pages;

  PageData({
    required this.records,
    required this.total,
    required this.size,
    required this.current,
    required this.pages,
  });

  factory PageData.fromJson(
    Map<String, dynamic> json,
    T Function(Map<String, dynamic>) fromJson,
  ) {
    final list = (json['records'] as List? ?? [])
        .map((e) => fromJson((e as Map).cast<String, dynamic>()))
        .toList();
    return PageData(
      records: list,
      total: json['total'] as int? ?? list.length,
      size: json['size'] as int? ?? list.length,
      current: json['current'] as int? ?? 1,
      pages: json['pages'] as int? ?? 1,
    );
  }
}

/// 登录返回（§1.1 / §2.1），学生登录额外带 userKind:0
/// v1.2：管理员额外带 isSuper / permissions
class LoginResult {
  final String token;
  final int userId;
  final String username;
  final String nickname;
  final bool isAdmin;
  final int userKind; // 0 学生 / 1 教师 / 2 管理员
  final bool isSuper;
  final List<String> permissions;
  /// v1.8：首次登录需强制改密（后台统一建号的学生/教师）
  final bool mustChangePassword;
  /// v1.8：学生账号已完成手机号密码绑定
  final bool bound;

  LoginResult({
    required this.token,
    required this.userId,
    required this.username,
    required this.nickname,
    required this.isAdmin,
    this.userKind = -1,
    this.isSuper = false,
    this.permissions = const [],
    this.mustChangePassword = false,
    this.bound = false,
  });

  factory LoginResult.fromJson(Map<String, dynamic> json) => LoginResult(
        token: (json['token'] ?? '').toString(),
        userId: json['userId'] as int? ?? 0,
        username: (json['username'] ?? '').toString(),
        nickname: (json['nickname'] ?? '').toString(),
        isAdmin: json['isAdmin'] == 1 || json['isAdmin'] == true,
        userKind: json['userKind'] as int? ?? -1,
        isSuper: json['isSuper'] == 1 || json['isSuper'] == true,
        permissions: parsePermissions(json['permissions']),
        mustChangePassword:
            json['mustChangePassword'] == 1 || json['mustChangePassword'] == true,
        bound: json['bindStatus'] == 1 || json['bindStatus'] == true,
      );

  Map<String, dynamic> get profile => {
        'userId': userId,
        'username': username,
        'nickname': nickname,
        'isAdmin': isAdmin,
        'userKind': userKind,
        'isSuper': isSuper ? 1 : 0,
        'permissions': permissions,
      };
}

/// 已删除社团归档（v1.8）：可从归档列表恢复
class ArchivedTeam {
  final int id;
  final int teamId;
  final String teamName;
  final String? leader;
  final String? location;
  final String? deletedAt;
  final String? deletedByName;

  ArchivedTeam({
    required this.id,
    required this.teamId,
    required this.teamName,
    this.leader,
    this.location,
    this.deletedAt,
    this.deletedByName,
  });

  factory ArchivedTeam.fromJson(Map<String, dynamic> json) => ArchivedTeam(
        id: json['id'] as int? ?? 0,
        teamId: json['teamId'] as int? ?? 0,
        teamName: (json['teamName'] ?? '').toString(),
        leader: json['leader']?.toString(),
        location: json['location']?.toString(),
        deletedAt: json['deletedAt']?.toString(),
        deletedByName: json['deletedByName']?.toString(),
      );
}

/// 权限列表兼容解析：支持数组与逗号分隔字符串（契约 §1.3）
List<String> parsePermissions(dynamic value) {
  if (value == null) return const [];
  final Iterable<dynamic> raw =
      value is Iterable ? value : value.toString().split(',');
  return raw
      .map((e) => e.toString().trim())
      .where((e) => e.isNotEmpty)
      .toList();
}

/// 可选权限项（契约 §1.1、§2 `/api/admin-account/permissions`）
class PermissionItem {
  final String key;
  final String name;
  final String group;
  final bool sensitive;

  const PermissionItem({
    required this.key,
    required this.name,
    required this.group,
    this.sensitive = false,
  });

  factory PermissionItem.fromJson(Map<String, dynamic> json) => PermissionItem(
        key: (json['key'] ?? '').toString(),
        name: (json['name'] ?? json['key'] ?? '').toString(),
        group: (json['group'] ?? '其他').toString(),
        sensitive: json['sensitive'] == 1 || json['sensitive'] == true,
      );

  /// 敏感项的父模块 key（如 roster.import → roster），非敏感项返回 null
  String? get parentKey {
    final i = key.indexOf('.');
    return i <= 0 ? null : key.substring(0, i);
  }
}

/// 管理员账号（契约 §2、§5.1）
class AdminAccount {
  final int id;
  final String username;
  final String realName;
  final String? phone;
  final bool isSuper;
  final int status; // 1 启用 / 0 禁用
  final List<String> permissions;
  final String? createTime;

  AdminAccount({
    required this.id,
    required this.username,
    required this.realName,
    this.phone,
    this.isSuper = false,
    this.status = 1,
    this.permissions = const [],
    this.createTime,
  });

  factory AdminAccount.fromJson(Map<String, dynamic> json) => AdminAccount(
        id: json['id'] as int? ?? 0,
        username: (json['username'] ?? '').toString(),
        realName: (json['realName'] ?? json['real_name'] ?? '').toString(),
        phone: json['phone']?.toString(),
        isSuper: json['isSuper'] == 1 || json['isSuper'] == true,
        status: json['status'] as int? ?? 1,
        permissions: parsePermissions(json['permissions']),
        createTime: json['createTime']?.toString(),
      );
}

/// 登录页可用方式（§2.1）：{wechat:false}
class AuthProviders {
  final bool wechat;

  AuthProviders({required this.wechat});

  factory AuthProviders.fromJson(Map<String, dynamic> json) =>
      AuthProviders(wechat: json['wechat'] == true);
}

/// 社团分类
class Category {
  final int id;
  final String categoryName;

  Category({required this.id, required this.categoryName});

  factory Category.fromJson(Map<String, dynamic> json) => Category(
        id: json['id'] as int? ?? 0,
        categoryName: (json['categoryName'] ?? json['name'] ?? '').toString(),
      );
}

/// 社团（§1.2 team）
class Team {
  final int id;
  final String teamName;
  final int? categoryId;
  final String? categoryName;
  final String? cover;
  final String? intro;
  final int memberCount;
  final String? createTime;
  /// v1.10：服务端 v1.11.1 起按 member.role 实时反查（2 学生社长 / 3 指导教师）
  final String? studentLeader;
  final String? advisor;

  Team({
    required this.id,
    required this.teamName,
    this.categoryId,
    this.categoryName,
    this.cover,
    this.intro,
    this.memberCount = 0,
    this.createTime,
    this.studentLeader,
    this.advisor,
  });

  factory Team.fromJson(Map<String, dynamic> json) => Team(
        id: json['id'] as int? ?? 0,
        teamName: (json['teamName'] ?? json['name'] ?? '').toString(),
        categoryId: json['categoryId'] as int?,
        categoryName: json['categoryName']?.toString(),
        cover: json['cover']?.toString(),
        intro: json['intro']?.toString(),
        memberCount: json['memberCount'] as int? ?? 0,
        createTime: json['createTime']?.toString(),
        studentLeader: json['studentLeader']?.toString(),
        advisor: json['advisor']?.toString(),
      );
}

/// 活动/新闻/公告（§1.2 news）
class News {
  final int id;
  final int? teamId;
  final String? teamName;
  final String title;
  final String? cover;
  final String? content;
  final String? newsType; // activity / notice / news
  final String? location;
  final String? startTime;
  final String? endTime;
  final String? createTime;

  News({
    required this.id,
    required this.title,
    this.teamId,
    this.teamName,
    this.cover,
    this.content,
    this.newsType,
    this.location,
    this.startTime,
    this.endTime,
    this.createTime,
  });

  bool get isActivity => newsType == 'activity' || startTime != null;

  factory News.fromJson(Map<String, dynamic> json) => News(
        id: json['id'] as int? ?? 0,
        title: (json['title'] ?? '').toString(),
        teamId: json['teamId'] as int?,
        teamName: json['teamName']?.toString(),
        cover: json['cover']?.toString(),
        content: json['content']?.toString(),
        newsType: json['newsType']?.toString(),
        location: json['location']?.toString(),
        startTime: json['startTime']?.toString(),
        endTime: json['endTime']?.toString(),
        createTime: json['createTime']?.toString(),
      );
}

/// 站内通知（§1.2）
class AppNotification {
  final int id;
  final String title;
  final String? content;
  final bool read;
  final String? createTime;

  AppNotification({
    required this.id,
    required this.title,
    this.content,
    this.read = false,
    this.createTime,
  });

  factory AppNotification.fromJson(Map<String, dynamic> json) =>
      AppNotification(
        id: json['id'] as int? ?? 0,
        title: (json['title'] ?? '').toString(),
        content: json['content']?.toString(),
        read: json['readFlag'] == 1 ||
            json['readFlag'] == true ||
            json['read'] == true,
        createTime: json['createTime']?.toString(),
      );
}

/// 社团成员：role 0 普通成员 / 2 社长 / 3 指导教师（v1.5 起 role=1 已删除，2 与 3 即社团管理员）
class Member {
  /// member 表主键（批量移除/改角色需要）
  final int id;
  final int userId;
  final String nickName;
  final int role;
  final int status;
  final String? joinTime;

  Member({
    this.id = 0,
    required this.userId,
    required this.nickName,
    this.role = 0,
    this.status = 1,
    this.joinTime,
  });

  String get roleLabel => role == 2
      ? '社长'
      : role == 3
          ? '指导教师'
          : '成员';

  bool get isPresident => role == 2;

  factory Member.fromJson(Map<String, dynamic> json) => Member(
        id: json['id'] as int? ?? 0,
        userId: json['userId'] as int? ?? 0,
        nickName: (json['nickName'] ?? json['nickname'] ?? '').toString(),
        role: json['role'] as int? ?? 0,
        status: json['status'] as int? ?? 1,
        joinTime: json['joinTime']?.toString(),
      );
}

/// 我的报名（§1.2 signup）
class MySignup {
  final int id;
  final int newsId;
  final String title;
  final String? status;
  final String? createTime;

  MySignup({
    required this.id,
    required this.newsId,
    required this.title,
    this.status,
    this.createTime,
  });

  factory MySignup.fromJson(Map<String, dynamic> json) => MySignup(
        id: json['id'] as int? ?? 0,
        newsId: json['newsId'] as int? ?? 0,
        title: (json['title'] ?? '').toString(),
        status: json['status']?.toString(),
        createTime: json['createTime']?.toString(),
      );
}

/// 花名册学生（§2.2，列表不含身份证；v1.3 增加手机号）
class RosterStudent {
  final int id;
  final String className;
  final String realName;
  /// v1.9 服务端新增学号字段
  final String? studentNo;
  final String? phone;
  final int status; // 1 启用 / 0 停用
  final String? createTime;
  final String? gender;
  final String? semester;
  final bool hasIdCard;
  /// 所属社团展示串，如「吉他社(社长)、篮球社」
  final String? teamNames;

  RosterStudent({
    required this.id,
    required this.className,
    required this.realName,
    this.studentNo,
    this.phone,
    this.status = 1,
    this.createTime,
    this.gender,
    this.semester,
    this.hasIdCard = false,
    this.teamNames,
  });

  factory RosterStudent.fromJson(Map<String, dynamic> json) => RosterStudent(
        id: json['id'] as int? ?? 0,
        className: (json['className'] ?? '').toString(),
        realName: (json['realName'] ?? '').toString(),
        studentNo: json['studentNo']?.toString(),
        phone: json['phone']?.toString(),
        status: json['status'] as int? ?? 1,
        createTime: json['createTime']?.toString(),
        gender: json['gender']?.toString(),
        semester: json['semester']?.toString(),
        hasIdCard: json['hasIdCard'] == true,
        teamNames: (json['teamNames'] ?? '').toString(),
      );
}

/// 学生在某个社团里的归属记录（后台花名册"所属社团"用）
class RosterTeamLink {
  final int memberId;
  final int teamId;
  final String teamName;
  final int role; // 0 成员 / 2 社长 / 3 指导教师
  final int status; // 1 在社 / 0 已退出

  RosterTeamLink({
    required this.memberId,
    required this.teamId,
    required this.teamName,
    this.role = 0,
    this.status = 1,
  });

  String get roleLabel => role == 2 ? '社长' : role == 3 ? '指导教师' : '成员';

  factory RosterTeamLink.fromJson(Map<String, dynamic> json) => RosterTeamLink(
        memberId: (json['memberId'] as num?)?.toInt() ?? 0,
        teamId: (json['teamId'] as num?)?.toInt() ?? 0,
        teamName: (json['teamName'] ?? '').toString(),
        role: (json['role'] as num?)?.toInt() ?? 0,
        status: (json['status'] as num?)?.toInt() ?? 1,
      );
}

/// 花名册导入统计（§2.2）
class RosterImportResult {
  final int total;
  final int success;
  final int failed;
  final List<({int row, String msg})> errors;

  RosterImportResult({
    required this.total,
    required this.success,
    required this.failed,
    required this.errors,
  });

  factory RosterImportResult.fromJson(Map<String, dynamic> json) =>
      RosterImportResult(
        total: json['total'] as int? ?? 0,
        success: json['success'] as int? ?? 0,
        failed: json['failed'] as int? ?? 0,
        errors: ((json['errors'] as List? ?? [])
            .map((e) => (
                  row: ((e as Map)['row'] as int?) ?? 0,
                  msg: ((e)['msg'] ?? '').toString()
                ))
            .toList()),
      );
}

/// 教师（§2.3）
class Teacher {
  final int id;
  final String username;
  final String realName;
  final String? phone;
  final String? createTime;

  Teacher({
    required this.id,
    required this.username,
    required this.realName,
    this.phone,
    this.createTime,
  });

  factory Teacher.fromJson(Map<String, dynamic> json) => Teacher(
        id: json['id'] as int? ?? 0,
        username: (json['username'] ?? '').toString(),
        realName: (json['realName'] ?? '').toString(),
        phone: json['phone']?.toString(),
        createTime: json['createTime']?.toString(),
      );
}

/// 考勤场次（§2.4）
class AttendanceSession {
  final int id;
  final int teamId;
  final String? teamName;
  final String title;
  final String code; // 6 位签到码
  final String? qrToken;
  final String? serverTime;
  final String? startTime;
  final String? expireTime;
  final int? lateMinutes;
  final int status; // 1 进行中 / 0 已结束

  AttendanceSession({
    required this.id,
    required this.teamId,
    required this.title,
    required this.code,
    this.teamName,
    this.qrToken,
    this.serverTime,
    this.startTime,
    this.expireTime,
    this.lateMinutes,
    this.status = 1,
  });

  factory AttendanceSession.fromJson(Map<String, dynamic> json) =>
      AttendanceSession(
        id: json['id'] as int? ?? 0,
        teamId: json['teamId'] as int? ?? 0,
        teamName: json['teamName']?.toString(),
        title: (json['title'] ?? '').toString(),
        code: (json['code'] ?? '').toString(),
        qrToken: json['qrToken']?.toString(),
        serverTime: json['serverTime']?.toString(),
        startTime: json['startTime']?.toString(),
        expireTime: json['expireTime']?.toString(),
        lateMinutes: json['lateMinutes'] as int?,
        status: json['status'] as int? ?? 1,
      );
}

/// 场次实时名单成员（§2.4）：status 0 未签 / 1 出勤 / 2 迟到 / 3 请假
class SessionMember {
  final int userId;
  final String nickName;
  final String? className;
  final String? phone;
  final int status;
  final String? method; // qr / code / manual
  final String? checkinTime;

  SessionMember({
    required this.userId,
    required this.nickName,
    this.className,
    this.phone,
    this.status = 0,
    this.method,
    this.checkinTime,
  });

  bool get checked => status == 1 || status == 2;

  String get statusLabel => status == 1
      ? '出勤'
      : status == 2
          ? '迟到'
          : status == 3
              ? '请假'
              : '缺勤';

  factory SessionMember.fromJson(Map<String, dynamic> json) => SessionMember(
        userId: json['userId'] as int? ?? 0,
        nickName: (json['nickName'] ?? '').toString(),
        className: json['className']?.toString(),
        phone: json['phone']?.toString(),
        status: json['status'] as int? ?? 0,
        method: json['method']?.toString(),
        checkinTime: json['checkinTime']?.toString(),
      );
}

/// 场次详情（§2.4）：session + members + serverTime
class SessionDetail {
  final AttendanceSession session;
  final List<SessionMember> members;
  final String serverTime;

  SessionDetail({
    required this.session,
    required this.members,
    required this.serverTime,
  });

  factory SessionDetail.fromJson(Map<String, dynamic> json) => SessionDetail(
        session: AttendanceSession.fromJson(json),
        members: ((json['members'] as List? ?? [])
            .map((e) =>
                SessionMember.fromJson((e as Map).cast<String, dynamic>()))
            .toList()),
        serverTime: (json['serverTime'] ?? '').toString(),
      );
}

/// 签到结果（§2.4）：status 1 出勤 / 2 迟到
class CheckinResult {
  final int status;
  final String checkinTime;
  final String serverTime;

  CheckinResult({
    required this.status,
    required this.checkinTime,
    required this.serverTime,
  });

  factory CheckinResult.fromJson(Map<String, dynamic> json) => CheckinResult(
        status: json['status'] as int? ?? 1,
        checkinTime: (json['checkinTime'] ?? '').toString(),
        serverTime: (json['serverTime'] ?? '').toString(),
      );
}

/// 我的签到记录（§2.4）
class AttendanceRecord {
  final int id;
  final int sessionId;
  final String? teamName;
  final String? title;
  final int status; // 1 出勤 / 2 迟到 / 0 缺勤
  final String? method;
  final String? checkinTime;

  AttendanceRecord({
    required this.id,
    required this.sessionId,
    this.teamName,
    this.title,
    this.status = 0,
    this.method,
    this.checkinTime,
  });

  String get statusLabel => status == 1
      ? '出勤'
      : status == 2
          ? '迟到'
          : status == 3
              ? '请假'
              : '缺勤';

  factory AttendanceRecord.fromJson(Map<String, dynamic> json) =>
      AttendanceRecord(
        id: json['id'] as int? ?? 0,
        sessionId: json['sessionId'] as int? ?? 0,
        teamName: json['teamName']?.toString(),
        title: json['title']?.toString(),
        status: json['status'] as int? ?? 0,
        method: json['method']?.toString(),
        checkinTime: json['checkinTime']?.toString(),
      );
}

/// 请假申请（§2.5）：status 0 待审 / 1 通过 / 2 驳回
class LeaveRequest {
  final int id;
  final int teamId;
  final String? teamName;
  final int userId;
  final String nickName;
  final String startTime;
  final String endTime;
  final String reason;
  final int status;
  final String? comment;
  final String? createTime;

  LeaveRequest({
    required this.id,
    required this.teamId,
    required this.userId,
    required this.nickName,
    required this.startTime,
    required this.endTime,
    required this.reason,
    this.teamName,
    this.status = 0,
    this.comment,
    this.createTime,
  });

  String get statusLabel =>
      status == 1 ? '已通过' : status == 2 ? '已驳回' : '待审批';

  factory LeaveRequest.fromJson(Map<String, dynamic> json) => LeaveRequest(
        id: json['id'] as int? ?? 0,
        teamId: json['teamId'] as int? ?? 0,
        teamName: json['teamName']?.toString(),
        userId: json['userId'] as int? ?? 0,
        nickName: (json['nickName'] ?? '').toString(),
        startTime: (json['startTime'] ?? '').toString(),
        endTime: (json['endTime'] ?? '').toString(),
        reason: (json['reason'] ?? '').toString(),
        status: json['status'] as int? ?? 0,
        comment: json['comment']?.toString(),
        createTime: json['createTime']?.toString(),
      );
}

/// 报表快照（§2.6）
class Report {
  final int id;
  final int teamId;
  final String teamName;
  final String periodStart;
  final String periodEnd;
  final String periodType; // daily/weekly/monthly
  final String? createTime;

  Report({
    required this.id,
    required this.teamId,
    required this.teamName,
    required this.periodStart,
    required this.periodEnd,
    required this.periodType,
    this.createTime,
  });

  factory Report.fromJson(Map<String, dynamic> json) => Report(
        id: json['id'] as int? ?? 0,
        teamId: json['teamId'] as int? ?? 0,
        teamName: (json['teamName'] ?? '').toString(),
        periodStart: (json['periodStart'] ?? '').toString(),
        periodEnd: (json['periodEnd'] ?? '').toString(),
        periodType: (json['periodType'] ?? 'daily').toString(),
        createTime: json['createTime']?.toString(),
      );
}

/// 报表明细行（§2.6；v1.3 增加班级/手机号用于身份识别）
class ReportItem {
  final int userId;
  final String nickName;
  final String? className;
  final String? phone;
  final int shouldAttend;
  final int attended;
  final int absent;
  final int late;
  final int leave;
  final double rate;

  ReportItem({
    required this.userId,
    required this.nickName,
    this.className,
    this.phone,
    required this.shouldAttend,
    required this.attended,
    required this.absent,
    required this.late,
    required this.leave,
    required this.rate,
  });

  factory ReportItem.fromJson(Map<String, dynamic> json) => ReportItem(
        userId: json['userId'] as int? ?? 0,
        nickName: (json['nickName'] ?? '').toString(),
        className: json['className']?.toString(),
        phone: json['phone']?.toString(),
        shouldAttend: json['shouldAttend'] as int? ?? 0,
        attended: json['attended'] as int? ?? 0,
        absent: json['absent'] as int? ?? 0,
        late: json['late'] as int? ?? 0,
        leave: json['leave'] as int? ?? 0,
        rate: (json['rate'] as num?)?.toDouble() ?? 0,
      );
}

/// 报表明细（§2.6）
class ReportDetail {
  final Report report;
  final List<ReportItem> items;

  ReportDetail({required this.report, required this.items});

  factory ReportDetail.fromJson(Map<String, dynamic> json) => ReportDetail(
        report: Report.fromJson(json),
        items: ((json['items'] as List? ?? [])
            .map((e) => ReportItem.fromJson((e as Map).cast<String, dynamic>()))
            .toList()),
      );
}

/// 工作台总览（§1.2 stats/overview）
class StatsOverview {
  final int teamCount;
  final int memberCount;
  final int activityCount;
  final int noticeCount;
  final int pendingApplyCount;
  final int teacherCount;
  final int studentCount;

  StatsOverview({
    this.teamCount = 0,
    this.memberCount = 0,
    this.activityCount = 0,
    this.noticeCount = 0,
    this.pendingApplyCount = 0,
    this.teacherCount = 0,
    this.studentCount = 0,
  });

  factory StatsOverview.fromJson(Map<String, dynamic> json) => StatsOverview(
        teamCount: json['teamCount'] as int? ?? 0,
        memberCount: json['memberCount'] as int? ?? 0,
        activityCount: json['activityCount'] as int? ?? 0,
        noticeCount: json['noticeCount'] as int? ?? 0,
        pendingApplyCount: json['pendingApplyCount'] as int? ?? 0,
        teacherCount: json['teacherCount'] as int? ?? 0,
        studentCount: json['studentCount'] as int? ?? 0,
      );
}

/// 首页聚合（§2.7）
class HomeBootstrap {
  final List<({String imageUrl, String? linkUrl})> carousels;
  final List<News> notices;
  final List<Team> recommendTeams;
  final List<News> latestActivities;
  final String welcome;

  HomeBootstrap({
    required this.carousels,
    required this.notices,
    required this.recommendTeams,
    required this.latestActivities,
    this.welcome = '',
  });

  factory HomeBootstrap.fromJson(Map<String, dynamic> json) => HomeBootstrap(
        carousels: ((json['carousels'] as List? ?? [])
            .map((e) => (
                  imageUrl: ((e as Map)['imageUrl'] ?? '').toString(),
                  linkUrl: (e)['linkUrl']?.toString()
                ))
            .toList()),
        notices: ((json['notices'] as List? ?? [])
            .map((e) => News.fromJson((e as Map).cast<String, dynamic>()))
            .toList()),
        recommendTeams: ((json['recommendTeams'] as List? ?? [])
            .map((e) => Team.fromJson((e as Map).cast<String, dynamic>()))
            .toList()),
        latestActivities: ((json['latestActivities'] as List? ?? [])
            .map((e) => News.fromJson((e as Map).cast<String, dynamic>()))
            .toList()),
        welcome: (json['welcome'] ?? '').toString(),
      );
}

/// 社团成立申请（§1.2 team-apply）
class TeamApply {
  final int id;
  final String teamName;
  final String? applyName;
  final String? reason;
  final int status; // 0 待审 / 1 通过 / 2 驳回
  final String? createTime;

  TeamApply({
    required this.id,
    required this.teamName,
    this.applyName,
    this.reason,
    this.status = 0,
    this.createTime,
  });

  factory TeamApply.fromJson(Map<String, dynamic> json) => TeamApply(
        id: json['id'] as int? ?? 0,
        teamName: (json['teamName'] ?? '').toString(),
        applyName: json['applyName']?.toString(),
        reason: json['reason']?.toString(),
        status: json['status'] as int? ?? 0,
        createTime: json['createTime']?.toString(),
      );
}

/// 报表周期配置（§2.6）
class ReportSchedule {
  final String cron;
  final String periodType; // daily/weekly/monthly
  final bool enabled;

  ReportSchedule({
    this.cron = '0 0 2 * * *',
    this.periodType = 'daily',
    this.enabled = true,
  });

  factory ReportSchedule.fromJson(Map<String, dynamic> json) =>
      ReportSchedule(
        cron: (json['cron'] ?? '0 0 2 * * *').toString(),
        periodType: (json['periodType'] ?? 'daily').toString(),
        enabled: json['enabled'] != false,
      );

  Map<String, dynamic> toJson() =>
      {'cron': cron, 'periodType': periodType, 'enabled': enabled};
}

/// 社长/指导教师联系方式（§2.1）
class PresidentContact {
  final String realName;
  final String? phone;

  PresidentContact({required this.realName, this.phone});

  factory PresidentContact.fromJson(Map<String, dynamic> json) =>
      PresidentContact(
        realName: (json['realName'] ?? json['nickName'] ?? '').toString(),
        phone: json['phone']?.toString(),
      );
}

/// 我管理的社团（§4.1 /api/member/my-managed）：role 2 社长 / 3 指导教师
class ManagedTeam {
  final int teamId;
  final String teamName;
  final int role;

  ManagedTeam({
    required this.teamId,
    required this.teamName,
    required this.role,
  });

  factory ManagedTeam.fromJson(Map<String, dynamic> json) => ManagedTeam(
        teamId: json['teamId'] as int? ?? 0,
        teamName: (json['teamName'] ?? '').toString(),
        role: json['role'] as int? ?? 0,
      );
}

/// 加入社团申请（§2.2）：status 0 待审 / 1 通过 / 2 驳回
class JoinApply {
  final int id;
  final int teamId;
  final String teamName;
  final String className;
  final String realName;
  final String phone;
  final String idCardMask;
  final int status;
  final String? applyTime;
  final String? reviewComment;

  JoinApply({
    required this.id,
    required this.teamId,
    required this.teamName,
    required this.className,
    required this.realName,
    required this.phone,
    required this.idCardMask,
    this.status = 0,
    this.applyTime,
    this.reviewComment,
  });

  String get statusLabel =>
      status == 1 ? '已通过' : status == 2 ? '已驳回' : '待审批';

  factory JoinApply.fromJson(Map<String, dynamic> json) => JoinApply(
        id: json['id'] as int? ?? 0,
        teamId: json['teamId'] as int? ?? 0,
        teamName: (json['teamName'] ?? '').toString(),
        className: (json['className'] ?? '').toString(),
        realName: (json['realName'] ?? '').toString(),
        phone: (json['phone'] ?? '').toString(),
        idCardMask: (json['idCardMask'] ?? '').toString(),
        status: json['status'] as int? ?? 0,
        applyTime: json['applyTime']?.toString(),
        reviewComment: json['reviewComment']?.toString(),
      );
}

/// 退出社团申请（§2.4）：status 0 待审 / 1 通过 / 2 驳回
class QuitApply {
  final int id;
  final int teamId;
  final String teamName;
  final int userId;
  final String realName;
  final String? reason;
  final int status;
  final String? applyTime;

  QuitApply({
    required this.id,
    required this.teamId,
    required this.teamName,
    this.userId = 0,
    required this.realName,
    this.reason,
    this.status = 0,
    this.applyTime,
  });

  String get statusLabel =>
      status == 1 ? '已通过' : status == 2 ? '已驳回' : '待审批';

  factory QuitApply.fromJson(Map<String, dynamic> json) => QuitApply(
        id: json['id'] as int? ?? 0,
        teamId: json['teamId'] as int? ?? 0,
        teamName: (json['teamName'] ?? '').toString(),
        userId: json['userId'] as int? ?? 0,
        realName: (json['realName'] ?? json['nickName'] ?? '').toString(),
        reason: json['reason']?.toString(),
        status: json['status'] as int? ?? 0,
        applyTime: json['applyTime']?.toString(),
      );
}
