part of 'models.dart';

// ==================== v1.10 客户端：追平服务端 v1.9~v1.12.2 ====================

/// 年级聚合（/api/roster/grades?source=roster|class，/api/roster/graduate/grades）
class GradeInfo {
  final String grade;
  final int classCount;
  final int studentCount;
  /// 归档页专用：在册 / 已归档人数
  final int? rosterCount;
  final int? archivedCount;

  GradeInfo({
    required this.grade,
    this.classCount = 0,
    this.studentCount = 0,
    this.rosterCount,
    this.archivedCount,
  });

  factory GradeInfo.fromJson(Map<String, dynamic> json) => GradeInfo(
        grade: (json['grade'] ?? '').toString(),
        classCount: json['classCount'] as int? ?? 0,
        studentCount: json['studentCount'] as int? ?? 0,
        rosterCount: json['rosterCount'] as int?,
        archivedCount: json['archivedCount'] as int?,
      );
}

/// 班级名单（/api/roster/class-list）
class ClassInfo {
  final int id;
  final String grade;
  final String name;
  final int studentCount;

  ClassInfo({
    required this.id,
    required this.grade,
    required this.name,
    this.studentCount = 0,
  });

  factory ClassInfo.fromJson(Map<String, dynamic> json) => ClassInfo(
        id: json['id'] as int? ?? 0,
        grade: (json['grade'] ?? '').toString(),
        name: (json['name'] ?? json['className'] ?? '').toString(),
        studentCount: json['studentCount'] as int? ?? 0,
      );
}

/// 班级批量删除结果：skipped 逐条原因
class ClassBatchDeleteResult {
  final int requested;
  final int deleted;
  final int students;
  final List<({int id, String name, String reason})> skipped;

  ClassBatchDeleteResult({
    this.requested = 0,
    this.deleted = 0,
    this.students = 0,
    this.skipped = const [],
  });

  factory ClassBatchDeleteResult.fromJson(Map<String, dynamic> json) =>
      ClassBatchDeleteResult(
        requested: json['requested'] as int? ?? 0,
        deleted: json['deleted'] as int? ?? 0,
        students: json['students'] as int? ?? 0,
        skipped: ((json['skipped'] as List? ?? []).map((e) {
          final m = (e as Map).cast<String, dynamic>();
          return (
            id: m['id'] as int? ?? 0,
            name: (m['name'] ?? '').toString(),
            reason: (m['reason'] ?? '').toString()
          );
        }).toList()),
      );
}

/// 毕业归档学生（/api/roster/graduate/list）
class GraduateArchive {
  final int id;
  final int rosterId;
  final String realName;
  final String className;
  final String semester;
  final String? phone;
  final String? studentNo;
  final String? teamIds;
  final String? teamRoles;
  final String? teamNames;
  final String? reason;
  final String? archiveTime;
  final String? operator;
  /// v1.12 批次归档
  final String? batchId;

  GraduateArchive({
    required this.id,
    this.rosterId = 0,
    required this.realName,
    this.className = '',
    this.semester = '',
    this.phone,
    this.studentNo,
    this.teamIds,
    this.teamRoles,
    this.teamNames,
    this.reason,
    this.archiveTime,
    this.operator,
    this.batchId,
  });

  factory GraduateArchive.fromJson(Map<String, dynamic> json) => GraduateArchive(
        id: json['id'] as int? ?? 0,
        rosterId: json['rosterId'] as int? ?? 0,
        realName: (json['realName'] ?? '').toString(),
        className: (json['className'] ?? '').toString(),
        semester: (json['semester'] ?? json['grade'] ?? '').toString(),
        phone: json['phone']?.toString(),
        studentNo: json['studentNo']?.toString(),
        teamIds: json['teamIds']?.toString(),
        teamRoles: json['teamRoles']?.toString(),
        teamNames: json['teamNames']?.toString(),
        reason: json['reason']?.toString(),
        archiveTime: (json['archiveTime'] ?? json['createTime'])?.toString(),
        operator: (json['operator'] ?? json['operatorName'])?.toString(),
        batchId: json['batchId']?.toString(),
      );
}

/// 归档预览结果
class GraduatePreview {
  final int total;
  final int matched;
  final int already;
  final int unmatched;
  final Map<String, dynamic> mapping;
  final List<String> samples;
  final List<String> errors;

  GraduatePreview({
    this.total = 0,
    this.matched = 0,
    this.already = 0,
    this.unmatched = 0,
    this.mapping = const {},
    this.samples = const [],
    this.errors = const [],
  });

  factory GraduatePreview.fromJson(Map<String, dynamic> json) => GraduatePreview(
        total: json['total'] as int? ?? 0,
        matched: json['matched'] as int? ?? 0,
        already: json['already'] as int? ?? 0,
        unmatched: json['unmatched'] as int? ?? 0,
        mapping: (json['mapping'] as Map?)?.cast<String, dynamic>() ?? {},
        samples:
            ((json['samples'] as List?) ?? []).map((e) => e.toString()).toList(),
        errors:
            ((json['errors'] as List?) ?? []).map((e) => e.toString()).toList(),
      );
}

/// 归档批次（/api/roster/graduate/batches）
class ArchiveBatch {
  final String batchId;
  final int count;
  final String? grade;
  final String? reason;
  final String? createTime;
  final String? operator;

  ArchiveBatch({
    required this.batchId,
    this.count = 0,
    this.grade,
    this.reason,
    this.createTime,
    this.operator,
  });

  factory ArchiveBatch.fromJson(Map<String, dynamic> json) => ArchiveBatch(
        batchId: (json['batchId'] ?? '').toString(),
        count: json['count'] as int? ?? 0,
        grade: json['grade']?.toString(),
        reason: json['reason']?.toString(),
        createTime: (json['createTime'] ?? json['archiveTime'])?.toString(),
        operator: json['operator']?.toString(),
      );
}

/// 联系方式（学生 /api/contact/for-me，教师 /api/contact/admins）
class ContactInfo {
  final String realName;
  final String? phone;
  final String? role; // 指导教师 / 社长 / 管理员
  final String? teamName;
  final String? tip;

  ContactInfo({
    required this.realName,
    this.phone,
    this.role,
    this.teamName,
    this.tip,
  });

  factory ContactInfo.fromJson(Map<String, dynamic> json) => ContactInfo(
        realName: (json['realName'] ?? json['nickName'] ?? '').toString(),
        phone: json['phone']?.toString(),
        role: json['role']?.toString(),
        teamName: json['teamName']?.toString(),
        tip: json['tip']?.toString(),
      );
}

/// 教师-社团绑定（/api/teacher/{id}/teams）
class TeacherTeamLink {
  final int memberId;
  final int teamId;
  final String teamName;

  TeacherTeamLink({
    this.memberId = 0,
    required this.teamId,
    this.teamName = '',
  });

  factory TeacherTeamLink.fromJson(Map<String, dynamic> json) => TeacherTeamLink(
        memberId: (json['memberId'] as num?)?.toInt() ?? 0,
        teamId: (json['teamId'] as num?)?.toInt() ?? 0,
        teamName: (json['teamName'] ?? '').toString(),
      );
}

/// 教师多社团绑定结果
class BindTeamsResult {
  final int bound;
  final int added;
  final int removed;

  BindTeamsResult({this.bound = 0, this.added = 0, this.removed = 0});

  factory BindTeamsResult.fromJson(Map<String, dynamic> json) => BindTeamsResult(
        bound: json['bound'] as int? ?? 0,
        added: json['added'] as int? ?? 0,
        removed: json['removed'] as int? ?? 0,
      );
}

/// 社长管理列表（/api/president/list）
class PresidentInfo {
  final int memberId;
  final int userId;
  final String realName;
  final String username;
  final String? phone;
  final String? className;
  final String? teamNames;
  final String? createTime;

  PresidentInfo({
    this.memberId = 0,
    this.userId = 0,
    required this.realName,
    this.username = '',
    this.phone,
    this.className,
    this.teamNames,
    this.createTime,
  });

  factory PresidentInfo.fromJson(Map<String, dynamic> json) => PresidentInfo(
        memberId: (json['memberId'] as num?)?.toInt() ?? 0,
        userId: (json['userId'] as num?)?.toInt() ?? 0,
        realName: (json['realName'] ?? json['nickName'] ?? '').toString(),
        username: (json['username'] ?? '').toString(),
        phone: json['phone']?.toString(),
        className: json['className']?.toString(),
        teamNames: (json['teamNames'] ?? json['teamName'])?.toString(),
        createTime: (json['createTime'] ?? json['joinTime'])?.toString(),
      );
}

/// 配置目录项（/api/config/schema）
class ConfigSchemaItem {
  final String key;
  final String name;
  final String group;
  /// switch / select / number / text / textarea
  final String type;
  final dynamic value;
  final bool changed;
  final List<({String value, String label})> options;

  ConfigSchemaItem({
    required this.key,
    required this.name,
    this.group = '其它',
    this.type = 'text',
    this.value,
    this.changed = false,
    this.options = const [],
  });

  factory ConfigSchemaItem.fromJson(Map<String, dynamic> json) =>
      ConfigSchemaItem(
        key: (json['key'] ?? json['cfgKey'] ?? '').toString(),
        name: (json['name'] ?? json['label'] ?? '').toString(),
        group: (json['group'] ?? '其它').toString(),
        type: (json['type'] ?? json['control'] ?? 'text').toString(),
        value: json['value'],
        changed: json['changed'] == 1 || json['changed'] == true,
        options: ((json['options'] as List?) ?? []).map((e) {
          if (e is Map) {
            final m = e.cast<String, dynamic>();
            return (
              value: (m['value'] ?? '').toString(),
              label: (m['label'] ?? m['name'] ?? '').toString()
            );
          }
          return (value: e.toString(), label: e.toString());
        }).toList(),
      );
}

/// 场次逐人明细行（/api/report/session-details）
class SessionDetailRow {
  final int? sessionId;
  final String? sessionNo;
  final String? teamName;
  final String? sessionName;
  final String? startTime;
  final String? className;
  final String realName;
  final String? phone;
  final String? role;
  /// 1 出勤 / 2 迟到 / 3 请假 / 4 缺勤
  final int status;
  final String? checkinTime;
  final String? method;

  SessionDetailRow({
    this.sessionId,
    this.sessionNo,
    this.teamName,
    this.sessionName,
    this.startTime,
    this.className,
    required this.realName,
    this.phone,
    this.role,
    this.status = 4,
    this.checkinTime,
    this.method,
  });

  String get statusLabel => switch (status) {
        1 => '出勤',
        2 => '迟到',
        3 => '请假',
        _ => '缺勤',
      };

  factory SessionDetailRow.fromJson(Map<String, dynamic> json) =>
      SessionDetailRow(
        sessionId: (json['sessionId'] as num?)?.toInt(),
        sessionNo: json['sessionNo']?.toString(),
        teamName: json['teamName']?.toString(),
        sessionName: (json['sessionName'] ?? json['title'])?.toString(),
        startTime: json['startTime']?.toString(),
        className: json['className']?.toString(),
        realName: (json['realName'] ?? json['nickName'] ?? '').toString(),
        phone: json['phone']?.toString(),
        role: json['role']?.toString(),
        status: (json['status'] as num?)?.toInt() ?? 4,
        checkinTime: json['checkinTime']?.toString(),
        method: json['method']?.toString(),
      );
}

/// 个人考勤档案（/api/report/person-profile）
class PersonProfile {
  final List<({String realName, String? className, String? phone})> persons;
  final List<SessionDetailRow> records;
  final Map<String, dynamic> summary;

  PersonProfile({
    this.persons = const [],
    this.records = const [],
    this.summary = const {},
  });

  factory PersonProfile.fromJson(Map<String, dynamic> json) => PersonProfile(
        persons: ((json['persons'] as List? ?? []).map((e) {
          final m = (e as Map).cast<String, dynamic>();
          return (
            realName: (m['realName'] ?? m['nickName'] ?? '').toString(),
            className: m['className']?.toString(),
            phone: m['phone']?.toString()
          );
        }).toList()),
        records: ((json['records'] as List? ?? [])
            .map((e) =>
                SessionDetailRow.fromJson((e as Map).cast<String, dynamic>()))
            .toList()),
        summary: (json['summary'] as Map?)?.cast<String, dynamic>() ?? {},
      );
}

/// 连续缺勤预警（/api/report/absence-warning）
class AbsenceWarning {
  final String realName;
  final String? className;
  final String? phone;
  final String? role;
  final int streak;
  final String? lastAttend;
  final int totalSessions;

  AbsenceWarning({
    required this.realName,
    this.className,
    this.phone,
    this.role,
    this.streak = 0,
    this.lastAttend,
    this.totalSessions = 0,
  });

  factory AbsenceWarning.fromJson(Map<String, dynamic> json) => AbsenceWarning(
        realName: (json['realName'] ?? json['nickName'] ?? '').toString(),
        className: json['className']?.toString(),
        phone: json['phone']?.toString(),
        role: json['role']?.toString(),
        streak: json['streak'] as int? ?? 0,
        lastAttend: json['lastAttend']?.toString(),
        totalSessions: json['totalSessions'] as int? ?? 0,
      );
}

/// 花名册级联删除结果
class RosterBatchDeleteResult {
  final int requested;
  final int roster;
  final int deleted;
  final int accounts;
  final int members;
  final int records;

  RosterBatchDeleteResult({
    this.requested = 0,
    this.roster = 0,
    this.deleted = 0,
    this.accounts = 0,
    this.members = 0,
    this.records = 0,
  });

  factory RosterBatchDeleteResult.fromJson(Map<String, dynamic> json) =>
      RosterBatchDeleteResult(
        requested: json['requested'] as int? ?? 0,
        roster: json['roster'] as int? ?? 0,
        deleted: json['deleted'] as int? ?? json['roster'] as int? ?? 0,
        accounts: json['accounts'] as int? ?? 0,
        members: json['members'] as int? ?? 0,
        records: json['records'] as int? ?? 0,
      );
}

/// 孤儿体检结果
class OrphanCheckResult {
  final int orphanAccounts;
  final int orphanMembers;
  final int orphanRecords;
  final int orphanClasses;
  final bool hasOrphan;

  OrphanCheckResult({
    this.orphanAccounts = 0,
    this.orphanMembers = 0,
    this.orphanRecords = 0,
    this.orphanClasses = 0,
    this.hasOrphan = false,
  });

  factory OrphanCheckResult.fromJson(Map<String, dynamic> json) =>
      OrphanCheckResult(
        orphanAccounts: json['orphanAccounts'] as int? ?? 0,
        orphanMembers: json['orphanMembers'] as int? ?? 0,
        orphanRecords: json['orphanRecords'] as int? ?? 0,
        orphanClasses: json['orphanClasses'] as int? ?? 0,
        hasOrphan: json['hasOrphan'] == true || json['hasOrphan'] == 1,
      );
}

/// 孤儿清理结果
class OrphanPurgeResult {
  final int accounts;
  final int members;
  final int records;
  final int classes;

  OrphanPurgeResult({
    this.accounts = 0,
    this.members = 0,
    this.records = 0,
    this.classes = 0,
  });

  factory OrphanPurgeResult.fromJson(Map<String, dynamic> json) =>
      OrphanPurgeResult(
        accounts: json['accounts'] as int? ?? 0,
        members: json['members'] as int? ?? 0,
        records: json['records'] as int? ?? 0,
        classes: json['classes'] as int? ?? 0,
      );
}

/// 归档导入结果（preview 之外的写操作统计）
class GraduateImportResult {
  final int total;
  final int archived;
  final int skipped;
  final List<String> errors;

  GraduateImportResult({
    this.total = 0,
    this.archived = 0,
    this.skipped = 0,
    this.errors = const [],
  });

  factory GraduateImportResult.fromJson(Map<String, dynamic> json) =>
      GraduateImportResult(
        total: json['total'] as int? ?? 0,
        archived: json['archived'] as int? ?? 0,
        skipped: json['skipped'] as int? ?? 0,
        errors:
            ((json['errors'] as List?) ?? []).map((e) => e.toString()).toList(),
      );
}

/// 多社团场次查询条件
class SessionQuery {
  final List<int> teamIds;
  final String? status; // live
  final int currentPage;
  final int pageSize;

  SessionQuery({
    this.teamIds = const [],
    this.status,
    this.currentPage = 1,
    this.pageSize = 20,
  });

  Map<String, dynamic> toQuery() => {
        if (teamIds.isNotEmpty) 'teamIds': teamIds.join(','),
        if (status != null && status!.isNotEmpty) 'status': status,
        'currentPage': currentPage,
        'pageSize': pageSize,
      };
}
