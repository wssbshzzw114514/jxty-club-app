// v1.10 页面：追平服务端 v1.9~v1.12.2 的新增能力
// 独立文件挂到 router，避免侵入 admin_pages.dart 1700+ 行既有实现。
import 'dart:typed_data';

import 'package:file_picker/file_picker.dart';
// Flutter 3.47 起弃用 material.dart 并建议改用独立包 material_ui；本项目未声明该依赖（非 SDK 内置），
// 保留 Flutter 内置 material.dart 以避免新增外部依赖与运行期/测试兼容风险。
// ignore: deprecated_member_use
import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';

import '../../core/api_client.dart';
import '../../data/models/models.dart';
import '../../data/repositories/repositories.dart';
import '../widgets/common.dart';

/// 统一错误提示（服务端 msg 已是中文）
void _toast(BuildContext context, Object error) {
  final msg = error is ApiException ? error.message : error.toString();
  ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text(msg)));
}

Future<void> _saveBytes(List<int> bytes, String defaultName) async {
  final location = await FilePicker.platform.saveFile(
    dialogTitle: '导出文件',
    fileName: defaultName,
    bytes: Uint8List.fromList(bytes),
  );
  if (location == null) return;
}

/// 轻量 Markdown 渲染：服务端 v1.9 起正文按 Markdown 原文保存。
/// 不引入新依赖，支持标题/加粗/列表/引用/代码块，输出纯文本样式。
Widget markdownBody(BuildContext context, String? content) {
  if (content == null || content.trim().isEmpty) {
    return const Text('暂无正文');
  }
  final lines = content.split('\n');
  final blocks = <Widget>[];
  var inCode = false;
  final codeBuf = StringBuffer();
  for (final line in lines) {
    if (line.trim().startsWith('```')) {
      if (inCode) {
        blocks.add(Container(
          width: double.infinity,
          padding: const EdgeInsets.all(12),
          color: Theme.of(context).colorScheme.surfaceContainerHighest,
          child: SelectableText(codeBuf.toString()),
        ));
        codeBuf.clear();
      }
      inCode = !inCode;
      continue;
    }
    if (inCode) {
      codeBuf.writeln(line);
      continue;
    }
    final t = line.trim();
    if (t.isEmpty) {
      blocks.add(const SizedBox(height: 8));
    } else if (t.startsWith('### ')) {
      blocks.add(Text(t.substring(4), style: Theme.of(context).textTheme.titleMedium));
    } else if (t.startsWith('## ')) {
      blocks.add(Text(t.substring(3), style: Theme.of(context).textTheme.titleLarge));
    } else if (t.startsWith('# ')) {
      blocks.add(Text(t.substring(2), style: Theme.of(context).textTheme.headlineSmall));
    } else if (t.startsWith('> ')) {
      blocks.add(Padding(
        padding: const EdgeInsets.only(left: 12),
        child: Text(t.substring(2),
            style: TextStyle(color: Theme.of(context).colorScheme.outline)),
      ));
    } else if (RegExp(r'^[-*] ').hasMatch(t)) {
      blocks.add(Row(crossAxisAlignment: CrossAxisAlignment.start, children: [
        const Text('• '),
        Expanded(child: Text(t.substring(2))),
      ]));
    } else if (RegExp(r'^\d+\. ').hasMatch(t)) {
      blocks.add(Padding(
        padding: const EdgeInsets.only(left: 8),
        child: Text(t),
      ));
    } else {
      blocks.add(Text(_stripInline(t)));
    }
  }
  return Column(crossAxisAlignment: CrossAxisAlignment.start, children: blocks);
}

String _stripInline(String s) => s
    .replaceAllMapped(RegExp(r'\*\*(.+?)\*\*'), (m) => m.group(1) ?? '')
    .replaceAllMapped(RegExp(r'\*(.+?)\*'), (m) => m.group(1) ?? '')
    .replaceAllMapped(RegExp(r'\[(.+?)\]\(.+?\)'), (m) => m.group(1) ?? '');

// ==================== 1. 花名册与毕业归档 ====================

/// 班级名单：年级切换、增删改、批量删除、导入、模板下载
class ClassListPage extends StatefulWidget {
  const ClassListPage({super.key});
  @override
  State<ClassListPage> createState() => _ClassListPageState();
}

class _ClassListPageState extends State<ClassListPage> {
  List<GradeInfo> _grades = [];
  List<ClassInfo> _classes = [];
  String? _grade;
  bool _loading = true;
  final Set<int> _selected = {};

  @override
  void initState() {
    super.initState();
    _load();
  }

  Future<void> _load() async {
    setState(() => _loading = true);
    try {
      final repo = Repos.rosterV110;
      _grades = await repo.grades(source: 'class');
      _grade ??= _grades.firstOrNull?.grade;
      _classes = await repo.classList(grade: _grade);
    } catch (e) {
      if (mounted) _toast(context, e);
    } finally {
      if (mounted) setState(() => _loading = false);
    }
  }

  Future<void> _add() async {
    final gradeCtrl = TextEditingController(text: _grade ?? '');
    final nameCtrl = TextEditingController();
    final ok = await showDialog<bool>(
      context: context,
      builder: (ctx) => AlertDialog(
        title: const Text('新增班级'),
        content: Column(mainAxisSize: MainAxisSize.min, children: [
          TextField(controller: gradeCtrl, decoration: const InputDecoration(labelText: '年级，如 25级')),
          TextField(controller: nameCtrl, decoration: const InputDecoration(labelText: '班级名称')),
        ]),
        actions: [
          TextButton(onPressed: () => Navigator.pop(ctx, false), child: const Text('取消')),
          FilledButton(onPressed: () => Navigator.pop(ctx, true), child: const Text('保存')),
        ],
      ),
    );
    if (ok != true) return;
    try {
      await Repos.rosterV110.createClass(gradeCtrl.text.trim(), nameCtrl.text.trim());
      await _load();
    } catch (e) {
      if (mounted) _toast(context, e);
    }
  }

  Future<void> _batchDelete() async {
    if (_selected.isEmpty) return;
    final withStudents = await showDialog<bool>(
      context: context,
      builder: (ctx) => AlertDialog(
        title: Text('删除 ${_selected.length} 个班级'),
        content: const Text('默认保护有学生的班级；勾选「连学生一起删除」将级联清除。'),
        actions: [
          TextButton(onPressed: () => Navigator.pop(ctx, null), child: const Text('取消')),
          TextButton(onPressed: () => Navigator.pop(ctx, false), child: const Text('仅删空班')),
          FilledButton(onPressed: () => Navigator.pop(ctx, true), child: const Text('连学生一起删除')),
        ],
      ),
    );
    if (withStudents == null) return;
    try {
      final r = await Repos.rosterV110.batchDeleteClasses(_selected.toList(),
          withStudents: withStudents);
      _selected.clear();
      await _load();
      if (mounted) {
        ScaffoldMessenger.of(context).showSnackBar(SnackBar(
          content: Text('删除 ${r.deleted} 个班级，跳过 ${r.skipped.length} 个，学生 ${r.students} 人'),
        ));
      }
    } catch (e) {
      if (mounted) _toast(context, e);
    }
  }

  Future<void> _import() async {
    final result = await FilePicker.platform.pickFiles(
      type: FileType.custom,
      allowedExtensions: ['xlsx', 'xls', 'csv'],
    );
    if (result == null || result.files.single.path == null) return;
    try {
      await Repos.rosterV110.importClasses(
          result.files.single.path!, result.files.single.name);
      await _load();
    } catch (e) {
      if (mounted) _toast(context, e);
    }
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(
        title: const Text('班级名单'),
        actions: [
          IconButton(onPressed: _import, icon: const Icon(Icons.upload_file), tooltip: '导入'),
          IconButton(
            onPressed: () async => _saveBytes(
                await Repos.rosterV110.exportClasses(grade: _grade), '班级名单.csv'),
            icon: const Icon(Icons.download),
            tooltip: '下载模板',
          ),
        ],
      ),
      body: _loading
          ? const LoadingView()
          : Column(children: [
              Padding(
                padding: const EdgeInsets.all(12),
                child: Row(children: [
                  Expanded(
                    child: DropdownButtonFormField<String>(
                      initialValue: _grade,
                      decoration: const InputDecoration(labelText: '年级', border: OutlineInputBorder()),
                      items: _grades.map((g) => DropdownMenuItem(
                        value: g.grade,
                        child: Text('${g.grade}（${g.classCount} 班 · ${g.studentCount} 人）'),
                      )).toList(),
                      onChanged: (v) => setState(() {
                        _grade = v;
                        _selected.clear();
                      }),
                    ),
                  ),
                  const SizedBox(width: 12),
                  FilledButton.tonal(onPressed: _load, child: const Text('刷新')),
                ]),
              ),
              if (_selected.isNotEmpty)
                Padding(
                  padding: const EdgeInsets.symmetric(horizontal: 12),
                  child: Row(children: [
                    Text('已选 ${_selected.length} 个班级'),
                    const Spacer(),
                    FilledButton.tonal(
                      onPressed: _batchDelete,
                      style: FilledButton.styleFrom(backgroundColor: Colors.red),
                      child: const Text('批量删除'),
                    ),
                  ]),
                ),
              Expanded(
                child: _classes.isEmpty
                    ? const ErrorView(message: '该年级暂无班级名单', icon: Icons.class_outlined)
                    : ListView.builder(
                        itemCount: _classes.length,
                        itemBuilder: (_, i) {
                          final c = _classes[i];
                          return CheckboxListTile(
                            value: _selected.contains(c.id),
                            onChanged: (v) => setState(() => v == true
                                ? _selected.add(c.id)
                                : _selected.remove(c.id)),
                            title: Text(c.name),
                            subtitle: Text('${c.grade} · ${c.studentCount} 人'),
                            secondary: IconButton(
                              icon: const Icon(Icons.edit_outlined),
                              onPressed: () async {
                                final nameCtrl = TextEditingController(text: c.name);
                                final ok = await showDialog<bool>(
                                  context: context,
                                  builder: (ctx) => AlertDialog(
                                    title: const Text('重命名班级'),
                                    content: TextField(controller: nameCtrl),
                                    actions: [
                                      TextButton(onPressed: () => Navigator.pop(ctx, false), child: const Text('取消')),
                                      FilledButton(onPressed: () => Navigator.pop(ctx, true), child: const Text('保存')),
                                    ],
                                  ),
                                );
                                if (ok == true) {
                                  try {
                                    await Repos.rosterV110.updateClass(c.id, name: nameCtrl.text.trim());
                                    await _load();
                                  } catch (e) {
                                    if (context.mounted) _toast(context, e);
                                  }
                                }
                              },
                            ),
                          );
                        },
                      ),
              ),
            ]),
      floatingActionButton: FloatingActionButton(
        onPressed: _add,
        child: const Icon(Icons.add),
      ),
    );
  }
}

/// 毕业归档：筛选、查询、导出、单条/批次恢复、彻底删除、批量归档
class GraduateArchivePage extends StatefulWidget {
  const GraduateArchivePage({super.key});
  @override
  State<GraduateArchivePage> createState() => _GraduateArchivePageState();
}

class _GraduateArchivePageState extends State<GraduateArchivePage> {
  List<GradeInfo> _grades = [];
  List<GraduateArchive> _rows = [];
  List<ArchiveBatch> _batches = [];
  String? _grade;
  final _keyword = TextEditingController();
  int _page = 1;
  bool _loading = true;

  @override
  void initState() {
    super.initState();
    _load();
  }

  Future<void> _load() async {
    setState(() => _loading = true);
    try {
      final repo = Repos.rosterV110;
      _grades = await repo.graduateGrades();
      _grade ??= _grades.firstOrNull?.grade;
      final p = await repo.graduateList(
        currentPage: _page,
        keyword: _keyword.text.trim(),
        semester: _grade,
      );
      _rows = p.records;
      _batches = await repo.graduateBatches();
    } catch (e) {
      if (mounted) _toast(context, e);
    } finally {
      if (mounted) setState(() => _loading = false);
    }
  }

  Future<void> _confirm(String title, String content, Future<void> Function() action) async {
    final ok = await showDialog<bool>(
      context: context,
      builder: (ctx) => AlertDialog(
        title: Text(title),
        content: Text(content),
        actions: [
          TextButton(onPressed: () => Navigator.pop(ctx, false), child: const Text('取消')),
          FilledButton(onPressed: () => Navigator.pop(ctx, true), child: const Text('确定')),
        ],
      ),
    );
    if (ok != true) return;
    try {
      await action();
      await _load();
    } catch (e) {
      if (mounted) _toast(context, e);
    }
  }

  Future<void> _batchArchive() async {
    // 从花名册勾选学生归档：用搜索框输入学生 ID（演示模式够用）
    final idsCtrl = TextEditingController();
    final reasonCtrl = TextEditingController();
    final ok = await showDialog<bool>(
      context: context,
      builder: (ctx) => AlertDialog(
        title: const Text('手动勾选归档'),
        content: Column(mainAxisSize: MainAxisSize.min, children: [
          TextField(controller: idsCtrl, decoration: const InputDecoration(labelText: '学生 ID，逗号分隔')),
          TextField(controller: reasonCtrl, decoration: const InputDecoration(labelText: '归档原因')),
        ]),
        actions: [
          TextButton(onPressed: () => Navigator.pop(ctx, false), child: const Text('取消')),
          FilledButton(onPressed: () => Navigator.pop(ctx, true), child: const Text('归档')),
        ],
      ),
    );
    if (ok != true) return;
    final ids = idsCtrl.text.split(',').map((e) => int.tryParse(e.trim())).whereType<int>().toList();
    if (ids.isEmpty) return;
    try {
      final r = await Repos.rosterV110.graduateBatch(ids, reason: reasonCtrl.text.trim());
      await _load();
      if (mounted) {
        ScaffoldMessenger.of(context).showSnackBar(
            SnackBar(content: Text('已归档 ${r.archived} 人，跳过 ${r.skipped} 人')));
      }
    } catch (e) {
      if (mounted) _toast(context, e);
    }
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(
        title: const Text('毕业归档'),
        actions: [
          IconButton(
            onPressed: () async => _saveBytes(
                await Repos.rosterV110.exportGraduates(semester: _grade), '毕业归档.csv'),
            icon: const Icon(Icons.download),
            tooltip: '导出',
          ),
        ],
      ),
      body: _loading
          ? const LoadingView()
          : Column(children: [
              Padding(
                padding: const EdgeInsets.all(12),
                child: Row(children: [
                  Expanded(
                    child: DropdownButtonFormField<String>(
                      initialValue: _grade,
                      isExpanded: true,
                      decoration: const InputDecoration(labelText: '年级', border: OutlineInputBorder()),
                      items: _grades.map((g) => DropdownMenuItem(
                        value: g.grade,
                        child: Text('${g.grade}（在册 ${g.rosterCount ?? 0} · 归档 ${g.archivedCount ?? 0}）'),
                      )).toList(),
                      onChanged: (v) => setState(() {
                        _grade = v;
                        _page = 1;
                      }),
                    ),
                  ),
                  const SizedBox(width: 8),
                  Expanded(
                    child: TextField(
                      controller: _keyword,
                      decoration: const InputDecoration(labelText: '姓名/班级', border: OutlineInputBorder()),
                      onSubmitted: (_) => _load(),
                    ),
                  ),
                  IconButton(onPressed: _load, icon: const Icon(Icons.search)),
                ]),
              ),
              if (_batches.isNotEmpty)
                SingleChildScrollView(
                  scrollDirection: Axis.horizontal,
                  padding: const EdgeInsets.symmetric(horizontal: 12),
                  child: Row(children: _batches.map((b) => Padding(
                    padding: const EdgeInsets.only(right: 8),
                    child: ActionChip(
                      label: Text('批次 ${b.batchId} · ${b.count} 人'),
                      onPressed: () => _confirm('整批恢复', '恢复该批次全部学生？', () =>
                          Repos.rosterV110.restoreBatch(b.batchId)),
                    ),
                  )).toList()),
                ),
              Expanded(
                child: _rows.isEmpty
                    ? const ErrorView(message: '暂无归档记录', icon: Icons.archive_outlined)
                    : ListView.builder(
                        itemCount: _rows.length,
                        itemBuilder: (_, i) {
                          final r = _rows[i];
                          return ListTile(
                            title: Text('${r.realName} · ${r.className}'),
                            subtitle: Text(
                                '${r.semester} · ${r.reason ?? ''} · ${r.archiveTime ?? ''}'),
                            trailing: PopupMenuButton<String>(
                              onSelected: (v) {
                                if (v == 'restore') {
                                  _confirm('恢复归档', '恢复到花名册并重建社团身份？',
                                      () => Repos.rosterV110.restoreGraduate(r.id));
                                } else {
                                  _confirm('彻底删除', '删除后不可恢复，确定继续？',
                                      () => Repos.rosterV110.purgeGraduate(r.id));
                                }
                              },
                              itemBuilder: (_) => const [
                                PopupMenuItem(value: 'restore', child: Text('恢复')),
                                PopupMenuItem(value: 'purge', child: Text('彻底删除')),
                              ],
                            ),
                          );
                        },
                      ),
              ),
              Row(mainAxisAlignment: MainAxisAlignment.center, children: [
                IconButton(
                  onPressed: _page > 1 ? () => setState(() { _page--; _load(); }) : null,
                  icon: const Icon(Icons.chevron_left),
                ),
                Text('第 $_page 页'),
                IconButton(
                  onPressed: () => setState(() { _page++; _load(); }),
                  icon: const Icon(Icons.chevron_right),
                ),
              ]),
            ]),
      floatingActionButton: FloatingActionButton(
        onPressed: _batchArchive,
        child: const Icon(Icons.group_remove),
      ),
    );
  }
}

// ==================== 2. 组织与人员 ====================

/// 分类管理：就地增删改，删除时服务端把 team.category_id 置空
class CategoryManagePage extends StatefulWidget {
  const CategoryManagePage({super.key});
  @override
  State<CategoryManagePage> createState() => _CategoryManagePageState();
}

class _CategoryManagePageState extends State<CategoryManagePage> {
  List<Category> _rows = [];
  bool _loading = true;

  @override
  void initState() {
    super.initState();
    _load();
  }

  Future<void> _load() async {
    setState(() => _loading = true);
    try {
      _rows = await Repos.orgV110.categories();
    } catch (e) {
      if (mounted) _toast(context, e);
    } finally {
      if (mounted) setState(() => _loading = false);
    }
  }

  Future<void> _edit(Category? row) async {
    final ctrl = TextEditingController(text: row?.categoryName ?? '');
    final ok = await showDialog<bool>(
      context: context,
      builder: (ctx) => AlertDialog(
        title: Text(row == null ? '新增分类' : '编辑分类'),
        content: TextField(controller: ctrl, decoration: const InputDecoration(labelText: '分类名称')),
        actions: [
          TextButton(onPressed: () => Navigator.pop(ctx, false), child: const Text('取消')),
          FilledButton(onPressed: () => Navigator.pop(ctx, true), child: const Text('保存')),
        ],
      ),
    );
    if (ok != true) return;
    try {
      if (row == null) {
        await Repos.orgV110.addCategory(ctrl.text.trim());
      } else {
        await Repos.orgV110.editCategory(row.id, ctrl.text.trim());
      }
      await _load();
    } catch (e) {
      if (mounted) _toast(context, e);
    }
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(title: const Text('社团分类管理')),
      body: _loading
          ? const LoadingView()
          : ListView.builder(
              itemCount: _rows.length,
              itemBuilder: (_, i) {
                final c = _rows[i];
                return ListTile(
                  title: Text(c.categoryName),
                  trailing: Row(mainAxisSize: MainAxisSize.min, children: [
                    IconButton(icon: const Icon(Icons.edit_outlined), onPressed: () => _edit(c)),
                    IconButton(
                      icon: const Icon(Icons.delete_outline),
                      onPressed: () async {
                        try {
                          await Repos.orgV110.deleteCategory(c.id);
                          await _load();
                        } catch (e) {
                          if (context.mounted) _toast(context, e);
                        }
                      },
                    ),
                  ]),
                );
              },
            ),
      floatingActionButton: FloatingActionButton(
        onPressed: () => _edit(null),
        child: const Icon(Icons.add),
      ),
    );
  }
}

/// 教师多社团绑定：回显 + 替换式提交（GET/PUT /api/teacher/{id}/teams）
class TeacherTeamsPage extends StatefulWidget {
  final int teacherId;
  final String teacherName;
  const TeacherTeamsPage({
    super.key,
    required this.teacherId,
    required this.teacherName,
  });
  @override
  State<TeacherTeamsPage> createState() => _TeacherTeamsPageState();
}

class _TeacherTeamsPageState extends State<TeacherTeamsPage> {
  List<Team> _all = [];
  final Set<int> _selected = {};
  bool _loading = true;

  @override
  void initState() {
    super.initState();
    _load();
  }

  Future<void> _load() async {
    setState(() => _loading = true);
    try {
      final bound = await Repos.orgV110.teacherTeams(widget.teacherId);
      _selected.addAll(bound.map((e) => e.teamId)); // ignore: unnecessary_cast
      final p = await Repos.club.teamList(currentPage: 1);
      _all = p.records;
    } catch (e) {
      if (mounted) _toast(context, e);
    } finally {
      if (mounted) setState(() => _loading = false);
    }
  }

  Future<void> _save() async {
    try {
      final r = await Repos.orgV110.bindTeacherTeams(
          widget.teacherId, _selected.toList());
      await _load();
      if (mounted) {
        ScaffoldMessenger.of(context).showSnackBar(SnackBar(
          content: Text('已绑定 ${r.bound} 个社团（新增 ${r.added}，解绑 ${r.removed}）'),
        ));
      }
    } catch (e) {
      if (mounted) _toast(context, e);
    }
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(
        title: Text('${widget.teacherName} · 绑定社团'),
        actions: [
          TextButton(onPressed: _save, child: const Text('保存')),
        ],
      ),
      body: _loading
          ? const LoadingView()
          : ListView.builder(
              itemCount: _all.length,
              itemBuilder: (_, i) {
                final t = _all[i];
                return CheckboxListTile(
                  title: Text(t.teamName),
                  subtitle: Text((t.advisor ?? '').isNotEmpty
                      ? '指导老师：${t.advisor}'
                      : ((t.studentLeader ?? '').isNotEmpty
                          ? '社长：${t.studentLeader}'
                          : '')),
                  value: _selected.contains(t.id),
                  onChanged: (v) => setState(() => v == true
                      ? _selected.add(t.id)
                      : _selected.remove(t.id)),
                );
              },
            ),
    );
  }
}

/// 社长管理
class PresidentManagePage extends StatefulWidget {
  const PresidentManagePage({super.key});
  @override
  State<PresidentManagePage> createState() => _PresidentManagePageState();
}

class _PresidentManagePageState extends State<PresidentManagePage> {
  List<PresidentInfo> _rows = [];
  bool _loading = true;
  final _keyword = TextEditingController();

  @override
  void initState() {
    super.initState();
    _load();
  }

  Future<void> _load() async {
    setState(() => _loading = true);
    try {
      _rows = await Repos.orgV110.presidents(keyword: _keyword.text.trim());
    } catch (e) {
      if (mounted) _toast(context, e);
    } finally {
      if (mounted) setState(() => _loading = false);
    }
  }

  Future<void> _edit(PresidentInfo? row) async {
    final rosterCtrl = TextEditingController();
    final phoneCtrl = TextEditingController(text: row?.phone ?? '');
    final teamCtrl = TextEditingController();
    final ok = await showDialog<bool>(
      context: context,
      builder: (ctx) => AlertDialog(
        title: Text(row == null ? '任命社长' : '管理社长'),
        content: Column(mainAxisSize: MainAxisSize.min, children: [
          if (row == null)
            TextField(controller: rosterCtrl, decoration: const InputDecoration(labelText: '花名册 userId')),
          TextField(controller: teamCtrl, decoration: const InputDecoration(labelText: '社团 ID')),
          TextField(controller: phoneCtrl, decoration: const InputDecoration(labelText: '手机号')),
        ]),
        actions: [
          TextButton(onPressed: () => Navigator.pop(ctx, false), child: const Text('取消')),
          FilledButton(onPressed: () => Navigator.pop(ctx, true), child: const Text('保存')),
        ],
      ),
    );
    if (ok != true) return;
    try {
      final teamId = int.tryParse(teamCtrl.text.trim());
      if (row == null) {
        final userId = int.tryParse(rosterCtrl.text.trim());
        if (teamId == null || userId == null) throw ApiException(400, 'userId 与社团 ID 必须是数字');
        await Repos.orgV110.createPresident(teamId, userId, phoneCtrl.text.trim());
      } else {
        await Repos.orgV110.updatePresident(row.memberId,
            phone: phoneCtrl.text.trim(), teamId: teamId);
      }
      await _load();
    } catch (e) {
      if (mounted) _toast(context, e);
    }
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(title: const Text('社长管理')),
      body: _loading
          ? const LoadingView()
          : Column(children: [
              Padding(
                padding: const EdgeInsets.all(12),
                child: TextField(
                  controller: _keyword,
                  decoration: const InputDecoration(
                      labelText: '按姓名或手机号搜索', border: OutlineInputBorder()),
                  onSubmitted: (_) => _load(),
                ),
              ),
              Expanded(
                child: _rows.isEmpty
                    ? const ErrorView(message: '暂无社长', icon: Icons.person_outline)
                    : ListView.builder(
                        itemCount: _rows.length,
                        itemBuilder: (_, i) {
                          final p = _rows[i];
                          return ListTile(
                            title: Text('${p.realName} · ${p.phone ?? '未填手机号'}'),
                            subtitle: Text('${p.className ?? ''} · ${p.teamNames ?? ''}'),
                            trailing: Row(mainAxisSize: MainAxisSize.min, children: [
                              IconButton(icon: const Icon(Icons.edit_outlined), onPressed: () => _edit(p)),
                              IconButton(
                                icon: const Icon(Icons.person_remove_outlined),
                                tooltip: '免职（保留成员身份）',
                                onPressed: () async {
                                  try {
                                    await Repos.orgV110.removePresident(p.memberId);
                                    await _load();
                                  } catch (e) {
                                    if (context.mounted) _toast(context, e);
                                  }
                                },
                              ),
                            ]),
                          );
                        },
                      ),
              ),
            ]),
      floatingActionButton: FloatingActionButton(
        onPressed: () => _edit(null),
        child: const Icon(Icons.add),
      ),
    );
  }
}

/// 联系方式：学生联系教师/社长，教师联系管理员
class ContactPage extends StatefulWidget {
  final bool adminMode;
  const ContactPage({super.key, this.adminMode = false});
  @override
  State<ContactPage> createState() => _ContactPageState();
}

class _ContactPageState extends State<ContactPage> {
  List<ContactInfo> _rows = [];
  bool _loading = true;

  @override
  void initState() {
    super.initState();
    _load();
  }

  Future<void> _load() async {
    setState(() => _loading = true);
    try {
      _rows = widget.adminMode
          ? await Repos.orgV110.contactAdmins()
          : await Repos.orgV110.contactForMe();
    } catch (e) {
      if (mounted) _toast(context, e);
    } finally {
      if (mounted) setState(() => _loading = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(title: Text(widget.adminMode ? '联系管理员' : '联系教师 / 社长')),
      body: _loading
          ? const LoadingView()
          : _rows.isEmpty
              ? const ErrorView(message: '暂无可联系的负责人', icon: Icons.contact_support_outlined)
              : ListView.builder(
                  itemCount: _rows.length,
                  itemBuilder: (_, i) {
                    final c = _rows[i];
                    return ListTile(
                      leading: const Icon(Icons.person_outline),
                      title: Text('${c.realName}（${c.role ?? '负责人'}）'),
                      subtitle: Text([c.teamName ?? '', c.phone ?? '未留手机号', c.tip ?? '']
                          .where((e) => e.isNotEmpty)
                          .join(' · ')),
                      trailing: c.phone != null
                          ? IconButton(
                              icon: const Icon(Icons.call_outlined),
                              onPressed: () {
                                ScaffoldMessenger.of(context).showSnackBar(
                                    SnackBar(content: Text('联系电话：${c.phone}')));
                              },
                            )
                          : null,
                    );
                  },
                ),
    );
  }
}

/// 社长自助改手机号
class MyPresidentPage extends StatefulWidget {
  const MyPresidentPage({super.key});
  @override
  State<MyPresidentPage> createState() => _MyPresidentPageState();
}

class _MyPresidentPageState extends State<MyPresidentPage> {
  List<PresidentInfo> _mine = [];
  bool _loading = true;

  @override
  void initState() {
    super.initState();
    _load();
  }

  Future<void> _load() async {
    setState(() => _loading = true);
    try {
      _mine = await Repos.orgV110.myPresident();
    } catch (e) {
      if (mounted) _toast(context, e);
    } finally {
      if (mounted) setState(() => _loading = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(title: const Text('我的社长信息')),
      body: _loading
          ? const LoadingView()
          : _mine.isEmpty
              ? const ErrorView(message: '你当前没有担任社长的社团', icon: Icons.badge_outlined)
              : ListView.builder(
                  itemCount: _mine.length,
                  itemBuilder: (_, i) {
                    final p = _mine[i];
                    return ListTile(
                      title: Text(p.teamNames ?? '社团'),
                      subtitle: Text('联系电话：${p.phone ?? '未填写'}'),
                      trailing: TextButton(
                        onPressed: () async {
                          final ctrl = TextEditingController(text: p.phone ?? '');
                          final ok = await showDialog<bool>(
                            context: context,
                            builder: (ctx) => AlertDialog(
                              title: const Text('修改手机号'),
                              content: TextField(controller: ctrl, decoration: const InputDecoration(labelText: '手机号')),
                              actions: [
                                TextButton(onPressed: () => Navigator.pop(ctx, false), child: const Text('取消')),
                                FilledButton(onPressed: () => Navigator.pop(ctx, true), child: const Text('保存')),
                              ],
                            ),
                          );
                          if (ok == true) {
                            try {
                              await Repos.orgV110.updateMyPhone(ctrl.text.trim());
                              await _load();
                            } catch (e) {
                              if (context.mounted) _toast(context, e);
                            }
                          }
                        },
                        child: const Text('修改'),
                      ),
                    );
                  },
                ),
    );
  }
}

// ==================== 3. 考勤与报表 ====================

/// 多社团场次：teamIds 多选 + status=live
class MultiSessionPage extends StatefulWidget {
  const MultiSessionPage({super.key});
  @override
  State<MultiSessionPage> createState() => _MultiSessionPageState();
}

class _MultiSessionPageState extends State<MultiSessionPage> {
  List<Team> _teams = [];
  List<AttendanceSession> _sessions = [];
  final Set<int> _selected = {};
  bool _liveOnly = true;
  bool _loading = true;

  @override
  void initState() {
    super.initState();
    _load();
  }

  Future<void> _load() async {
    setState(() => _loading = true);
    try {
      final p = await Repos.club.myManaged();
      _teams = p.map((m) => Team(id: m.teamId, teamName: m.teamName)).toList();
      final data = await Repos.attendanceV110.sessions(SessionQuery(
        teamIds: _selected.toList(),
        status: _liveOnly ? 'live' : null,
      ));
      _sessions = data.records;
    } catch (e) {
      if (mounted) _toast(context, e);
    } finally {
      if (mounted) setState(() => _loading = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(title: const Text('多社团考勤场次')),
      body: _loading
          ? const LoadingView()
          : Column(children: [
              SingleChildScrollView(
                scrollDirection: Axis.horizontal,
                padding: const EdgeInsets.all(12),
                child: Row(children: [
                  FilterChip(
                    label: const Text('全部社团'),
                    selected: _selected.isEmpty,
                    onSelected: (_) => setState(() {
                      _selected.clear();
                      _load();
                    }),
                  ),
                  const SizedBox(width: 8),
                  ..._teams.map((t) => Padding(
                    padding: const EdgeInsets.only(right: 8),
                    child: FilterChip(
                      label: Text(t.teamName),
                      selected: _selected.contains(t.id),
                      onSelected: (v) => setState(() {
                        v ? _selected.add(t.id) : _selected.remove(t.id);
                        _load();
                      }),
                    ),
                  )),
                  const SizedBox(width: 8),
                  FilterChip(
                    label: const Text('只看进行中'),
                    selected: _liveOnly,
                    onSelected: (v) => setState(() {
                      _liveOnly = v;
                      _load();
                    }),
                  ),
                ]),
              ),
              Expanded(
                child: _sessions.isEmpty
                    ? const ErrorView(message: '没有符合条件的场次', icon: Icons.event_busy_outlined)
                    : ListView.builder(
                        itemCount: _sessions.length,
                        itemBuilder: (_, i) {
                          final s = _sessions[i];
                          return ListTile(
                            leading: CircleAvatar(
                              backgroundColor: s.status == 1 ? Colors.green : Colors.grey,
                              child: Icon(s.status == 1 ? Icons.circle : Icons.circle_outlined,
                                  color: Colors.white, size: 16),
                            ),
                            title: Text('${s.teamName ?? ''} · ${s.title}'),
                            subtitle: Text('${s.startTime ?? ''} · 签到码 ${s.code}'),
                            trailing: const Icon(Icons.chevron_right),
                            onTap: () => context.push('/manager/session/${s.id}'),
                          );
                        },
                      ),
              ),
            ]),
    );
  }
}

/// 报表工具：逐人明细 / 个人档案 / 连续缺勤预警
class ReportToolsPage extends StatefulWidget {
  const ReportToolsPage({super.key});
  @override
  State<ReportToolsPage> createState() => _ReportToolsPageState();
}

class _ReportToolsPageState extends State<ReportToolsPage> {
  int _tab = 0;
  List<Team> _teams = [];
  int? _teamId;
  final _keyword = TextEditingController();
  final _minStreak = TextEditingController(text: '3');
  List<SessionDetailRow> _details = [];
  PersonProfile? _profile;
  List<AbsenceWarning> _warnings = [];
  bool _loading = false;

  @override
  void initState() {
    super.initState();
    _loadTeams();
  }

  Future<void> _loadTeams() async {
    try {
      final p = await Repos.club.myManaged();
      _teams = p.map((m) => Team(id: m.teamId, teamName: m.teamName)).toList();
      _teamId = _teams.firstOrNull?.id;
    } catch (e) {
      if (mounted) _toast(context, e);
    }
  }

  Future<void> _run() async {
    setState(() => _loading = true);
    try {
      final repo = Repos.reportV110;
      if (_tab == 0) {
        if (_teamId == null) throw ApiException(400, '请先选择社团');
        _details = await repo.sessionDetails(teamId: _teamId!);
      } else if (_tab == 1) {
        if (_keyword.text.trim().isEmpty) throw ApiException(400, '请输入姓名/手机号/班级');
        _profile = await repo.personProfile(_keyword.text.trim());
      } else {
        if (_teamId == null) throw ApiException(400, '请先选择社团');
        _warnings = await repo.absenceWarning(_teamId!,
            minStreak: int.tryParse(_minStreak.text.trim()) ?? 3);
      }
    } catch (e) {
      if (mounted) _toast(context, e);
    } finally {
      if (mounted) setState(() => _loading = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    // v2.2.2 F-07：TabBar 必须有 DefaultTabController，否则切页/构建直接崩溃
    return DefaultTabController(
      length: 3,
      child: Scaffold(
        appBar: AppBar(title: const Text('报表工具')),
        body: Column(children: [
        TabBar(
          tabs: const [
            Tab(text: '逐人明细'),
            Tab(text: '个人档案'),
            Tab(text: '缺勤预警'),
          ],
          onTap: (i) => setState(() => _tab = i),
        ),
        Padding(
          padding: const EdgeInsets.all(12),
          child: _tab == 1
              ? TextField(
                  controller: _keyword,
                  decoration: const InputDecoration(
                      labelText: '姓名 / 手机号 / 班级', border: OutlineInputBorder()),
                )
              : Row(children: [
                  Expanded(
                    child: DropdownButtonFormField<int>(
                      initialValue: _teamId,
                      decoration: const InputDecoration(labelText: '社团', border: OutlineInputBorder()),
                      items: _teams.map((t) => DropdownMenuItem(value: t.id, child: Text(t.teamName))).toList(),
                      onChanged: (v) => setState(() => _teamId = v),
                    ),
                  ),
                  if (_tab == 2) ...[
                    const SizedBox(width: 8),
                    SizedBox(
                      width: 80,
                      child: TextField(
                        controller: _minStreak,
                        decoration: const InputDecoration(labelText: '连续场次', border: OutlineInputBorder()),
                        keyboardType: TextInputType.number,
                      ),
                    ),
                  ],
                ]),
        ),
        Row(children: [
          FilledButton(onPressed: _run, child: const Text('查询')),
          const SizedBox(width: 12),
          if (_tab == 0 && _details.isNotEmpty)
            TextButton(
              onPressed: () async => _saveBytes(
                  await Repos.reportV110.exportSessionDetails(teamId: _teamId!),
                  '场次明细.csv'),
              child: const Text('导出 CSV'),
            ),
        ]),
        Expanded(
          child: _loading
              ? const LoadingView()
              : _tab == 0
                  ? (_details.isEmpty
                      ? const ErrorView(message: '暂无明细', icon: Icons.table_chart_outlined)
                      : ListView.builder(
                          itemCount: _details.length,
                          itemBuilder: (_, i) {
                            final r = _details[i];
                            return ListTile(
                              title: Text('${r.realName} · ${r.statusLabel}'),
                              subtitle: Text(
                                  '${r.className ?? ''} · ${r.sessionName ?? ''} · ${r.startTime ?? ''}'),
                            );
                          },
                        ))
                  : _tab == 1
                      ? (_profile == null
                          ? const ErrorView(message: '请查询个人考勤档案', icon: Icons.person_search_outlined)
                          : ListView(children: [
                              Padding(
                                padding: const EdgeInsets.all(16),
                                child: Text('汇总：${_profile!.summary}'),
                              ),
                              ..._profile!.records.map((r) => ListTile(
                                    title: Text('${r.sessionName ?? ''} · ${r.statusLabel}'),
                                    subtitle: Text(r.startTime ?? ''),
                                  )),
                            ]))
                      : (_warnings.isEmpty
                          ? const ErrorView(message: '暂无连续缺勤预警', icon: Icons.verified_outlined)
                          : ListView.builder(
                              itemCount: _warnings.length,
                              itemBuilder: (_, i) {
                                final w = _warnings[i];
                                return ListTile(
                                  leading: const Icon(Icons.warning_amber_outlined),
                                  title: Text('${w.realName} · 连续 ${w.streak} 场缺勤'),
                                  subtitle: Text('${w.className ?? ''} · ${w.phone ?? ''} · 共 ${w.totalSessions} 场'),
                                );
                              },
                            )),
        ),
      ]),
      ),
    );
  }
}

// ==================== 4. 配置与体验 ====================

/// 配置目录：按 schema 渲染控件
class ConfigSchemaPage extends StatefulWidget {
  const ConfigSchemaPage({super.key});
  @override
  State<ConfigSchemaPage> createState() => _ConfigSchemaPageState();
}

class _ConfigSchemaPageState extends State<ConfigSchemaPage> {
  List<ConfigSchemaItem> _items = [];
  final Map<String, dynamic> _values = {};
  /// v2.2.2 F-07：文本框 controller 持久化和释放，避免在 build() 内创建导致打字即重置
  final Map<String, TextEditingController> _controllers = {};
  bool _loading = true;
  bool _saving = false;

  @override
  void initState() {
    super.initState();
    _load();
  }

  @override
  void dispose() {
    for (final c in _controllers.values) {
      c.dispose();
    }
    _controllers.clear();
    super.dispose();
  }

  Future<void> _load() async {
    setState(() => _loading = true);
    try {
      _items = await Repos.configV110.schema();
      _values.clear();
      for (final c in _controllers.values) {
        c.dispose();
      }
      _controllers.clear();
      for (final i in _items) {
        _values[i.key] = i.value;
        _controllers[i.key] = TextEditingController(
            text: '${i.value ?? ''}');
      }
    } catch (e) {
      if (mounted) _toast(context, e);
    } finally {
      if (mounted) setState(() => _loading = false);
    }
  }

  Future<void> _save() async {
    if (_saving) return;
    setState(() => _saving = true);
    try {
      await Repos.configV110.updateConfig(_values);
      await _load();
      if (mounted) {
        ScaffoldMessenger.of(context).showSnackBar(
            const SnackBar(content: Text('配置已保存')));
      }
    } catch (e) {
      if (mounted) _toast(context, e);
    } finally {
      if (mounted) setState(() => _saving = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    final groups = <String, List<ConfigSchemaItem>>{};
    for (final i in _items) {
      groups.putIfAbsent(i.group, () => []).add(i);
    }
    return Scaffold(
      appBar: AppBar(
        title: const Text('系统配置'),
        actions: [
          TextButton(
            onPressed: _saving ? null : _save,
            child: Text(_saving ? '保存中...' : '保存'),
          ),
        ],
      ),
      body: _loading
          ? const LoadingView()
          : ListView(children: [
              ...groups.entries.expand((g) => [
                    Padding(
                      padding: const EdgeInsets.fromLTRB(16, 16, 16, 8),
                      child: Text(g.key,
                          style: Theme.of(context).textTheme.titleMedium),
                    ),
                    ...g.value.map((item) => Padding(
                      padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 4),
                      child: _field(item),
                    )),
                  ]),
              Padding(
                padding: const EdgeInsets.all(16),
                child: FilledButton.tonal(
                  onPressed: () async {
                    try {
                      await Repos.configV110.runReportNow();
                      if (context.mounted) {
                        ScaffoldMessenger.of(context).showSnackBar(
                            const SnackBar(content: Text('已按当前周期生成一次报表')));
                      }
                    } catch (e) {
                      if (context.mounted) _toast(context, e);
                    }
                  },
                  child: const Text('立即生成一次报表'),
                ),
              ),
            ]),
    );
  }

  Widget _field(ConfigSchemaItem item) {
    switch (item.type) {
      case 'switch':
        return SwitchListTile(
          title: Text(item.name),
          value: _values[item.key] == true ||
              _values[item.key]?.toString() == 'true',
          onChanged: (v) => setState(() => _values[item.key] = v),
        );
      case 'select':
        return DropdownButtonFormField<String>(
          initialValue: (_values[item.key] ?? item.value ?? '').toString(),
          decoration: InputDecoration(labelText: item.name, border: const OutlineInputBorder()),
          items: item.options
              .map((o) => DropdownMenuItem(value: o.value, child: Text(o.label)))
              .toList(),
          onChanged: (v) => setState(() => _values[item.key] = v),
        );
      case 'number':
        return TextField(
          decoration: InputDecoration(labelText: item.name, border: const OutlineInputBorder()),
          keyboardType: TextInputType.number,
          controller: _controllers[item.key],
          onChanged: (v) => _values[item.key] = int.tryParse(v) ?? 0,
        );
      case 'textarea':
        return TextField(
          decoration: InputDecoration(labelText: item.name, border: const OutlineInputBorder()),
          maxLines: 3,
          controller: _controllers[item.key],
          onChanged: (v) => _values[item.key] = v,
        );
      default:
        return TextField(
          decoration: InputDecoration(labelText: item.name, border: const OutlineInputBorder()),
          controller: _controllers[item.key],
          onChanged: (v) => _values[item.key] = v,
        );
    }
  }
}

/// 孤儿体检（管理员）
class OrphanCheckPage extends StatefulWidget {
  const OrphanCheckPage({super.key});
  @override
  State<OrphanCheckPage> createState() => _OrphanCheckPageState();
}

class _OrphanCheckPageState extends State<OrphanCheckPage> {
  OrphanCheckResult? _result;
  bool _loading = true;

  @override
  void initState() {
    super.initState();
    _load();
  }

  Future<void> _load() async {
    setState(() => _loading = true);
    try {
      _result = await Repos.rosterV110.orphanCheck();
    } catch (e) {
      if (mounted) _toast(context, e);
    } finally {
      if (mounted) setState(() => _loading = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    final r = _result;
    return Scaffold(
      appBar: AppBar(title: const Text('孤儿数据体检')),
      body: _loading
          ? const LoadingView()
          : r == null
              ? const ErrorView(message: '体检失败', icon: Icons.healing_outlined)
              : ListView(children: [
                  const Padding(
                    padding: EdgeInsets.all(16),
                    child: Text('比对花名册 ↔ 学生账号 ↔ 社团成员 ↔ 签到记录'),
                  ),
                  ListTile(title: Text('孤儿账号：${r.orphanAccounts}')),
                  ListTile(title: Text('孤儿成员：${r.orphanMembers}')),
                  ListTile(title: Text('孤儿签到：${r.orphanRecords}')),
                  ListTile(title: Text('孤儿班级：${r.orphanClasses}')),
                  Padding(
                    padding: const EdgeInsets.all(16),
                    child: FilledButton.tonal(
                      onPressed: r.hasOrphan
                          ? () async {
                              try {
                                final p = await Repos.rosterV110.orphanPurge();
                                await _load();
                                if (context.mounted) {
                                  ScaffoldMessenger.of(context).showSnackBar(SnackBar(
                                    content: Text('已清理账号 ${p.accounts}、成员 ${p.members}、签到 ${p.records}、班级 ${p.classes}'),
                                  ));
                                }
                              } catch (e) {
                                if (context.mounted) _toast(context, e);
                              }
                            }
                          : null,
                      child: const Text('一键清理孤儿'),
                    ),
                  ),
                  const Padding(
                    padding: EdgeInsets.symmetric(horizontal: 16),
                    child: Text('说明：只清孤儿，在册学生不受影响。',
                        style: TextStyle(fontSize: 12)),
                  ),
                ]),
    );
  }
}
