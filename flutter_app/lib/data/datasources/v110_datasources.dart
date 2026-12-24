// v1.10 数据源：追平服务端 v1.9~v1.12.2 的新增接口
// 独立于旧文件，避免动 browse/manage 1000+ 行既有实现；Repos 统一装配。
import 'dart:convert';

import '../../core/api_client.dart';
import '../../core/local_store.dart';
import '../models/models.dart';
import 'base.dart';

// ==================== 1. 花名册与毕业归档 ====================

abstract class RosterV110DataSource {
  /// source=roster|class
  Future<List<GradeInfo>> grades({required String source});
  Future<List<ClassInfo>> classList({String? grade});
  Future<ClassInfo> createClass(String grade, String name);
  Future<void> updateClass(int id, {String? grade, String? name});
  Future<ClassBatchDeleteResult> batchDeleteClasses(List<int> ids,
      {bool withStudents = false});
  Future<void> deleteClass(int id);
  Future<void> importClasses(String filePath, String fileName);
  /// 导出班级名单 CSV（UTF-8 BOM）
  Future<List<int>> exportClasses({String? grade});

  Future<OrphanCheckResult> orphanCheck();
  Future<OrphanPurgeResult> orphanPurge();
  Future<void> clearRoster({String? grade});
  Future<RosterBatchDeleteResult> batchDeleteStudents(List<int> ids);

  /// 毕业归档
  Future<List<GradeInfo>> graduateGrades();
  Future<PageData<GraduateArchive>> graduateList({
    int currentPage = 1,
    String? keyword,
    String? semester,
    String? className,
  });
  Future<GraduatePreview> graduatePreview(String filePath, String fileName,
      {String? semester});
  Future<GraduateImportResult> graduateImport(String filePath, String fileName,
      {String? semester, String? reason});
  Future<GraduateImportResult> graduateBatch(List<int> ids, {String? reason});
  Future<List<ArchiveBatch>> graduateBatches();
  Future<void> restoreGraduate(int id);
  Future<void> restoreBatch(String batchId);
  Future<void> purgeGraduate(int id);
  Future<List<int>> exportGraduates({
    String? keyword,
    String? semester,
    String? className,
  });
}

class RosterV110ApiDataSource extends ApiDataSource
    implements RosterV110DataSource {
  RosterV110ApiDataSource(ApiClient api) : super(api);

  @override
  Future<List<GradeInfo>> grades({required String source}) async {
    final data = await api.get('/api/roster/grades', query: {'source': source});
    return _grades(data);
  }

  @override
  Future<List<ClassInfo>> classList({String? grade}) async {
    final data = await api.get('/api/roster/class-list',
        query: {if (grade != null) 'grade': grade});
    return _classes(data);
  }

  @override
  Future<ClassInfo> createClass(String grade, String name) async {
    final data = await api.post('/api/roster/class-list',
        data: {'grade': grade, 'name': name});
    return ClassInfo.fromJson((data as Map).cast<String, dynamic>());
  }

  @override
  Future<void> updateClass(int id, {String? grade, String? name}) => api.put(
      '/api/roster/class-list/$id',
      data: {if (grade != null) 'grade': grade, if (name != null) 'name': name});

  @override
  Future<ClassBatchDeleteResult> batchDeleteClasses(List<int> ids,
          {bool withStudents = false}) async =>
      ClassBatchDeleteResult.fromJson(
        (await api.post('/api/roster/class-list/batch-delete',
                data: {'ids': ids, 'withStudents': withStudents})
            as Map)
            .cast<String, dynamic>(),
      );

  @override
  Future<void> deleteClass(int id) =>
      api.delete('/api/roster/class-list/$id');

  @override
  Future<void> importClasses(String filePath, String fileName) =>
      api.upload('/api/roster/class-list/import', filePath, fileName);

  @override
  Future<List<int>> exportClasses({String? grade}) => api.download(
      '/api/roster/class-list/template',
      query: {if (grade != null) 'grade': grade});

  @override
  Future<OrphanCheckResult> orphanCheck() async =>
      OrphanCheckResult.fromJson(
          (await api.get('/api/roster/orphan-check') as Map)
              .cast<String, dynamic>());

  @override
  Future<OrphanPurgeResult> orphanPurge() async => OrphanPurgeResult.fromJson(
      (await api.post('/api/roster/orphan-purge') as Map).cast<String, dynamic>());

  @override
  Future<void> clearRoster({String? grade}) =>
      api.post('/api/roster/clear', data: {if (grade != null) 'grade': grade});

  @override
  Future<RosterBatchDeleteResult> batchDeleteStudents(List<int> ids) async =>
      RosterBatchDeleteResult.fromJson(
          (await api.post('/api/roster/batch-delete', data: {'ids': ids}) as Map)
              .cast<String, dynamic>());

  @override
  Future<List<GradeInfo>> graduateGrades() async => _grades(
      await api.get('/api/roster/graduate/grades'), compatGraduate: true);

  @override
  Future<PageData<GraduateArchive>> graduateList({
    int currentPage = 1,
    String? keyword,
    String? semester,
    String? className,
  }) async {
    final data = await api.get('/api/roster/graduate/list', query: {
      'currentPage': currentPage,
      'pageSize': 20,
      if (keyword != null && keyword.isNotEmpty) 'keyword': keyword,
      if (semester != null && semester.isNotEmpty) 'semester': semester,
      if (className != null && className.isNotEmpty) 'className': className,
    });
    return PageData.fromJson(
        (data as Map).cast<String, dynamic>(),
        (e) => GraduateArchive.fromJson(e));
  }

  @override
  Future<GraduatePreview> graduatePreview(String filePath, String fileName,
          {String? semester}) async =>
      GraduatePreview.fromJson((await api.upload(
              '/api/roster/graduate/preview', filePath, fileName,
              extra: {if (semester != null) 'semester': semester})
          as Map)
          .cast<String, dynamic>());

  @override
  Future<GraduateImportResult> graduateImport(String filePath, String fileName,
          {String? semester, String? reason}) async =>
      GraduateImportResult.fromJson((await api.upload(
              '/api/roster/graduate/import', filePath, fileName,
              extra: {
                if (semester != null) 'semester': semester,
                if (reason != null) 'reason': reason
              })
          as Map)
          .cast<String, dynamic>());

  @override
  Future<GraduateImportResult> graduateBatch(List<int> ids,
          {String? reason}) async =>
      GraduateImportResult.fromJson((await api.post(
              '/api/roster/graduate/batch',
              data: {'ids': ids, if (reason != null) 'reason': reason})
          as Map)
          .cast<String, dynamic>());

  @override
  Future<List<ArchiveBatch>> graduateBatches() async =>
      ((await api.get('/api/roster/graduate/batches') as List? ?? [])
          .map((e) => ArchiveBatch.fromJson((e as Map).cast<String, dynamic>()))
          .toList());

  @override
  Future<void> restoreGraduate(int id) =>
      api.post('/api/roster/graduate/$id/restore');

  @override
  Future<void> restoreBatch(String batchId) =>
      api.post('/api/roster/graduate/batch/$batchId/restore');

  @override
  Future<void> purgeGraduate(int id) => api.delete('/api/roster/graduate/$id');

  @override
  Future<List<int>> exportGraduates({
    String? keyword,
    String? semester,
    String? className,
  }) =>
      api.download('/api/roster/graduate/export', query: {
        if (keyword != null && keyword.isNotEmpty) 'keyword': keyword,
        if (semester != null && semester.isNotEmpty) 'semester': semester,
        if (className != null && className.isNotEmpty) 'className': className,
      });

  static List<GradeInfo> _grades(dynamic data, {bool compatGraduate = false}) {
    final raw = data is Map ? (data['grades'] as List? ?? []) : (data as List? ?? []);
    return raw
        .map((e) => GradeInfo.fromJson((e as Map).cast<String, dynamic>()))
        .toList();
  }

  static List<ClassInfo> _classes(dynamic data) {
    final raw = data is Map ? (data['classes'] as List? ?? []) : (data as List? ?? []);
    return raw
        .map((e) => ClassInfo.fromJson((e as Map).cast<String, dynamic>()))
        .toList();
  }
}

class RosterV110MockDataSource implements RosterV110DataSource {
  RosterV110MockDataSource(this._store);
  final LocalStore _store;
  Future<void> _save() => _store.persist();

  @override
  Future<List<GradeInfo>> grades({required String source}) async =>
      _store.gradeList
          .map((e) => GradeInfo.fromJson(e))
          .toList()
        ..sort((a, b) => b.grade.compareTo(a.grade));

  @override
  Future<List<ClassInfo>> classList({String? grade}) async {
    final rows = _store.classList.where((e) =>
        grade == null || grade.isEmpty || (e['grade'] ?? '') == grade);
    return rows.map((e) => ClassInfo.fromJson(e)).toList();
  }

  @override
  Future<ClassInfo> createClass(String grade, String name) async {
    if (_store.classList.any((e) =>
        (e['grade'] ?? '') == grade && (e['name'] ?? '') == name)) {
      throw ApiException(400, '班级「$name」已存在');
    }
    final row = {
      'id': _store.nextId('classList'),
      'grade': grade,
      'name': name,
      'studentCount': 0,
    };
    _store.classList.add(row);
    await _save();
    return ClassInfo.fromJson(row);
  }

  @override
  Future<void> updateClass(int id, {String? grade, String? name}) async {
    final row = _store.classList.firstWhere(
      (e) => (e['id'] as int?) == id,
      orElse: () => throw ApiException(404, '班级不存在'),
    );
    if (grade != null) {
      row['grade'] = grade;
      for (final s in _store.roster.where((s) => s['className'] == row['name'])) {
        s['semester'] = grade;
      }
    }
    if (name != null) {
      final old = row['name'];
      row['name'] = name;
      for (final s in _store.roster.where((s) => s['className'] == old)) {
        s['className'] = name;
      }
    }
    await _save();
  }

  @override
  Future<ClassBatchDeleteResult> batchDeleteClasses(List<int> ids,
      {bool withStudents = false}) async {
    var deleted = 0;
    var students = 0;
    final skipped = <({int id, String name, String reason})>[];
    for (final id in ids) {
      final idx = _store.classList.indexWhere((e) => (e['id'] as int?) == id);
      if (idx < 0) {
        skipped.add((id: id, name: '', reason: '班级不存在'));
        continue;
      }
      final row = _store.classList[idx];
      final count = _store.roster.where((s) => s['className'] == row['name']).length;
      if (count > 0 && !withStudents) {
        skipped.add((id: id, name: row['name'] ?? '', reason: '班里还有 $count 名学生'));
        continue;
      }
      if (withStudents) {
        _store.roster.removeWhere((s) => s['className'] == row['name']);
        students += count;
      }
      _store.classList.removeAt(idx);
      deleted++;
    }
    await _save();
    return ClassBatchDeleteResult(
        requested: ids.length,
        deleted: deleted,
        students: students,
        skipped: skipped);
  }

  @override
  Future<void> deleteClass(int id) async {
    final r = await batchDeleteClasses([id]);
    if (r.skipped.isNotEmpty) throw ApiException(400, r.skipped.first.reason);
  }

  @override
  Future<void> importClasses(String filePath, String fileName) async {
    // 离线模式无法读文件真实内容；导入入口在 UI 上提示「离线演示模式不支持导入」。
    throw ApiException(400, '离线演示模式不支持导入，请连接服务端后使用');
  }

  @override
  Future<List<int>> exportClasses({String? grade}) async => _bom(_classCsv(grade));

  @override
  Future<OrphanCheckResult> orphanCheck() async {
    // 离线数据以花名册为事实来源，正常无孤儿
    return OrphanCheckResult(hasOrphan: false);
  }

  @override
  Future<OrphanPurgeResult> orphanPurge() async => OrphanPurgeResult();

  @override
  Future<void> clearRoster({String? grade}) async {
    _store.roster.removeWhere(
        (s) => grade == null || grade.isEmpty || (s['semester'] ?? '') == grade);
    if (grade == null || grade.isEmpty) {
      _store.classList.clear();
    }
    await _save();
  }

  @override
  Future<RosterBatchDeleteResult> batchDeleteStudents(List<int> ids) async {
    final before = _store.roster.length;
    _store.roster.removeWhere((s) => ids.contains((s['id'] as int?) ?? 0));
    final removed = before - _store.roster.length;
    await _save();
    return RosterBatchDeleteResult(
        requested: ids.length, roster: removed, deleted: removed);
  }

  @override
  Future<List<GradeInfo>> graduateGrades() async =>
      grades(source: 'roster').then((list) => list
          .map((g) => GradeInfo(
                grade: g.grade,
                classCount: g.classCount,
                studentCount: g.studentCount,
                rosterCount: g.studentCount,
                archivedCount: _store.graduateArchives
                    .where((a) => (a['semester'] ?? '') == g.grade)
                    .length,
              ))
          .toList());

  @override
  Future<PageData<GraduateArchive>> graduateList({
    int currentPage = 1,
    String? keyword,
    String? semester,
    String? className,
  }) async {
    var rows = _store.graduateArchives.where((a) {
      if (semester != null && semester.isNotEmpty &&
          (a['semester'] ?? '') != semester) return false;
      if (className != null && className.isNotEmpty &&
          (a['className'] ?? '') != className) return false;
      if (keyword != null && keyword.isNotEmpty) {
        final k = keyword.toLowerCase();
        if (!((a['realName'] ?? '').toString().toLowerCase().contains(k) ||
            (a['className'] ?? '').toString().toLowerCase().contains(k))) {
          return false;
        }
      }
      return true;
    }).toList();
    final total = rows.length;
    final size = 20;
    final start = ((currentPage - 1) * size).clamp(0, total);
    final end = (start + size).clamp(0, total);
    rows = rows.sublist(start, end);
    return PageData(
      records: rows.map((e) => GraduateArchive.fromJson(e)).toList(),
      total: total,
      size: size,
      current: currentPage,
      pages: total == 0 ? 1 : (total / size).ceil(),
    );
  }

  @override
  Future<GraduatePreview> graduatePreview(String filePath, String fileName,
          {String? semester}) async =>
      GraduatePreview(
        total: 0,
        errors: const ['离线演示模式不支持名单文件预览，请连接服务端后使用'],
      );

  @override
  Future<GraduateImportResult> graduateImport(String filePath, String fileName,
          {String? semester, String? reason}) async =>
      throw ApiException(400, '离线演示模式不支持导入，请连接服务端后使用');

  @override
  Future<GraduateImportResult> graduateBatch(List<int> ids,
      {String? reason}) async {
    var moved = 0;
    for (final id in ids) {
      final idx = _store.roster.indexWhere((s) => (s['id'] as int?) == id);
      if (idx < 0) continue;
      final s = _store.roster.removeAt(idx);
      _store.graduateArchives.add({
        ...s,
        'rosterId': s['id'],
        'id': _store.nextId('graduateArchives'),
        'reason': reason ?? '手动勾选归档',
        'archiveTime': DateTime.now().toString().substring(0, 19),
        'operator': '离线管理员',
      });
      moved++;
    }
    await _save();
    return GraduateImportResult(total: ids.length, archived: moved);
  }

  @override
  Future<List<ArchiveBatch>> graduateBatches() async => _store.graduateBatches
      .map((e) => ArchiveBatch.fromJson(e))
      .toList();

  @override
  Future<void> restoreGraduate(int id) async {
    final idx =
        _store.graduateArchives.indexWhere((a) => (a['id'] as int?) == id);
    if (idx < 0) throw ApiException(404, '归档不存在');
    final a = _store.graduateArchives.removeAt(idx);
    final row = Map<String, dynamic>.from(a)
      ..remove('rosterId')
      ..remove('reason')
      ..remove('archiveTime')
      ..remove('operator')
      ..remove('batchId');
    row['id'] = a['rosterId'] ?? a['id'];
    _store.roster.add(row);
    await _save();
  }

  @override
  Future<void> restoreBatch(String batchId) async {
    final rows = _store.graduateArchives
        .where((a) => (a['batchId'] ?? '') == batchId)
        .toList();
    for (final a in rows) {
      await restoreGraduate((a['id'] as int?) ?? 0);
    }
    _store.graduateBatches.removeWhere((b) => (b['batchId'] ?? '') == batchId);
    await _save();
  }

  @override
  Future<void> purgeGraduate(int id) async {
    _store.graduateArchives.removeWhere((a) => (a['id'] as int?) == id);
    await _save();
  }

  @override
  Future<List<int>> exportGraduates({
    String? keyword,
    String? semester,
    String? className,
  }) async {
    final p = await graduateList(keyword: keyword, semester: semester, className: className);
    final buf = StringBuffer('年级,班级,姓名,手机号,学号,归档原因,归档时间\n');
    for (final r in p.records) {
      buf.writeln([
        r.semester, r.className, r.realName, r.phone ?? '', r.studentNo ?? '',
        r.reason ?? '', r.archiveTime ?? '',
      ].map((e) => _csv(e.toString())).join(','));
    }
    return _bom(buf.toString());
  }

  String _classCsv(String? grade) {
    final buf = StringBuffer('年级,班级,在册人数\n');
    for (final c in _store.classList) {
      if (grade != null && grade.isNotEmpty && (c['grade'] ?? '') != grade) continue;
      buf.writeln('${c['grade']},${c['name']},${c['studentCount'] ?? 0}');
    }
    return buf.toString();
  }

  static List<int> _bom(String text) => <int>[0xEF, 0xBB, 0xBF, ...utf8.encode(text)];
  static String _csv(String s) =>
      '"${s.replaceAll('"', '""')}"';
}

// ==================== 2. 组织与人员 ====================

abstract class OrgV110DataSource {
  Future<List<Category>> categories();
  Future<void> addCategory(String name);
  Future<void> editCategory(int id, String name);
  Future<void> deleteCategory(int id);

  Future<List<TeacherTeamLink>> teacherTeams(int teacherId);
  Future<BindTeamsResult> bindTeacherTeams(int teacherId, List<int> teamIds);

  Future<List<PresidentInfo>> presidents({String? keyword, int? teamId});
  Future<void> createPresident(int teamId, int userId, String phone);
  Future<void> updatePresident(int memberId, {String? phone, int? teamId});
  Future<void> removePresident(int memberId);
  Future<List<PresidentInfo>> myPresident();
  Future<void> updateMyPhone(String phone);

  Future<List<ContactInfo>> contactForMe();
  Future<List<ContactInfo>> contactAdmins();

  /// 校验教师名/登录名是否已存在（服务端不再自动建号）
  Future<bool> teacherExists(String keyword);
}

class OrgV110ApiDataSource extends ApiDataSource implements OrgV110DataSource {
  OrgV110ApiDataSource(ApiClient api) : super(api);

  @override
  Future<List<Category>> categories() async =>
      ((await api.get('/api/category/list') as List? ?? [])
          .map((e) => Category.fromJson((e as Map).cast<String, dynamic>()))
          .toList());

  @override
  Future<void> addCategory(String name) =>
      api.post('/api/category', data: {'categoryName': name});

  @override
  Future<void> editCategory(int id, String name) =>
      api.put('/api/category', data: {'id': id, 'categoryName': name});

  @override
  Future<void> deleteCategory(int id) => api.delete('/api/category/$id');

  @override
  Future<List<TeacherTeamLink>> teacherTeams(int teacherId) async =>
      ((await api.get('/api/teacher/$teacherId/teams') as List? ?? [])
          .map((e) => TeacherTeamLink.fromJson((e as Map).cast<String, dynamic>()))
          .toList());

  @override
  Future<BindTeamsResult> bindTeacherTeams(int teacherId, List<int> teamIds) async =>
      BindTeamsResult.fromJson((await api.put('/api/teacher/$teacherId/bind-teams',
              data: {'teamIds': teamIds}) as Map)
          .cast<String, dynamic>());

  @override
  Future<List<PresidentInfo>> presidents({String? keyword, int? teamId}) async =>
      ((await api.get('/api/president/list', query: {
            if (keyword != null && keyword.isNotEmpty) 'keyword': keyword,
            if (teamId != null) 'teamId': teamId,
          }) as List? ?? [])
          .map((e) => PresidentInfo.fromJson((e as Map).cast<String, dynamic>()))
          .toList());

  @override
  Future<void> createPresident(int teamId, int userId, String phone) =>
      api.post('/api/president',
          data: {'teamId': teamId, 'userId': userId, 'phone': phone});

  @override
  Future<void> updatePresident(int memberId, {String? phone, int? teamId}) =>
      api.put('/api/president/$memberId',
          data: {if (phone != null) 'phone': phone, if (teamId != null) 'teamId': teamId});

  @override
  Future<void> removePresident(int memberId) =>
      api.delete('/api/president/$memberId');

  @override
  Future<List<PresidentInfo>> myPresident() async =>
      ((await api.get('/api/president/mine') as List? ?? [])
          .map((e) => PresidentInfo.fromJson((e as Map).cast<String, dynamic>()))
          .toList());

  @override
  Future<void> updateMyPhone(String phone) =>
      api.put('/api/president/me', data: {'phone': phone});

  @override
  Future<List<ContactInfo>> contactForMe() async =>
      _contacts(await api.get('/api/contact/for-me'));

  @override
  Future<List<ContactInfo>> contactAdmins() async =>
      _contacts(await api.get('/api/contact/admins'));

  @override
  Future<bool> teacherExists(String keyword) async {
    final list = await api.get('/api/teacher/list') as List? ?? [];
    return list.any((e) {
      final m = e as Map;
      return (m['realName'] ?? '').toString() == keyword ||
          (m['username'] ?? '').toString() == keyword;
    });
  }

  static List<ContactInfo> _contacts(dynamic data) {
    // 服务端可能返回单个对象或数组
    if (data is Map) return [ContactInfo.fromJson(data.cast<String, dynamic>())];
    return (data as List? ?? [])
        .map((e) => ContactInfo.fromJson((e as Map).cast<String, dynamic>()))
        .toList();
  }
}

class OrgV110MockDataSource implements OrgV110DataSource {
  OrgV110MockDataSource(this._store);
  final LocalStore _store;
  Future<void> _save() => _store.persist();

  @override
  Future<List<Category>> categories() async =>
      _store.categories.map((e) => Category.fromJson(e)).toList();

  @override
  Future<void> addCategory(String name) async {
    if (name.trim().isEmpty) throw ApiException(400, '分类名称不能为空');
    if (_store.categories.any((e) => (e['categoryName'] ?? '') == name)) {
      throw ApiException(400, '分类「$name」已存在');
    }
    _store.categories.add({'id': _store.nextId('categories'), 'categoryName': name});
    await _save();
  }

  @override
  Future<void> editCategory(int id, String name) async {
    if (name.trim().isEmpty) throw ApiException(400, '分类名称不能为空');
    final row = _store.categories.firstWhere(
      (e) => (e['id'] as int?) == id,
      orElse: () => throw ApiException(404, '分类不存在'),
    );
    if (_store.categories.any((e) =>
        e != row && (e['categoryName'] ?? '') == name)) {
      throw ApiException(400, '分类「$name」已存在');
    }
    row['categoryName'] = name;
    await _save();
  }

  @override
  Future<void> deleteCategory(int id) async {
    final row = _store.categories.firstWhere(
      (e) => (e['id'] as int?) == id,
      orElse: () => throw ApiException(404, '分类不存在'),
    );
    final name = row['categoryName'];
    _store.categories.removeWhere((e) => (e['id'] as int?) == id);
    for (final t in _store.teams) {
      if ((t['categoryId'] as int?) == id) {
        t['categoryId'] = null;
        t['categoryName'] = null;
      }
    }
    // 同步已删除分类名（兼容只存了 categoryName 的旧数据）
    for (final t in _store.teams) {
      if ((t['categoryName'] ?? '') == name) t['categoryName'] = null;
    }
    await _save();
  }

  @override
  Future<List<TeacherTeamLink>> teacherTeams(int teacherId) async {
    final teacher = _store.teachers.firstWhere(
      (e) => (e['id'] as int?) == teacherId,
      orElse: () => throw ApiException(404, '教师不存在'),
    );
    final username = teacher['username'] ?? '';
    final rows = _store.teacherTeams.where((e) =>
        (e['teacherId'] as int?) == teacherId ||
        (e['username'] ?? '') == username);
    return rows.map((e) => TeacherTeamLink.fromJson(e)).toList();
  }

  @override
  Future<BindTeamsResult> bindTeacherTeams(int teacherId, List<int> teamIds) async {
    final before = await teacherTeams(teacherId);
    final beforeIds = before.map((e) => e.teamId).toSet();
    final want = teamIds.toSet();
    _store.teacherTeams.removeWhere((e) =>
        (e['teacherId'] as int?) == teacherId ||
        (e['username'] ?? '') ==
            (_store.teachers
                .where((t) => (t['id'] as int?) == teacherId)
                .firstOrNull?['username'] ??
                ''));
    for (final tid in teamIds) {
      final team = _store.teams.firstWhere(
        (e) => (e['id'] as int?) == tid,
        orElse: () => throw ApiException(400, '社团不存在：$tid'),
      );
      _store.teacherTeams.add({
        'memberId': _store.nextId('teacherTeams'),
        'teacherId': teacherId,
        'teamId': tid,
        'teamName': team['teamName'] ?? '',
      });
    }
    await _save();
    return BindTeamsResult(
      bound: teamIds.length,
      added: want.difference(beforeIds).length,
      removed: beforeIds.difference(want).length,
    );
  }

  @override
  Future<List<PresidentInfo>> presidents({String? keyword, int? teamId}) async {
    var rows = _store.presidents.where((e) {
      if (keyword != null && keyword.isNotEmpty) {
        final k = keyword.toLowerCase();
        if (!((e['realName'] ?? '').toString().toLowerCase().contains(k) ||
            (e['phone'] ?? '').toString().contains(k))) return false;
      }
      if (teamId != null &&
          !(e['teamNames'] ?? '').toString().contains(
              _store.teams.where((t) => (t['id'] as int?) == teamId).firstOrNull?[
                      'teamName'] ??
                  '\u0000')) return false;
      return true;
    });
    return rows.map((e) => PresidentInfo.fromJson(e)).toList();
  }

  @override
  Future<void> createPresident(int teamId, int userId, String phone) async {
    _phoneCheck(phone);
    final roster = _store.roster.firstWhere(
      (e) => (e['userId'] as int?) == userId,
      orElse: () => throw ApiException(400, '花名册中找不到该学生'),
    );
    final team = _store.teams.firstWhere(
      (e) => (e['id'] as int?) == teamId,
      orElse: () => throw ApiException(400, '社团不存在'),
    );
    final memberId = _store.nextId('members');
    _store.members.add({
      'id': memberId,
      'teamId': teamId,
      'userId': userId,
      'nickName': roster['realName'],
      'role': 2,
      'status': 1,
      'joinTime': DateTime.now().toString().substring(0, 19),
    });
    _store.presidents.add({
      'memberId': memberId,
      'userId': userId,
      'realName': roster['realName'],
      'username': 'stu_${roster['id']}',
      'phone': phone,
      'className': roster['className'],
      'teamNames': team['teamName'],
      'createTime': DateTime.now().toString().substring(0, 19),
    });
    await _save();
  }

  @override
  Future<void> updatePresident(int memberId, {String? phone, int? teamId}) async {
    if (phone != null) _phoneCheck(phone);
    final p = _store.presidents.firstWhere(
      (e) => (e['memberId'] as int?) == memberId,
      orElse: () => throw ApiException(404, '社长不存在'),
    );
    if (phone != null) p['phone'] = phone;
    if (teamId != null) {
      final m = _store.members.firstWhere(
        (e) => (e['id'] as int?) == memberId,
        orElse: () => throw ApiException(404, '成员不存在'),
      );
      final team = _store.teams.firstWhere(
        (e) => (e['id'] as int?) == teamId,
        orElse: () => throw ApiException(400, '社团不存在'),
      );
      m['teamId'] = teamId;
      p['teamNames'] = team['teamName'];
    }
    await _save();
  }

  @override
  Future<void> removePresident(int memberId) async {
    final m = _store.members.firstWhere(
      (e) => (e['id'] as int?) == memberId,
      orElse: () => throw ApiException(404, '成员不存在'),
    );
    m['role'] = 0; // 免职保留普通成员身份
    _store.presidents.removeWhere((e) => (e['memberId'] as int?) == memberId);
    await _save();
  }

  @override
  Future<List<PresidentInfo>> myPresident() async {
    // 离线演示：返回种子中第一个社长
    return _store.presidents.take(1).map((e) => PresidentInfo.fromJson(e)).toList();
  }

  @override
  Future<void> updateMyPhone(String phone) async {
    _phoneCheck(phone);
    if (_store.presidents.isEmpty) throw ApiException(403, '当前账号不是社长');
    _store.presidents.first['phone'] = phone;
    await _save();
  }

  @override
  Future<List<ContactInfo>> contactForMe() async =>
      _store.contacts.map((e) => ContactInfo.fromJson(e)).toList();

  @override
  Future<List<ContactInfo>> contactAdmins() async =>
      _store.adminContacts.map((e) => ContactInfo.fromJson(e)).toList();

  @override
  Future<bool> teacherExists(String keyword) async => _store.teachers.any((e) =>
      (e['realName'] ?? '') == keyword || (e['username'] ?? '') == keyword);

  static void _phoneCheck(String phone) {
    if (!RegExp(r'^1\d{10}$').hasMatch(phone)) {
      throw ApiException(400, '手机号格式不正确');
    }
  }
}

// ==================== 3. 考勤与报表 ====================

abstract class AttendanceV110DataSource {
  /// 多社团场次：teamIds 为空 = 全部；status=live = 只看进行中
  Future<PageData<AttendanceSession>> sessions(SessionQuery query);
  Future<String> qrcodeUrl(int sessionId);
  Future<void> manualRecord(int recordId, int status);
  Future<void> markManual(int sessionId, int userId, int status);
}

class AttendanceV110ApiDataSource extends ApiDataSource
    implements AttendanceV110DataSource {
  AttendanceV110ApiDataSource(ApiClient api) : super(api);

  @override
  Future<PageData<AttendanceSession>> sessions(SessionQuery query) async {
    final data = await api.get('/api/attendance/sessions', query: query.toQuery());
    return PageData.fromJson(
      (data as Map).cast<String, dynamic>(),
      (e) => AttendanceSession.fromJson(e),
    );
  }

  @override
  Future<String> qrcodeUrl(int sessionId) async {
    final data = await api.get('/api/attendance/session/$sessionId/qrcode');
    return data.toString();
  }

  @override
  Future<void> manualRecord(int recordId, int status) =>
      api.put('/api/attendance/record/$recordId/manual', data: {'status': status});

  @override
  Future<void> markManual(int sessionId, int userId, int status) =>
      api.post('/api/attendance/session/$sessionId/manual',
          data: {'userId': userId, 'status': status});
}

class AttendanceV110MockDataSource implements AttendanceV110DataSource {
  AttendanceV110MockDataSource(this._store);
  final LocalStore _store;

  @override
  Future<PageData<AttendanceSession>> sessions(SessionQuery query) async {
    var rows = _store.sessions.where((s) {
      if (query.teamIds.isNotEmpty && !query.teamIds.contains(s['teamId'])) {
        return false;
      }
      if (query.status == 'live' && (s['status'] as int?) != 1) return false;
      return true;
    }).toList();
    final total = rows.length;
    final start = ((query.currentPage - 1) * query.pageSize).clamp(0, total);
    final end = (start + query.pageSize).clamp(0, total);
    rows = rows.sublist(start, end);
    return PageData(
      records: rows.map((e) => AttendanceSession.fromJson(e)).toList(),
      total: total,
      size: query.pageSize,
      current: query.currentPage,
      pages: total == 0 ? 1 : (total / query.pageSize).ceil(),
    );
  }

  @override
  Future<String> qrcodeUrl(int sessionId) async =>
      '离线模式-$sessionId';

  @override
  Future<void> manualRecord(int recordId, int status) async {
    final row = _store.records.firstWhere(
      (e) => (e['id'] as int?) == recordId,
      orElse: () => throw ApiException(404, '签到记录不存在'),
    );
    row['status'] = status;
    row['method'] = 'manual';
    row['checkinTime'] = DateTime.now().toString().substring(0, 19);
    await _store.persist();
  }

  @override
  Future<void> markManual(int sessionId, int userId, int status) async {
    final idx = _store.records.indexWhere((e) =>
        (e['sessionId'] as int?) == sessionId && (e['userId'] as int?) == userId);
    if (idx >= 0) {
      await manualRecord((_store.records[idx]['id'] as int?) ?? 0, status);
      return;
    }
    _store.records.add({
      'id': _store.nextId('records'),
      'sessionId': sessionId,
      'userId': userId,
      'status': status,
      'method': 'manual',
      'checkinTime': DateTime.now().toString().substring(0, 19),
    });
    await _store.persist();
  }
}

abstract class ReportV110DataSource {
  Future<List<SessionDetailRow>> sessionDetails({
    required int teamId,
    String? from,
    String? to,
  });
  Future<List<int>> exportSessionDetails({
    required int teamId,
    String? from,
    String? to,
  });
  Future<PersonProfile> personProfile(String keyword, {String? from, String? to});
  Future<List<AbsenceWarning>> absenceWarning(int teamId,
      {String? from, String? to, int minStreak = 3});
  Future<List<int>> exportReport(int id);
  Future<List<int>> batchExport(List<int> ids);
  Future<void> batchDelete(List<int> ids);
}

class ReportV110ApiDataSource extends ApiDataSource
    implements ReportV110DataSource {
  ReportV110ApiDataSource(ApiClient api) : super(api);

  Map<String, dynamic> _q(int teamId, String? from, String? to) => {
        'teamId': teamId,
        if (from != null) 'from': from,
        if (to != null) 'to': to,
      };

  @override
  Future<List<SessionDetailRow>> sessionDetails({
    required int teamId,
    String? from,
    String? to,
  }) async =>
      ((await api.get('/api/report/session-details',
              query: _q(teamId, from, to)) as List? ?? [])
          .map((e) =>
              SessionDetailRow.fromJson((e as Map).cast<String, dynamic>()))
          .toList());

  @override
  Future<List<int>> exportSessionDetails({
    required int teamId,
    String? from,
    String? to,
  }) =>
      api.download('/api/report/session-details/export',
          query: _q(teamId, from, to));

  @override
  Future<PersonProfile> personProfile(String keyword,
          {String? from, String? to}) async =>
      PersonProfile.fromJson((await api.get('/api/report/person-profile', query: {
            'keyword': keyword,
            if (from != null) 'from': from,
            if (to != null) 'to': to,
          }) as Map)
          .cast<String, dynamic>());

  @override
  Future<List<AbsenceWarning>> absenceWarning(int teamId,
          {String? from, String? to, int minStreak = 3}) async =>
      ((await api.get('/api/report/absence-warning', query: {
            ..._q(teamId, from, to),
            'minStreak': minStreak,
          }) as List? ?? [])
          .map((e) => AbsenceWarning.fromJson((e as Map).cast<String, dynamic>()))
          .toList());

  @override
  Future<List<int>> exportReport(int id) =>
      api.download('/api/report/$id/export');

  @override
  Future<List<int>> batchExport(List<int> ids) =>
      api.postBytes('/api/report/batch-export', data: {'ids': ids});

  @override
  Future<void> batchDelete(List<int> ids) =>
      api.post('/api/report/batch-delete', data: {'ids': ids});
}

class ReportV110MockDataSource implements ReportV110DataSource {
  ReportV110MockDataSource(this._store);
  final LocalStore _store;

  @override
  Future<List<SessionDetailRow>> sessionDetails({
    required int teamId,
    String? from,
    String? to,
  }) async =>
      _store.sessionDetailRows
          .where((e) => (e['teamId'] as int?) == null ||
              (e['teamId'] as int?) == teamId)
          .map((e) => SessionDetailRow.fromJson(e))
          .toList();

  @override
  Future<List<int>> exportSessionDetails({
    required int teamId,
    String? from,
    String? to,
  }) async {
    final rows = await sessionDetails(teamId: teamId, from: from, to: to);
    final buf = StringBuffer('场次编号,社团,场次,时间,班级,姓名,手机号,角色,状态码,状态,签到时间,方式\n');
    for (final r in rows) {
      buf.writeln([
        r.sessionNo ?? '', r.teamName ?? '', r.sessionName ?? '', r.startTime ?? '',
        r.className ?? '', r.realName, r.phone ?? '', r.role ?? '',
        '${r.status}', r.statusLabel, r.checkinTime ?? '', r.method ?? '',
      ].map(_csv).join(','));
    }
    return _bom(buf.toString());
  }

  @override
  Future<PersonProfile> personProfile(String keyword,
          {String? from, String? to}) async {
    final rows = _store.sessionDetailRows
        .where((e) => (e['realName'] ?? '').toString().contains(keyword))
        .map((e) => SessionDetailRow.fromJson(e))
        .toList();
    return PersonProfile(
      persons: rows
          .map((r) => (
                realName: r.realName,
                className: r.className,
                phone: r.phone
              ))
          .toSet()
          .toList(),
      records: rows,
      summary: {
        'shouldAttend': rows.length,
        'attended': rows.where((r) => r.status == 1).length,
        'absent': rows.where((r) => r.status == 4).length,
        'late': rows.where((r) => r.status == 2).length,
        'leave': rows.where((r) => r.status == 3).length,
      },
    );
  }

  @override
  Future<List<AbsenceWarning>> absenceWarning(int teamId,
          {String? from, String? to, int minStreak = 3}) async =>
      _store.absences
          .where((e) => ((e['streak'] as int?) ?? 0) >= minStreak)
          .map((e) => AbsenceWarning.fromJson(e))
          .toList();

  @override
  Future<List<int>> exportReport(int id) async {
    final row = _store.reports.firstWhere(
      (e) => (e['id'] as int?) == id,
      orElse: () => throw ApiException(404, '报表不存在'),
    );
    return _reportCsv([row]);
  }

  @override
  Future<List<int>> batchExport(List<int> ids) async {
    final rows = _store.reports
        .where((e) => ids.contains((e['id'] as int?) ?? 0))
        .toList();
    if (rows.isEmpty) throw ApiException(404, '选中的报表都不存在');
    return _reportCsv(rows);
  }

  List<int> _reportCsv(List<Map<String, dynamic>> rows) {
    final buf = StringBuffer('报表编号,社团,开始日期,结束日期,周期,生成时间\n');
    for (final r in rows) {
      buf.writeln([
        r['id'] ?? '', r['teamName'] ?? '', r['periodStart'] ?? '',
        r['periodEnd'] ?? '', r['periodType'] ?? '', r['createTime'] ?? '',
      ].map((e) => _csv(e.toString())).join(','));
    }
    return _bom(buf.toString());
  }

  @override
  Future<void> batchDelete(List<int> ids) async {
    _store.reports.removeWhere((r) => ids.contains((r['id'] as int?) ?? 0));
    await _store.persist();
  }

  static List<int> _bom(String text) => <int>[0xEF, 0xBB, 0xBF, ...utf8.encode(text)];
  static String _csv(String s) => '"${s.replaceAll('"', '""')}"';
}

// ==================== 4. 配置与体验 ====================

abstract class ConfigV110DataSource {
  Future<List<ConfigSchemaItem>> schema();
  Future<void> updateConfig(Map<String, dynamic> values);
  Future<void> runReportNow();
}

class ConfigV110ApiDataSource extends ApiDataSource
    implements ConfigV110DataSource {
  ConfigV110ApiDataSource(ApiClient api) : super(api);

  @override
  Future<List<ConfigSchemaItem>> schema() async {
    final data = await api.get('/api/config/schema');
    // v2.2.2 F-01：服务端返回 {groups:[{key,name,description,items:[...]}],unknown:[...],updatedAt}
    // 兼容旧版直接返回 List<ConfigSchemaItem> 的契约
    if (data is List) {
      return data
          .map((e) => ConfigSchemaItem.fromJson((e as Map).cast<String, dynamic>()))
          .toList();
    }
    if (data is Map) {
      final items = <ConfigSchemaItem>[];
      final groups = data['groups'] as List? ?? [];
      for (final g in groups) {
        if (g is! Map) continue;
        final group = g.cast<String, dynamic>();
        final groupName = (group['name'] ?? group['key'] ?? '其它').toString();
        final groupItems = group['items'] as List? ?? [];
        for (final e in groupItems) {
          if (e is! Map) continue;
          items.add(ConfigSchemaItem.fromJson({
            ...e.cast<String, dynamic>(),
            'group': groupName,
          }));
        }
      }
      // 库中已存在但目录未登记的老键也要给出编辑入口
      final unknown = data['unknown'] as List? ?? [];
      for (final e in unknown) {
        if (e is! Map) continue;
        final row = e.cast<String, dynamic>();
        final key = (row['key'] ?? '').toString();
        final remark = (row['remark'] ?? '').toString();
        items.add(ConfigSchemaItem(
          key: key,
          name: remark.isEmpty ? key : '$key · $remark',
          group: '其它',
          type: 'text',
          value: row['value'],
        ));
      }
      return items;
    }
    return <ConfigSchemaItem>[];
  }

  @override
  Future<void> updateConfig(Map<String, dynamic> values) =>
      api.put('/api/config', data: {'configs': values});

  @override
  Future<void> runReportNow() =>
      api.post('/api/config/report-schedule/run-now');
}

class ConfigV110MockDataSource implements ConfigV110DataSource {
  ConfigV110MockDataSource(this._store);
  final LocalStore _store;

  @override
  Future<List<ConfigSchemaItem>> schema() async =>
      _store.configSchema.map((e) => ConfigSchemaItem.fromJson(e)).toList();

  @override
  Future<void> updateConfig(Map<String, dynamic> values) async {
    values.forEach((key, value) => _store.configs[key] = value);
    for (final item in _store.configSchema) {
      if (values.containsKey(item['key'])) {
        item['value'] = values[item['key']];
        item['changed'] = true;
      }
    }
    await _store.persist();
  }

  @override
  Future<void> runReportNow() async {
    // 离线演示：生成一份当期报表
    final id = _store.nextId('reports');
    _store.reports.add({
      'id': id,
      'teamId': 1,
      'teamName': '程序设计社团',
      'periodStart': DateTime.now().toString().substring(0, 10),
      'periodEnd': DateTime.now().toString().substring(0, 10),
      'periodType': 'daily',
      'createTime': DateTime.now().toString().substring(0, 19),
      'items': [],
    });
    await _store.persist();
  }
}
