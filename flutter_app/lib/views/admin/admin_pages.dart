// 管理员端：工作台 / 教师管理 / 花名册 / 更多（配置、报表周期、审批、报表总览）
import 'dart:io';

import 'package:file_picker/file_picker.dart';
// Flutter 3.47 起弃用 material.dart 并建议改用独立包 material_ui；本项目未声明该依赖（非 SDK 内置），
// 保留 Flutter 内置 material.dart 以避免新增外部依赖与运行期/测试兼容风险。
// ignore: deprecated_member_use
import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';
import 'package:path_provider/path_provider.dart';
import 'package:provider/provider.dart';
import 'package:share_plus/share_plus.dart';

import '../../core/session.dart';
import '../../data/models/models.dart';
import '../../data/repositories/repositories.dart';
import '../../viewmodels/auth_view_model.dart';
import '../../viewmodels/manager_admin_viewmodels.dart';
import '../widgets/brand_scaffold.dart';
import '../widgets/common.dart';
import '../widgets/confirm_danger.dart';

/// 工作台：总览统计 + 待审批社团
class AdminWorkbenchTab extends StatefulWidget {
  const AdminWorkbenchTab({super.key});

  @override
  State<AdminWorkbenchTab> createState() => _AdminWorkbenchTabState();
}

class _AdminWorkbenchTabState extends State<AdminWorkbenchTab> {
  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addPostFrameCallback((_) {
      context.read<AdminHomeViewModel>().load();
    });
  }

  @override
  Widget build(BuildContext context) {
    final vm = context.watch<AdminHomeViewModel>();
    final s = vm.stats;
    return BrandScaffold(
      title: '工作台',
      subtitle: '社团管理总览 · 数据与服务入口',
      body: RefreshIndicator(
        onRefresh: vm.load,
        child: ListView(padding: const EdgeInsets.all(12), children: [
          GridView.count(
            crossAxisCount: 2,
            shrinkWrap: true,
            physics: const NeverScrollableScrollPhysics(),
            mainAxisSpacing: 10,
            crossAxisSpacing: 10,
            childAspectRatio: 1.8,
            children: [
              _statCard(context, '社团总数', s?.teamCount ?? 0, Icons.groups_outlined),
              _statCard(context, '成员总数', s?.memberCount ?? 0, Icons.people_outline),
              _statCard(context, '活动总数', s?.activityCount ?? 0, Icons.event_available_outlined),
              _statCard(context, '公告总数', s?.noticeCount ?? 0, Icons.campaign_outlined),
              _statCard(context, '教师人数', s?.teacherCount ?? 0, Icons.badge_outlined),
              _statCard(context, '学生人数', s?.studentCount ?? 0, Icons.school_outlined),
            ],
          ),
          const SizedBox(height: 16),
          // 审批入口归「社团管理」模块，无权限则不展示（契约 §5.2）
          if (Session.hasPermission('team')) ...[
            Row(children: [
              Text('社团成立审批', style: Theme.of(context).textTheme.titleMedium),
              const Spacer(),
              TextButton(
                  onPressed: () => context.push('/admin/applies'),
                  child: const Text('全部')),
            ]),
            if (vm.loading)
              const Padding(
                  padding: EdgeInsets.all(24), child: LoadingView())
            else if (vm.applies.where((a) => a.status == 0).isEmpty)
              const Padding(
                padding: EdgeInsets.all(16),
                child: Text('暂无待审批申请'),
              )
            else
              ...vm.applies
                  .where((a) => a.status == 0)
                  .take(3)
                  .map((a) => Card(
                        child: ListTile(
                          title: Text(a.teamName),
                          subtitle: Text(a.reason ?? ''),
                          trailing:
                              Row(mainAxisSize: MainAxisSize.min, children: [
                            TextButton(
                                onPressed: () async {
                                  await vm.reject(a.id);
                                  if (context.mounted) showTip(context, '已驳回');
                                },
                                child: const Text('驳回')),
                            FilledButton(
                                onPressed: () async {
                                  await vm.approve(a.id);
                                  if (context.mounted) showTip(context, '审批已通过，请到「社团管理」手动新建社团');
                                },
                                child: const Text('通过')),
                          ]),
                        ),
                      )),
          ],
        ]),
      ),
    );
  }

  Widget _statCard(
          BuildContext context, String label, int value, IconData icon) =>
      Card(
        child: Padding(
          // v2.1.1：收紧内边距，避免小屏 13px 底部溢出
          padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 8),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            mainAxisAlignment: MainAxisAlignment.center,
            mainAxisSize: MainAxisSize.min,
            children: [
              Icon(icon,
                  size: 18, color: Theme.of(context).colorScheme.primary),
              const SizedBox(height: 2),
              Text('$value',
                  style: Theme.of(context).textTheme.titleLarge),
              const SizedBox(height: 1),
              Text(label,
                  style: Theme.of(context).textTheme.bodySmall,
                  overflow: TextOverflow.ellipsis),
            ],
          ),
        ),
      );
}

/// 社团管理 Tab（管理员）：列出全部社团，支持批量增删与重命名（v1.4）
class AdminTeamsTab extends StatefulWidget {
  const AdminTeamsTab({super.key});

  @override
  State<AdminTeamsTab> createState() => _AdminTeamsTabState();
}

class _AdminTeamsTabState extends State<AdminTeamsTab> {
  List<Team> _teams = [];
  bool _loading = true;
  bool _selectMode = false;
  final Set<int> _selected = {};

  @override
  void initState() {
    super.initState();
    _load();
  }

  Future<void> _load() async {
    setState(() => _loading = true);
    try {
      final page = await Repos.club.teamList(currentPage: 1);
      _teams = page.records;
    } catch (_) {
      _teams = [];
    }
    if (mounted) setState(() => _loading = false);
    // 通知花名册等常驻分支刷新社团下拉
    clubCatalogVersion.value++;
  }

  Future<void> _batchCreate() async {
    final ctrl = TextEditingController();
    final ok = await showDialog<bool>(
      context: context,
      builder: (ctx) => AlertDialog(
        title: const Text('批量新增社团'),
        content: TextField(
          controller: ctrl,
          maxLines: 6,
          decoration: const InputDecoration(
            labelText: '社团名称（一行一个）',
            alignLabelWithHint: true,
          ),
        ),
        actions: [
          TextButton(
              onPressed: () => Navigator.pop(ctx, false),
              child: const Text('取消')),
          FilledButton(
              onPressed: () => Navigator.pop(ctx, true),
              child: const Text('创建')),
        ],
      ),
    );
    if (ok == true && mounted) {
      final names = ctrl.text
          .split(RegExp(r'[\n,，]'))
          .map((e) => e.trim())
          .where((e) => e.isNotEmpty)
          .toList();
      if (names.isEmpty) return;
      try {
        await Repos.club.batchCreateTeams(names);
        if (mounted) {
          showTip(context, '已创建 ${names.length} 个社团');
          _load();
        }
      } catch (e) {
        if (mounted) showTip(context, e.toString(), error: true);
      }
    }
  }

  /// v1.8（需求 1）：删除社团要二次确认 —— 输入「删除 N 个社团」+ 校验当前密码
  Future<void> _batchDelete() async {
    if (_selected.isEmpty) return;
    final count = _selected.length;
    final ok = await confirmDanger(
      context,
      title: '批量删除社团',
      message: '即将删除选中的 $count 个社团，成员关系会一并清理并归档。'
          '删除后可在「已删除社团」中找回。',
      requireText: '删除$count个社团',
      confirmLabel: '确认删除',
      action: () async {
        await Repos.club.batchDeleteTeams(_selected.toList());
      },
    );
    if (ok && mounted) {
      setState(() {
        _selected.clear();
        _selectMode = false;
      });
      showTip(context, '已删除 $count 个社团，可在「已删除社团」中找回');
      _load();
    }
  }

  /// v1.8（需求 1）：删除单个社团，同样二次确认
  Future<void> _deleteOne(Team t) async {
    final ok = await confirmDanger(
      context,
      title: '删除社团',
      message: '即将删除社团「${t.teamName}」，成员关系会一并清理并归档。'
          '删除后可在「已删除社团」中找回。',
      requireText: t.teamName,
      confirmLabel: '确认删除',
      action: () async {
        await Repos.club.batchDeleteTeams([t.id]);
      },
    );
    if (ok && mounted) {
      showTip(context, '已删除「${t.teamName}」，可在「已删除社团」中找回');
      _load();
    }
  }

  /// v1.8（需求 1）：已删除社团列表，可恢复
  Future<void> _showArchived() async {
    try {
      final list = await Repos.club.archivedTeams();
      if (!mounted) return;
      if (list.isEmpty) {
        showTip(context, '暂无已删除的社团');
        return;
      }
      await showModalBottomSheet(
        context: context,
        showDragHandle: true,
        builder: (ctx) => SafeArea(
          child: ListView(
            shrinkWrap: true,
            children: [
              const Padding(
                padding: EdgeInsets.fromLTRB(16, 0, 16, 8),
                child: Text('已删除社团（点击恢复）',
                    style: TextStyle(fontSize: 16, fontWeight: FontWeight.bold)),
              ),
              for (final a in list)
                ListTile(
                  leading: const Icon(Icons.restore_from_trash_outlined),
                  title: Text(a.teamName),
                  subtitle: Text(
                      '原ID ${a.teamId}'
                      '${a.leader == null || a.leader!.isEmpty ? '' : ' · 负责人 ${a.leader}'}'
                      '${a.deletedByName == null || a.deletedByName!.isEmpty ? '' : ' · 由 ${a.deletedByName} 删除'}'),
                  trailing: TextButton(
                    onPressed: () async {
                      try {
                        await Repos.club.restoreTeam(a.id);
                        if (!ctx.mounted) return;
                        Navigator.pop(ctx);
                        if (!mounted) return;
                        showTip(context, '已恢复「${a.teamName}」');
                        _load();
                      } catch (e) {
                        if (!ctx.mounted) return;
                        showTip(ctx, e.toString(), error: true);
                      }
                    },
                    child: const Text('恢复'),
                  ),
                ),
            ],
          ),
        ),
      );
    } catch (e) {
      if (mounted) showTip(context, e.toString(), error: true);
    }
  }

  Future<void> _rename(Team t) async {
    final ctrl = TextEditingController(text: t.teamName);
    final ok = await showDialog<bool>(
      context: context,
      builder: (ctx) => AlertDialog(
        title: const Text('重命名社团'),
        content: TextField(
            controller: ctrl,
            decoration: const InputDecoration(labelText: '社团名称')),
        actions: [
          TextButton(
              onPressed: () => Navigator.pop(ctx, false),
              child: const Text('取消')),
          FilledButton(
              onPressed: () => Navigator.pop(ctx, true),
              child: const Text('保存')),
        ],
      ),
    );
    if (ok == true && ctrl.text.trim().isNotEmpty && mounted) {
      try {
        await Repos.club.updateTeam(t.id, ctrl.text.trim());
        if (mounted) {
          showTip(context, '已保存');
          _load();
        }
      } catch (e) {
        if (mounted) showTip(context, e.toString(), error: true);
      }
    }
  }

  @override
  Widget build(BuildContext context) {
    return BrandScaffold(
      title: _selectMode ? '已选 ${_selected.length} 个' : '社团管理',
      subtitle: '社团台账 · 批量新增与归档恢复',
      actions: [
        if (_selectMode)
          IconButton(
            icon: const Icon(Icons.delete_outline),
            onPressed: _selected.isEmpty ? null : _batchDelete,
          ),
        IconButton(
          icon: const Icon(Icons.restore_from_trash_outlined),
          tooltip: '已删除社团',
          onPressed: _showArchived,
        ),
        TextButton(
          onPressed: () => setState(() {
            _selectMode = !_selectMode;
            _selected.clear();
          }),
          child: Text(_selectMode ? '取消' : '多选'),
        ),
      ],
      floatingActionButton: _selectMode
          ? null
          : FloatingActionButton.extended(
              onPressed: _batchCreate,
              icon: const Icon(Icons.add),
              label: const Text('批量新增'),
            ),
      body: _loading
          ? const LoadingView()
          : _teams.isEmpty
              ? const ErrorView(message: '暂无社团', icon: Icons.groups_outlined)
              : RefreshIndicator(
                  onRefresh: _load,
                  child: ListView.builder(
                    itemCount: _teams.length,
                    itemBuilder: (_, i) {
                      final t = _teams[i];
                      final checked = _selected.contains(t.id);
                      return ListTile(
                        leading: _selectMode
                            ? Checkbox(
                                value: checked,
                                onChanged: (v) => setState(() {
                                  if (v == true) {
                                    _selected.add(t.id);
                                  } else {
                                    _selected.remove(t.id);
                                  }
                                }),
                              )
                            : const Icon(Icons.groups_outlined),
                        title: Text(t.teamName),
                        subtitle: Text(
                            '${t.categoryName ?? '未分类'} · ${t.memberCount} 人'),
                        trailing: _selectMode
                            ? null
                            : PopupMenuButton<String>(
                                onSelected: (v) {
                                  if (v == 'open') context.go('/admin/more');
                                  if (v == 'rename') _rename(t);
                                  if (v == 'delete') _deleteOne(t);
                                  if (v == 'manage') {
                                    // ManagerViewModel 在 main.dart 全局注册，
                                    // 管理员无需加入社团即可直管该社团
                                    context.read<ManagerViewModel>().selectTeam(t);
                                    context.push('/manager/members');
                                  }
                                },
                                itemBuilder: (_) => const [
                                  PopupMenuItem(
                                      value: 'manage', child: Text('管理该社团')),
                                  PopupMenuItem(value: 'rename', child: Text('重命名')),
                                  PopupMenuItem(
                                      value: 'delete', child: Text('删除该社团')),
                                ],
                              ),
                        onTap: _selectMode
                            ? () => setState(() {
                                  if (checked) {
                                    _selected.remove(t.id);
                                  } else {
                                    _selected.add(t.id);
                                  }
                                })
                            : () => context.push('/club/${t.id}'),
                      );
                    },
                  ),
                ),
    );
  }
}

/// 教师管理（§2.3）
class TeacherManagePage extends StatefulWidget {
  const TeacherManagePage({super.key});

  @override
  State<TeacherManagePage> createState() => _TeacherManagePageState();
}

class _TeacherManagePageState extends State<TeacherManagePage> {
  final Set<int> _selected = {};
  bool _selectMode = false;

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addPostFrameCallback((_) {
      context.read<TeacherViewModel>().load();
    });
  }

  Future<void> _create() async {
    final userCtrl = TextEditingController();
    final pwdCtrl = TextEditingController();
    final nameCtrl = TextEditingController();
    final phoneCtrl = TextEditingController();
    final ok = await showDialog<bool>(
      context: context,
      builder: (ctx) => AlertDialog(
        title: const Text('创建教师账号'),
        content: Column(mainAxisSize: MainAxisSize.min, children: [
          TextField(
              controller: userCtrl,
              decoration: const InputDecoration(labelText: '登录账号')),
          TextField(
              controller: pwdCtrl,
              obscureText: true,
              decoration: const InputDecoration(labelText: '初始密码')),
          TextField(
              controller: nameCtrl,
              decoration: const InputDecoration(labelText: '姓名')),
          TextField(
              controller: phoneCtrl,
              keyboardType: TextInputType.phone,
              decoration: const InputDecoration(labelText: '手机号')),
        ]),
        actions: [
          TextButton(
              onPressed: () => Navigator.pop(ctx, false),
              child: const Text('取消')),
          FilledButton(
              onPressed: () => Navigator.pop(ctx, true),
              child: const Text('创建')),
        ],
      ),
    );
    if (ok == true && mounted) {
      final vm = context.read<TeacherViewModel>();
      final err = await vm.create(userCtrl.text.trim(), pwdCtrl.text.trim(),
          nameCtrl.text.trim(), phoneCtrl.text.trim());
      if (mounted) showTip(context, err ?? '创建成功', error: err != null);
    }
  }

  Future<void> _edit(Teacher t) async {
    final nameCtrl = TextEditingController(text: t.realName);
    final phoneCtrl = TextEditingController(text: t.phone ?? '');
    final pwdCtrl = TextEditingController();
    final ok = await showDialog<bool>(
      context: context,
      builder: (ctx) => AlertDialog(
        title: Text('编辑教师 · ${t.username}'),
        content: Column(mainAxisSize: MainAxisSize.min, children: [
          TextField(
              controller: nameCtrl,
              decoration: const InputDecoration(labelText: '姓名')),
          TextField(
              controller: phoneCtrl,
              keyboardType: TextInputType.phone,
              decoration: const InputDecoration(labelText: '手机号')),
          TextField(
              controller: pwdCtrl,
              obscureText: true,
              decoration: const InputDecoration(
                  labelText: '重置密码（留空不修改）')),
        ]),
        actions: [
          TextButton(
              onPressed: () => Navigator.pop(ctx, false),
              child: const Text('取消')),
          FilledButton(
              onPressed: () => Navigator.pop(ctx, true),
              child: const Text('保存')),
        ],
      ),
    );
    if (ok == true && mounted) {
      final vm = context.read<TeacherViewModel>();
      final err = await vm.update(
        t.id,
        realName: nameCtrl.text.trim(),
        phone: phoneCtrl.text.trim(),
        password: pwdCtrl.text.trim().isEmpty ? null : pwdCtrl.text.trim(),
      );
      if (mounted) showTip(context, err ?? '已保存', error: err != null);
    }
  }

  Future<void> _delete(Teacher t) async {
    // BUG-04：删除教师与删除社团采用同一档防护（输入姓名 + 密码）
    final ok = await confirmDanger(
      context,
      title: '删除教师',
      message: '即将删除「${t.realName}」，该账号将无法登录，关联的社团指导关系也会解除。',
      requireText: t.realName,
      confirmLabel: '校验密码并删除',
    );
    if (ok && mounted) {
      final vm = context.read<TeacherViewModel>();
      final err = await vm.remove(t.id);
      if (mounted) showTip(context, err ?? '已删除', error: err != null);
    }
  }

  Future<void> _deleteSelected() async {
    if (_selected.isEmpty) return;
    final ok = await confirmDanger(
      context,
      title: '批量删除教师',
      message: '即将删除选中的 ${_selected.length} 位教师，账号将无法登录。',
      requireText: '删除${_selected.length}位教师',
      confirmLabel: '校验密码并删除',
    );
    if (ok && mounted) {
      final vm = context.read<TeacherViewModel>();
      final err = await vm.batchRemove(_selected.toList());
      if (mounted) {
        setState(() {
          _selected.clear();
          _selectMode = false;
        });
        showTip(context, err ?? '已删除', error: err != null);
      }
    }
  }

  @override
  Widget build(BuildContext context) {
    final vm = context.watch<TeacherViewModel>();
    return BrandScaffold(
      title: _selectMode ? '已选 ${_selected.length} 位' : '教师管理',
      subtitle: '教师账号 · 社团指导与绑定',
      actions: [
        if (_selectMode)
          IconButton(
            icon: const Icon(Icons.delete_outline),
            tooltip: '批量删除',
            onPressed: _selected.isEmpty ? null : _deleteSelected,
          ),
        TextButton(
          onPressed: () => setState(() {
            _selectMode = !_selectMode;
            _selected.clear();
          }),
          child: Text(_selectMode ? '取消' : '多选'),
        ),
      ],
      floatingActionButton: _selectMode
          ? null
          : FloatingActionButton(
              onPressed: _create,
              child: const Icon(Icons.person_add_alt),
            ),
      body: vm.loading
          ? const LoadingView()
          : vm.error != null && vm.teachers.isEmpty
              ? ErrorView(message: vm.error!, onRetry: vm.load)
              : RefreshIndicator(
                  onRefresh: vm.load,
                  child: ListView.builder(
                    itemCount: vm.teachers.length,
                    itemBuilder: (_, i) {
                      final t = vm.teachers[i];
                      final checked = _selected.contains(t.id);
                      return ListTile(
                        leading: _selectMode
                            ? Checkbox(
                                value: checked,
                                onChanged: (v) => setState(() {
                                  if (v == true) {
                                    _selected.add(t.id);
                                  } else {
                                    _selected.remove(t.id);
                                  }
                                }),
                              )
                            : CircleAvatar(
                                child: Text(t.realName.characters.first)),
                        title: Text(t.realName),
                        subtitle: Text('${t.username} · ${t.phone ?? '-'}'),
                        trailing: _selectMode
                            ? null
                            : PopupMenuButton<String>(
                                onSelected: (v) {
                                  if (v == 'edit') _edit(t);
                                  if (v == 'delete') _delete(t);
                                  if (v == 'teams') {
                                    context.push(
                                      '/admin/teacher-teams/${t.id}?name=${Uri.encodeComponent(t.realName)}');
                                  }
                                },
                                itemBuilder: (_) => const [
                                  PopupMenuItem(value: 'teams', child: Text('绑定社团')),
                                  PopupMenuItem(value: 'edit', child: Text('编辑信息')),
                                  PopupMenuItem(value: 'delete', child: Text('删除')),
                                ],
                              ),
                        onTap: _selectMode
                            ? () => setState(() {
                                  if (checked) {
                                    _selected.remove(t.id);
                                  } else {
                                    _selected.add(t.id);
                                  }
                                })
                            : null,
                      );
                    },
                  ),
                ),
    );
  }
}

/// 花名册（§2.2）：班级/学生列表、导入、补录、停用/启用
class RosterPage extends StatefulWidget {
  const RosterPage({super.key});

  @override
  State<RosterPage> createState() => _RosterPageState();
}

class _RosterPageState extends State<RosterPage> {
  bool _selectMode = false;
  final Set<int> _selected = {};
  List<Team> _teams = [];

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addPostFrameCallback((_) {
      context.read<RosterViewModel>().init();
    });
    _loadTeams();
    // 切 Tab 或删除社团后实时刷新社团下拉，不再需要退出重登
    clubCatalogVersion.addListener(_onCatalogChanged);
  }

  @override
  void dispose() {
    clubCatalogVersion.removeListener(_onCatalogChanged);
    super.dispose();
  }

  void _onCatalogChanged() => _loadTeams();

  Future<void> _loadTeams() async {
    try {
      final page = await Repos.club.teamList(currentPage: 1);
      if (!mounted) return;
      setState(() => _teams = page.records);
      final vm = context.read<RosterViewModel>();
      if (vm.selectedTeamId != null &&
          !_teams.any((t) => t.id == vm.selectedTeamId)) {
        vm.selectTeam(null);
      }
    } catch (_) {
      // 社团下拉加载失败不影响花名册主流程
    }
  }

  void _toggleSelect(int id) {
    setState(() {
      if (_selected.contains(id)) {
        _selected.remove(id);
      } else {
        _selected.add(id);
      }
    });
  }

  Future<void> _batchDelete() async {
    final ok = await showDialog<bool>(
      context: context,
      builder: (ctx) => AlertDialog(
        title: const Text('批量删除学生'),
        content: Text('确定删除选中的 ${_selected.length} 名学生吗？删除后他们无法再核验登录。'),
        actions: [
          TextButton(
              onPressed: () => Navigator.pop(ctx, false),
              child: const Text('取消')),
          FilledButton(
              onPressed: () => Navigator.pop(ctx, true),
              child: const Text('确认删除')),
        ],
      ),
    );
    if (ok != true || !mounted) return;
    final vm = context.read<RosterViewModel>();
    final err = await vm.batchDelete(_selected.toList());
    if (!mounted) return;
    if (err == null) {
      setState(() {
        _selectMode = false;
        _selected.clear();
      });
    }
    showTip(context, err ?? '已删除', error: err != null);
  }

  Future<void> _exportCsv() async {
    final vm = context.read<RosterViewModel>();
    try {
      final bytes = await vm.exportCsv();
      final dir = await getTemporaryDirectory();
      final file = File(
          '${dir.path}/roster_${vm.selectedSemester}_${DateTime.now().millisecondsSinceEpoch}.csv');
      await file.writeAsBytes(bytes, flush: true);
      await Share.shareXFiles([XFile(file.path)], text: '学生花名册');
    } catch (e) {
      if (mounted) showTip(context, '导出失败：$e', error: true);
    }
  }

  Future<void> _editStudent(RosterStudent s) async {
    final nameCtrl = TextEditingController(text: s.realName);
    final classCtrl = TextEditingController(text: s.className);
    final genderCtrl = TextEditingController(text: s.gender ?? '');
    final phoneCtrl = TextEditingController(text: s.phone ?? '');
    final idCtrl = TextEditingController();
    final ok = await showDialog<bool>(
      context: context,
      builder: (ctx) => AlertDialog(
        title: Text('编辑学生：${s.realName}'),
        content: SingleChildScrollView(
          child: Column(mainAxisSize: MainAxisSize.min, children: [
            TextField(
                controller: nameCtrl,
                decoration: const InputDecoration(labelText: '姓名')),
            TextField(
                controller: classCtrl,
                decoration: const InputDecoration(labelText: '班级')),
            TextField(
                controller: genderCtrl,
                decoration: const InputDecoration(labelText: '性别（男/女）')),
            TextField(
                controller: phoneCtrl,
                keyboardType: TextInputType.phone,
                decoration: const InputDecoration(labelText: '手机号（可留空）')),
            TextField(
                controller: idCtrl,
                keyboardType: TextInputType.number,
                maxLength: 18,
                decoration: const InputDecoration(
                    labelText: '身份证号（留空表示不修改）'),
            ),
          ]),
        ),
        actions: [
          TextButton(
              onPressed: () => Navigator.pop(ctx, false),
              child: const Text('取消')),
          FilledButton(
              onPressed: () => Navigator.pop(ctx, true),
              child: const Text('保存')),
        ],
      ),
    );
    if (ok != true || !mounted) return;
    final vm = context.read<RosterViewModel>();
    final err = await vm.updateStudent(
      s.id,
      realName: nameCtrl.text.trim(),
      className: classCtrl.text.trim(),
      gender: genderCtrl.text.trim(),
      phone: phoneCtrl.text.trim(),
      idCard: idCtrl.text.trim(),
    );
    if (mounted) showTip(context, err ?? '已保存', error: err != null);
  }

  Future<void> _deleteStudent(RosterStudent s) async {
    // BUG-04：删除学生统一走高危确认（输入姓名 + 密码）
    final ok = await confirmDanger(
      context,
      title: '删除学生',
      message: '即将删除「${s.className} · ${s.realName}」，该生账号与社团成员关系会被一并清理。',
      requireText: s.realName,
      confirmLabel: '校验密码并删除',
    );
    if (!ok || !mounted) return;
    final err = await context.read<RosterViewModel>().deleteStudent(s.id);
    if (mounted) showTip(context, err ?? '已删除', error: err != null);
  }

  /// 学生详情：基本信息 + 所属社团（可加入/改角色/移出）
  Future<void> _showStudentDetail(RosterStudent s) async {
    await showModalBottomSheet<void>(
      context: context,
      isScrollControlled: true,
      builder: (ctx) => _StudentDetailSheet(student: s, teams: _teams),
    );
  }

  Future<void> _import() async {
    final result = await FilePicker.platform.pickFiles(
      type: FileType.custom,
      allowedExtensions: ['xlsx', 'csv'],
      withData: true,
    );
    final file = result?.files.firstOrNull;
    if (file == null || !mounted) return;
    final mode = await showDialog<String>(
      context: context,
      builder: (ctx) => SimpleDialog(
        title: const Text('选择导入模式'),
        children: [
          SimpleDialogOption(
            onPressed: () => Navigator.pop(ctx, 'append'),
            child: const Text('增量导入（追加到当前学期）'),
          ),
          SimpleDialogOption(
            onPressed: () => Navigator.pop(ctx, 'replace'),
            child: const Text('全量导入（按学期重建）'),
          ),
        ],
      ),
    );
    if (mode == null || !mounted) return;
    final vm = context.read<RosterViewModel>();
    try {
      final r = await vm.import(file.path ?? '', file.name,
          mode: mode, bytes: file.bytes);
      if (!mounted) return;
      await showDialog(
        context: context,
        builder: (ctx) => AlertDialog(
          title: const Text('导入结果'),
          content: Text(
              '共 ${r.total} 条：成功 ${r.success}，失败 ${r.failed}${r.errors.isEmpty ? '' : '\n${r.errors.map((e) => '第${e.row}行：${e.msg}').join('\n')}'}'),
          actions: [
            FilledButton(
                onPressed: () => Navigator.pop(ctx), child: const Text('知道了')),
          ],
        ),
      );
      vm.loadStudents();
    } catch (e) {
      if (mounted) showTip(context, e.toString(), error: true);
    }
  }

  Future<void> _downloadTemplate() async {
    // BUG-07：复用服务端 /api/roster/template，下载后交给系统分享/保存
    final api = Repos.apiClient;
    if (api == null) {
      showTip(context, '离线演示模式不支持下载模板', error: true);
      return;
    }
    try {
      final bytes = await api.download('/api/roster/template');
      final dir = await getTemporaryDirectory();
      final file = File('${dir.path}/花名册导入模板.xlsx');
      await file.writeAsBytes(bytes, flush: true);
      await Share.shareXFiles([XFile(file.path)], text: '花名册导入模板');
    } catch (e) {
      if (mounted) showTip(context, '模板下载失败：$e', error: true);
    }
  }

  Future<void> _addStudent() async {
    final classCtrl = TextEditingController();
    final nameCtrl = TextEditingController();
    final idCtrl = TextEditingController();
    final ok = await showDialog<bool>(
      context: context,
      builder: (ctx) => AlertDialog(
        title: const Text('补录学生'),
        content: Column(mainAxisSize: MainAxisSize.min, children: [
          TextField(
              controller: classCtrl,
              decoration: const InputDecoration(labelText: '班级')),
          TextField(
              controller: nameCtrl,
              decoration: const InputDecoration(labelText: '姓名')),
          TextField(
              controller: idCtrl,
              keyboardType: TextInputType.number,
              maxLength: 18,
              decoration: const InputDecoration(labelText: '身份证号')),
        ]),
        actions: [
          TextButton(
              onPressed: () => Navigator.pop(ctx, false),
              child: const Text('取消')),
          FilledButton(
              onPressed: () => Navigator.pop(ctx, true),
              child: const Text('保存')),
        ],
      ),
    );
    if (ok == true && mounted) {
      final vm = context.read<RosterViewModel>();
      final err = await vm.addStudent(
          classCtrl.text.trim(), nameCtrl.text.trim(), idCtrl.text.trim());
      if (mounted) showTip(context, err ?? '已补录', error: err != null);
    }
  }

  @override
  Widget build(BuildContext context) {
    final vm = context.watch<RosterViewModel>();
    return BrandScaffold(
      title: _selectMode ? '已选 ${_selected.length} 人' : '花名册',
      subtitle: '班级与学生名单 · 补录、导入与停用管理',
      actions: [
        if (_selectMode) ...[
          IconButton(
            tooltip: '批量删除',
            onPressed: _selected.isEmpty ? null : _batchDelete,
            icon: const Icon(Icons.delete_outline),
          ),
          IconButton(
            tooltip: '取消选择',
            onPressed: () => setState(() {
              _selectMode = false;
              _selected.clear();
            }),
            icon: const Icon(Icons.close),
          ),
        ] else ...[
          IconButton(
            tooltip: '导出 CSV',
            onPressed: _exportCsv,
            icon: const Icon(Icons.ios_share),
          ),
          IconButton(
            tooltip: '批量删除',
            onPressed: () => setState(() => _selectMode = true),
            icon: const Icon(Icons.checklist),
          ),
        ],
      ],
      floatingActionButton: Column(
        mainAxisSize: MainAxisSize.min,
        crossAxisAlignment: CrossAxisAlignment.end,
        children: [
          FloatingActionButton.small(
            heroTag: 'tpl',
            tooltip: '下载模板',
            onPressed: _downloadTemplate,
            child: const Icon(Icons.download_outlined),
          ),
          const SizedBox(height: 8),
          FloatingActionButton(
            heroTag: 'import',
            tooltip: '导入 Excel/CSV',
            onPressed: _import,
            child: const Icon(Icons.upload_file_outlined),
          ),
        ],
      ),
      body: Column(children: [
        Padding(
          padding: const EdgeInsets.symmetric(horizontal: 12),
          child: Row(children: [
            const Icon(Icons.date_range_outlined, size: 18),
            const SizedBox(width: 8),
            Expanded(
              child: DropdownButtonHideUnderline(
                child: DropdownButton<String>(
                  isExpanded: true,
                  value: vm.semesters.contains(vm.selectedSemester)
                      ? vm.selectedSemester
                      : (vm.semesters.isEmpty ? null : vm.semesters.first),
                  items: vm.semesters
                      .map((s) => DropdownMenuItem(value: s, child: Text(s)))
                      .toList(),
                  onChanged: (v) {
                    if (v != null) vm.selectSemester(v);
                  },
                ),
              ),
            ),
            const SizedBox(width: 8),
            const Icon(Icons.groups_outlined, size: 18),
            const SizedBox(width: 8),
            Expanded(
              child: DropdownButtonHideUnderline(
                child: DropdownButton<int?>(
                  isExpanded: true,
                  hint: const Text('全部社团'),
                  value: vm.selectedTeamId,
                  items: [
                    const DropdownMenuItem<int?>(value: null, child: Text('全部社团')),
                    ..._teams.map((t) => DropdownMenuItem<int?>(
                        value: t.id, child: Text(t.teamName, overflow: TextOverflow.ellipsis))),
                  ],
                  onChanged: vm.selectTeam,
                ),
              ),
            ),
          ]),
        ),
        SizedBox(
          height: 44,
          child: ListView(
            scrollDirection: Axis.horizontal,
            padding: const EdgeInsets.symmetric(horizontal: 12),
            children: [
              Padding(
                padding: const EdgeInsets.only(right: 8),
                child: ChoiceChip(
                  label: const Text('全部班级'),
                  selected: vm.selectedClass == null,
                  onSelected: (_) => vm.selectClass(null),
                ),
              ),
              ...vm.classes.map((c) => Padding(
                    padding: const EdgeInsets.only(right: 8),
                    child: ChoiceChip(
                      label: Text(c),
                      selected: vm.selectedClass == c,
                      onSelected: (_) => vm.selectClass(c),
                    ),
                  )),
            ],
          ),
        ),
        Expanded(
          child: vm.loading
              ? const LoadingView()
              : vm.error != null && vm.students.isEmpty
                  ? ErrorView(message: vm.error!, onRetry: vm.loadStudents)
                  : ListView.builder(
                      itemCount: vm.students.length,
                      itemBuilder: (_, i) {
                        final s = vm.students[i];
                        final checked = _selected.contains(s.id);
                        return ListTile(
                          leading: _selectMode
                              ? Checkbox(
                                  value: checked,
                                  onChanged: (_) => _toggleSelect(s.id),
                                )
                              : CircleAvatar(
                                  child: Text(s.realName.characters.first)),
                          title: Text(s.realName),
                          subtitle: Text(
                            (s.teamNames == null || s.teamNames!.isEmpty)
                                ? s.className
                                : '${s.className} · ${s.teamNames}',
                            maxLines: 2,
                            overflow: TextOverflow.ellipsis,
                          ),
                          onTap: _selectMode
                              ? () => _toggleSelect(s.id)
                              : () => _showStudentDetail(s),
                          trailing: _selectMode
                              ? null
                              : PopupMenuButton<String>(
                                  onSelected: (v) {
                                    if (v == 'edit') _editStudent(s);
                                    if (v == 'toggle') vm.toggle(s);
                                    if (v == 'delete') _deleteStudent(s);
                                  },
                                  itemBuilder: (_) => [
                                    const PopupMenuItem(
                                        value: 'edit', child: Text('编辑信息')),
                                    PopupMenuItem(
                                        value: 'toggle',
                                        child: Text(s.status == 1 ? '停用' : '启用')),
                                    const PopupMenuItem(
                                        value: 'delete', child: Text('删除')),
                                  ],
                                ),
                        );
                      },
                    ),
        ),
        SafeArea(
          child: Padding(
            padding: const EdgeInsets.all(12),
            child: SizedBox(
              width: double.infinity,
              child: OutlinedButton.icon(
                onPressed: _addStudent,
                icon: const Icon(Icons.person_add_alt),
                label: const Text('补录学生'),
              ),
            ),
          ),
        ),
      ]),
    );
  }
}

/// 学生详情（下弹）：基本信息 + 所属社团增删与角色调整
class _StudentDetailSheet extends StatefulWidget {
  final RosterStudent student;
  final List<Team> teams;
  const _StudentDetailSheet({required this.student, required this.teams});

  @override
  State<_StudentDetailSheet> createState() => _StudentDetailSheetState();
}

class _StudentDetailSheetState extends State<_StudentDetailSheet> {
  List<RosterTeamLink> _links = [];
  bool _loading = true;

  @override
  void initState() {
    super.initState();
    _load();
  }

  Future<void> _load() async {
    setState(() => _loading = true);
    try {
      final list = await Repos.roster.teams(widget.student.id);
      if (mounted) setState(() => _links = list);
    } catch (_) {
      if (mounted) setState(() => _links = []);
    }
    if (mounted) setState(() => _loading = false);
  }

  Future<void> _addTeam() async {
    if (widget.teams.isEmpty) {
      showTip(context, '还没有社团可选', error: true);
      return;
    }
    int teamId = widget.teams.first.id;
    int role = 0;
    final ok = await showDialog<bool>(
      context: context,
      builder: (ctx) => StatefulBuilder(
        builder: (ctx, setLocal) => AlertDialog(
          title: const Text('加入社团'),
          content: Column(mainAxisSize: MainAxisSize.min, children: [
            DropdownButtonFormField<int>(
              initialValue: teamId,
              decoration: const InputDecoration(labelText: '社团'),
              items: widget.teams
                  .map((t) => DropdownMenuItem(value: t.id, child: Text(t.teamName)))
                  .toList(),
              onChanged: (v) => setLocal(() => teamId = v ?? teamId),
            ),
            const SizedBox(height: 12),
            DropdownButtonFormField<int>(
              initialValue: role,
              decoration: const InputDecoration(labelText: '角色'),
              items: const [
                DropdownMenuItem(value: 0, child: Text('普通成员')),
                DropdownMenuItem(value: 2, child: Text('社长')),
                DropdownMenuItem(value: 3, child: Text('指导教师')),
              ],
              onChanged: (v) => setLocal(() => role = v ?? 0),
            ),
          ]),
          actions: [
            TextButton(
                onPressed: () => Navigator.pop(ctx, false),
                child: const Text('取消')),
            FilledButton(
                onPressed: () => Navigator.pop(ctx, true),
                child: const Text('保存')),
          ],
        ),
      ),
    );
    if (ok != true || !mounted) return;
    final err =
        await context.read<RosterViewModel>().addStudentTeam(widget.student.id, teamId, role: role);
    if (!mounted) return;
    showTip(context, err ?? '已加入社团', error: err != null);
    _load();
  }

  Future<void> _changeRole(RosterTeamLink link) async {
    int role = link.role;
    final ok = await showDialog<bool>(
      context: context,
      builder: (ctx) => StatefulBuilder(
        builder: (ctx, setLocal) => AlertDialog(
          title: Text('调整「${link.teamName}」中的角色'),
          content: DropdownButtonFormField<int>(
            initialValue: role,
            decoration: const InputDecoration(labelText: '角色'),
            items: const [
              DropdownMenuItem(value: 0, child: Text('普通成员')),
              DropdownMenuItem(value: 2, child: Text('社长')),
              DropdownMenuItem(value: 3, child: Text('指导教师')),
            ],
            onChanged: (v) => setLocal(() => role = v ?? 0),
          ),
          actions: [
            TextButton(
                onPressed: () => Navigator.pop(ctx, false),
                child: const Text('取消')),
            FilledButton(
                onPressed: () => Navigator.pop(ctx, true),
                child: const Text('保存')),
          ],
        ),
      ),
    );
    if (ok != true || !mounted) return;
    final err = await context
        .read<RosterViewModel>()
        .setStudentTeamRole(widget.student.id, link.memberId, role);
    if (!mounted) return;
    showTip(context, err ?? '角色已更新', error: err != null);
    _load();
  }

  Future<void> _remove(RosterTeamLink link) async {
    final err =
        await context.read<RosterViewModel>().removeStudentTeam(widget.student.id, link.memberId);
    if (!mounted) return;
    showTip(context, err ?? '已移出社团', error: err != null);
    _load();
  }

  @override
  Widget build(BuildContext context) {
    final s = widget.student;
    return SafeArea(
      child: Padding(
        padding: EdgeInsets.only(
          left: 16,
          right: 16,
          top: 16,
          bottom: MediaQuery.of(context).viewInsets.bottom + 16,
        ),
        child: Column(
          mainAxisSize: MainAxisSize.min,
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Row(children: [
              Expanded(
                child: Text('${s.realName} · ${s.className}',
                    style: Theme.of(context).textTheme.titleMedium),
              ),
              IconButton(
                onPressed: () => Navigator.pop(context),
                icon: const Icon(Icons.close),
              ),
            ]),
            Text(
              [
                s.semester ?? '',
                s.gender ?? '性别未填',
                s.phone?.isNotEmpty == true ? s.phone! : '手机号未录入',
                s.hasIdCard ? '身份证已录入' : '身份证未录入',
                s.status == 1 ? '启用' : '停用',
              ].where((e) => e.isNotEmpty).join(' · '),
              style: Theme.of(context).textTheme.bodySmall,
            ),
            const Divider(height: 24),
            Row(children: [
              Expanded(
                child: Text('所属社团', style: Theme.of(context).textTheme.titleSmall),
              ),
              TextButton.icon(
                onPressed: _addTeam,
                icon: const Icon(Icons.add, size: 18),
                label: const Text('加入社团'),
              ),
            ]),
            if (_loading)
              const Padding(
                padding: EdgeInsets.symmetric(vertical: 16),
                child: Center(child: CircularProgressIndicator()),
              )
            else if (_links.isEmpty)
              const Padding(
                padding: EdgeInsets.symmetric(vertical: 12),
                child: Text('该生还没有加入任何社团'),
              )
            else
              ..._links.map((link) => ListTile(
                    contentPadding: EdgeInsets.zero,
                    dense: true,
                    leading: const Icon(Icons.groups_outlined),
                    title: Text(link.teamName),
                    subtitle: Text(
                        '${link.roleLabel}${link.status == 1 ? '' : ' · 已退出'}'),
                    trailing: Row(mainAxisSize: MainAxisSize.min, children: [
                      if (link.status == 1)
                        TextButton(
                            onPressed: () => _changeRole(link),
                            child: const Text('改角色')),
                      if (link.status == 1)
                        TextButton(
                            onPressed: () => _remove(link),
                            child: const Text('移出')),
                    ]),
                  )),
          ],
        ),
      ),
    );
  }
}

/// 更多：管理员账号 / 花名册 / 教师 / 社团 / 报表 / 配置（按当前管理员权限过滤）
class AdminMoreTab extends StatelessWidget {
  const AdminMoreTab({super.key});

  @override
  Widget build(BuildContext context) {
    final entries = <Widget>[
      if (Session.isSuper)
        _entry(context, Icons.manage_accounts_outlined, '管理员账号',
            '新建管理员、分配模块权限、重置密码', '/admin/accounts'),
      if (Session.hasPermission('roster'))
        _entry(context, Icons.contacts_outlined, '花名册', '班级与学生名单、补录、停用/启用',
            '/admin/roster',
            branch: true),
      if (Session.hasPermission('teacher'))
        _entry(context, Icons.badge_outlined, '教师管理', '创建教师账号、绑定社团', '/admin/teachers',
            branch: true),
      if (Session.hasPermission('team'))
        _entry(context, Icons.groups_outlined, '社团管理', '社团与分类维护', '/admin/teams',
            branch: true),
      if (Session.hasPermission('team'))
        _entry(context, Icons.fact_check_outlined, '社团成立审批', '审批学生提交的社团成立申请',
            '/admin/applies'),
      if (Session.hasPermission('team'))
        _entry(context, Icons.how_to_vote_outlined, '入团审批', '审批学生提交的入团申请',
            '/manager/join-approvals'),
      if (Session.hasPermission('team'))
        _entry(context, Icons.exit_to_app_outlined, '退团审批', '审批学生提交的退团申请',
            '/manager/quit-approvals'),
      if (Session.hasPermission('report'))
        _entry(context, Icons.insights_outlined, '签到数据总览（全社团报表）', '生成并查看考勤报表',
            '/admin/reports'),
      if (Session.hasPermission('config'))
        _entry(context, Icons.settings_outlined, '软件自定义', '轮播图、公告跑马灯、欢迎语',
            '/admin/config'),
      if (Session.hasPermission('config'))
        _entry(context, Icons.schedule_outlined, '报表周期配置', 'cron 与周期类型',
            '/admin/report-schedule'),
      // v1.10：追平服务端 v1.9~v1.12.2 的新增能力
      if (Session.hasPermission('roster'))
        _entry(context, Icons.class_outlined, '班级名单', '按年级维护班级、批量删除与导入',
            '/admin/class-list'),
      if (Session.hasPermission('roster'))
        _entry(context, Icons.archive_outlined, '毕业归档', '批量归档、批次恢复、导出与彻底删除',
            '/admin/graduate'),
      if (Session.hasPermission('roster'))
        _entry(context, Icons.healing_outlined, '孤儿数据体检', '清理花名册遗留的账号/成员/签到',
            '/admin/orphans'),
      if (Session.hasPermission('team'))
        _entry(context, Icons.category_outlined, '社团分类管理', '自由增删分类，重名拦截',
            '/admin/categories'),
      if (Session.hasPermission('team'))
        _entry(context, Icons.manage_accounts_outlined, '社长管理', '任命、调岗、免职与自助改号',
            '/admin/presidents'),
      if (Session.hasPermission('config'))
        _entry(context, Icons.tune_outlined, '系统配置（图形化）', '按配置目录渲染控件，立即生成报表',
            '/admin/config-schema'),
      _entry(context, Icons.receipt_long_outlined, '诊断日志', '查看与导出本机运行日志，便于反馈故障',
          '/logs'),
    ];
    return BrandScaffold(
      title: '更多',
      subtitle: '系统功能 · 设置与工具',
      body: entries.isEmpty
          ? const ErrorView(
              message: '当前账号暂无可用功能，请联系超级管理员分配权限',
              icon: Icons.lock_outline)
          : ListView(children: [
              ...entries,
              const Divider(height: 1),
              Padding(
                padding: const EdgeInsets.all(16),
                child: Text(
                  Session.isSuper ? '当前身份：超级管理员' : '当前身份：普通管理员',
                  style: Theme.of(context).textTheme.bodySmall,
                ),
              ),
              // v1.4：超级管理员退出登录
              Padding(
                padding: const EdgeInsets.symmetric(horizontal: 16),
                child: OutlinedButton.icon(
                  onPressed: () async {
                    final ok = await showDialog<bool>(
                      context: context,
                      builder: (ctx) => AlertDialog(
                        title: const Text('退出登录'),
                        content: const Text('确定要退出当前账号吗？'),
                        actions: [
                          TextButton(
                              onPressed: () => Navigator.pop(ctx, false),
                              child: const Text('取消')),
                          FilledButton(
                              onPressed: () => Navigator.pop(ctx, true),
                              child: const Text('退出')),
                        ],
                      ),
                    );
                    if (ok == true && context.mounted) {
                      await context.read<AuthViewModel>().logout();
                    }
                  },
                  icon: const Icon(Icons.logout),
                  label: const Text('退出登录'),
                ),
              ),
            ]),
    );
  }

  /// branch=true 表示目标为底部导航分支页（切换分支而非压栈）
  Widget _entry(BuildContext context, IconData icon, String title,
          String subtitle, String route,
          {bool branch = false}) =>
      ListTile(
        leading: Icon(icon),
        title: Text(title),
        subtitle: Text(subtitle),
        trailing: const Icon(Icons.chevron_right),
        onTap: () => branch ? context.go(route) : context.push(route),
      );
}

/// 软件自定义（§2.7）
class AppConfigPage extends StatefulWidget {
  const AppConfigPage({super.key});

  @override
  State<AppConfigPage> createState() => _AppConfigPageState();
}

class _AppConfigPageState extends State<AppConfigPage> {
  final _carouselCtrl = TextEditingController();
  final _marqueeCtrl = TextEditingController();
  final _welcomeCtrl = TextEditingController();
  bool _loaded = false;

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addPostFrameCallback((_) async {
      final vm = context.read<ConfigViewModel>();
      await vm.load();
      if (!mounted) return;
      _carouselCtrl.text = vm.carouselUrls.join('\n');
      _marqueeCtrl.text = vm.marquee;
      _welcomeCtrl.text = vm.welcome;
      setState(() => _loaded = true);
    });
  }

  Future<void> _save() async {
    final vm = context.read<ConfigViewModel>();
    final urls = _carouselCtrl.text
        .split('\n')
        .map((e) => e.trim())
        .where((e) => e.isNotEmpty)
        .toList();
    final updates = <String, dynamic>{
      'notice.marquee': _marqueeCtrl.text,
      'home.welcome': _welcomeCtrl.text,
    };
    for (var i = 0; i < urls.length; i++) {
      updates['carousel.$i'] = urls[i];
    }
    final err = await vm.saveConfigs(updates);
    if (mounted) showTip(context, err ?? '已保存', error: err != null);
  }

  @override
  Widget build(BuildContext context) {
    final vm = context.watch<ConfigViewModel>();
    return Scaffold(
      appBar: AppBar(title: const Text('软件自定义')),
      body: !_loaded
          ? const LoadingView()
          : ListView(padding: const EdgeInsets.all(16), children: [
              TextField(
                controller: _carouselCtrl,
                maxLines: 4,
                decoration: const InputDecoration(
                    labelText: '首页轮播图 URL 列表（每行一个）'),
              ),
              const SizedBox(height: 12),
              TextField(
                controller: _marqueeCtrl,
                decoration:
                    const InputDecoration(labelText: '公告跑马灯文案'),
              ),
              const SizedBox(height: 12),
              TextField(
                controller: _welcomeCtrl,
                decoration: const InputDecoration(labelText: '首页欢迎语'),
              ),
              const SizedBox(height: 16),
              FilledButton(
                onPressed: vm.loading ? null : _save,
                child: const Text('保存'),
              ),
            ]),
    );
  }
}

/// 报表周期配置（§2.6）
class ReportSchedulePage extends StatefulWidget {
  const ReportSchedulePage({super.key});

  @override
  State<ReportSchedulePage> createState() => _ReportSchedulePageState();
}

class _ReportSchedulePageState extends State<ReportSchedulePage> {
  final _cronCtrl = TextEditingController();
  String _periodType = 'daily';
  bool _enabled = true;
  bool _loaded = false;

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addPostFrameCallback((_) async {
      final vm = context.read<ConfigViewModel>();
      await vm.load();
      if (!mounted) return;
      _cronCtrl.text = vm.schedule.cron;
      _periodType = vm.schedule.periodType;
      _enabled = vm.schedule.enabled;
      setState(() => _loaded = true);
    });
  }

  Future<void> _save() async {
    final vm = context.read<ConfigViewModel>();
    final err = await vm.saveSchedule(ReportSchedule(
        cron: _cronCtrl.text.trim(), periodType: _periodType, enabled: _enabled));
    if (mounted) showTip(context, err ?? '已保存', error: err != null);
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(title: const Text('报表周期配置')),
      body: !_loaded
          ? const LoadingView()
          : ListView(padding: const EdgeInsets.all(16), children: [
              TextField(
                controller: _cronCtrl,
                decoration: const InputDecoration(
                    labelText: 'cron 表达式', helperText: '默认 0 0 2 * * *（每天 02:00）'),
              ),
              const SizedBox(height: 12),
              DropdownButtonFormField<String>(
                initialValue: _periodType,
                decoration: const InputDecoration(labelText: '周期类型'),
                items: const [
                  DropdownMenuItem(value: 'daily', child: Text('日报')),
                  DropdownMenuItem(value: 'weekly', child: Text('周报（每周一）')),
                  DropdownMenuItem(value: 'monthly', child: Text('月报（每月 1 日）')),
                ],
                onChanged: (v) => setState(() => _periodType = v ?? 'daily'),
              ),
              SwitchListTile(
                title: const Text('启用自动生成'),
                value: _enabled,
                onChanged: (v) => setState(() => _enabled = v),
              ),
              const SizedBox(height: 16),
              FilledButton(onPressed: _save, child: const Text('保存')),
            ]),
    );
  }
}

/// 社团成立审批列表（管理员）
class TeamApplyListPage extends StatefulWidget {
  const TeamApplyListPage({super.key});

  @override
  State<TeamApplyListPage> createState() => _TeamApplyListPageState();
}

class _TeamApplyListPageState extends State<TeamApplyListPage> {
  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addPostFrameCallback((_) {
      context.read<AdminHomeViewModel>().load();
    });
  }

  @override
  Widget build(BuildContext context) {
    final vm = context.watch<AdminHomeViewModel>();
    return Scaffold(
      appBar: AppBar(title: const Text('社团成立审批')),
      body: vm.loading
          ? const LoadingView()
          : vm.applies.isEmpty
              ? const ErrorView(message: '暂无申请', icon: Icons.inbox_outlined)
              : ListView.builder(
                  padding: const EdgeInsets.all(12),
                  itemCount: vm.applies.length,
                  itemBuilder: (_, i) {
                    final a = vm.applies[i];
                    return Card(
                      child: ListTile(
                        title: Text(a.teamName),
                        subtitle: Text(
                            '申请人：${a.applyName ?? '-'} · ${a.createTime ?? ''}\n${a.reason ?? ''}'),
                        isThreeLine: true,
                        trailing: a.status == 0
                            ? Row(mainAxisSize: MainAxisSize.min, children: [
                                TextButton(
                                    onPressed: () async {
                                      await vm.reject(a.id);
                                      if (context.mounted) {
                                        showTip(context, '已驳回');
                                      }
                                    },
                                    child: const Text('驳回')),
                                FilledButton(
                                    onPressed: () async {
                                      await vm.approve(a.id);
                                      if (context.mounted) {
                                        showTip(context, '审批已通过，请到「社团管理」手动新建社团');
                                      }
                                    },
                                    child: const Text('通过')),
                              ])
                            : Chip(
                                label: Text(
                                    a.status == 1 ? '已通过' : '已驳回')),
                      ),
                    );
                  },
                ),
    );
  }
}

/// 签到数据总览：全社团报表列表（管理员）
class AdminReportListPage extends StatefulWidget {
  const AdminReportListPage({super.key});

  @override
  State<AdminReportListPage> createState() => _AdminReportListPageState();
}

class _AdminReportListPageState extends State<AdminReportListPage> {
  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addPostFrameCallback((_) {
      context.read<ReportViewModel>().load();
    });
  }

  @override
  Widget build(BuildContext context) {
    final vm = context.watch<ReportViewModel>();
    return Scaffold(
      appBar: AppBar(
        title: const Text('签到数据总览'),
        actions: [
          // v1.4：按场次查看（每次开课签到情况）
          TextButton.icon(
            onPressed: () => context.push('/manager/sessions'),
            icon: const Icon(Icons.event_repeat_outlined, size: 18),
            label: const Text('按场次'),
          ),
        ],
      ),
      body: vm.loading
          ? const LoadingView()
          : vm.reports.isEmpty
              ? const ErrorView(message: '暂无报表', icon: Icons.insights_outlined)
              : RefreshIndicator(
                  onRefresh: () => vm.load(),
                  child: ListView.builder(
                    padding: const EdgeInsets.all(12),
                    itemCount: vm.reports.length,
                    itemBuilder: (_, i) {
                      final r = vm.reports[i];
                      return Card(
                        child: ListTile(
                          leading: const Icon(Icons.description_outlined),
                          title: Text(r.teamName.isEmpty ? '社团 ${r.teamId}' : r.teamName),
                          subtitle: Text(
                              '社团ID ${r.teamId} · ${r.periodStart} ~ ${r.periodEnd}'),
                          trailing: const Icon(Icons.chevron_right),
                          onTap: () => context.push('/admin/report/${r.id}'),
                        ),
                      );
                    },
                  ),
                ),
    );
  }
}
