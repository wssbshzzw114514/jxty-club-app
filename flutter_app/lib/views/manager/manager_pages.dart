// 教师&社长端子页面：成员管理 / 活动管理 / 报名名单 / 请假审批 / 报表
// Flutter 3.47 起弃用 material.dart 并建议改用独立包 material_ui；本项目未声明该依赖（非 SDK 内置），
// 保留 Flutter 内置 material.dart 以避免新增外部依赖与运行期/测试兼容风险。
// ignore: deprecated_member_use
import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';
import 'package:path_provider/path_provider.dart';
import 'package:provider/provider.dart';
import 'dart:io';

import '../../data/models/models.dart';
import '../../data/repositories/repositories.dart';
import '../../viewmodels/manager_admin_viewmodels.dart';
import '../widgets/common.dart';
import 'package:share_plus/share_plus.dart';

/// 成员管理：列表、角色标签、移除
class MembersPage extends StatefulWidget {
  const MembersPage({super.key});

  @override
  State<MembersPage> createState() => _MembersPageState();
}

class _MembersPageState extends State<MembersPage> {
  bool _selectMode = false;
  final Set<int> _selected = {};

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addPostFrameCallback((_) {
      context.read<ManagerViewModel>().loadMembers();
    });
  }

  /// v1.8（需求 4）：按班级筛选花名册学生 → 勾选 → 批量加入社团
  Future<void> _addMember() async {
    final vm = context.read<ManagerViewModel>();
    if (vm.currentTeam == null) {
      showTip(context, '请先选择社团', error: true);
      return;
    }
    final added = await showModalBottomSheet<int>(
      context: context,
      isScrollControlled: true,
      showDragHandle: true,
      builder: (ctx) => const _BatchAddMemberSheet(),
    );
    if (added != null && added > 0 && mounted) {
      showTip(context, '已加入 $added 名成员');
      await vm.loadMembers();
    }
  }

  /// 移除成员并在 5 秒内提供「撤回」
  Future<void> _remove(Member m) async {
    final vm = context.read<ManagerViewModel>();
    final err = await vm.removeMember(m.id);
    if (!mounted) return;
    if (err != null) {
      showTip(context, err, error: true);
      return;
    }
    ScaffoldMessenger.of(context).showSnackBar(SnackBar(
      content: Text('已移除 ${m.nickName}'),
      duration: const Duration(seconds: 5),
      action: SnackBarAction(
        label: '撤回',
        onPressed: () async {
          final e = await vm.restoreMember(m.userId);
          if (mounted && e != null) showTip(context, e, error: true);
        },
      ),
    ));
  }

  Future<void> _batchRemove() async {
    if (_selected.isEmpty) return;
    final ok = await showDialog<bool>(
      context: context,
      builder: (ctx) => AlertDialog(
        title: const Text('批量移除成员'),
        content: Text('确定移除选中的 ${_selected.length} 位成员吗？（社长会被跳过）'),
        actions: [
          TextButton(
              onPressed: () => Navigator.pop(ctx, false),
              child: const Text('取消')),
          FilledButton(
              onPressed: () => Navigator.pop(ctx, true),
              child: const Text('移除')),
        ],
      ),
    );
    if (ok == true && mounted) {
      final vm = context.read<ManagerViewModel>();
      final err = await vm.batchRemoveMembers(_selected.toList());
      if (mounted) {
        setState(() {
          _selected.clear();
          _selectMode = false;
        });
        showTip(context, err ?? '已批量移除', error: err != null);
      }
    }
  }

  Future<void> _setRole(Member m, int role) async {
    final vm = context.read<ManagerViewModel>();
    final err = await vm.setMemberRole(m.id, role);
    if (mounted) showTip(context, err ?? '已设置', error: err != null);
  }

  @override
  Widget build(BuildContext context) {
    final vm = context.watch<ManagerViewModel>();
    return Scaffold(
      appBar: AppBar(
        title: Text(_selectMode
            ? '已选 ${_selected.length} 人'
            : '成员管理 · ${vm.currentTeam?.teamName ?? ''}'),
        actions: [
          if (_selectMode)
            IconButton(
              icon: const Icon(Icons.delete_outline),
              onPressed: _selected.isEmpty ? null : _batchRemove,
            ),
          TextButton(
            onPressed: () => setState(() {
              _selectMode = !_selectMode;
              _selected.clear();
            }),
            child: Text(_selectMode ? '取消' : '多选'),
          ),
        ],
      ),
      floatingActionButton: _selectMode
          ? null
          : FloatingActionButton(
              onPressed: _addMember,
              child: const Icon(Icons.person_add_alt),
            ),
      body: vm.members.isEmpty
          ? const ErrorView(message: '暂无成员', icon: Icons.people_outline)
          : ListView.builder(
              itemCount: vm.members.length,
              itemBuilder: (_, i) {
                final m = vm.members[i];
                final checked = _selected.contains(m.id);
                // 社长不可勾选（批量移除会跳过）；不可对自己操作
                final selectable = !m.isPresident;
                return ListTile(
                  leading: _selectMode
                      ? Checkbox(
                          value: checked,
                          onChanged: selectable
                              ? (v) => setState(() {
                                    if (v == true) {
                                      _selected.add(m.id);
                                    } else {
                                      _selected.remove(m.id);
                                    }
                                  })
                              : null,
                        )
                      : CircleAvatar(child: Text(m.nickName.characters.first)),
                  title: Text(m.nickName),
                  subtitle: Text('加入于 ${m.joinTime ?? '-'}'),
                  trailing: _selectMode
                      ? null
                      : Row(mainAxisSize: MainAxisSize.min, children: [
                          RoleChip(role: m.role),
                          PopupMenuButton<String>(
                            onSelected: (v) {
                              if (v == 'remove') _remove(m);
                              if (v == 'president') _setRole(m, 2);
                              if (v == 'member') _setRole(m, 0);
                            },
                            itemBuilder: (_) => [
                              if (!m.isPresident)
                                const PopupMenuItem(
                                    value: 'president', child: Text('设为社长')),
                              if (m.isPresident)
                                const PopupMenuItem(
                                    value: 'member', child: Text('取消社长')),
                              if (!m.isPresident) ...[
                                const PopupMenuItem(
                                    value: 'member', child: Text('设为普通成员')),
                                const PopupMenuItem(
                                    value: 'remove', child: Text('移除成员')),
                              ],
                            ],
                          ),
                        ]),
                  onTap: _selectMode && selectable
                      ? () => setState(() {
                            if (checked) {
                              _selected.remove(m.id);
                            } else {
                              _selected.add(m.id);
                            }
                          })
                      : null,
                );
              },
            ),
    );
  }
}

/// 活动发布与管理（复用基座 /api/club/{teamId}/news 结构，经 news 数据源）
class ActivityManagePage extends StatefulWidget {
  const ActivityManagePage({super.key});

  @override
  State<ActivityManagePage> createState() => _ActivityManagePageState();
}

class _ActivityManagePageState extends State<ActivityManagePage> {
  List<News> _items = [];

  @override
  void initState() {
    super.initState();
    _load();
  }

  Future<void> _load() async {
    final vm = context.read<ManagerViewModel>();
    final items = await vm.teamActivities();
    if (mounted) setState(() => _items = items);
  }

  Future<void> _publish() async {
    final titleCtrl = TextEditingController();
    final locCtrl = TextEditingController();
    final contentCtrl = TextEditingController();
    DateTime? start;
    final ok = await showDialog<bool>(
      context: context,
      builder: (ctx) => StatefulBuilder(
        builder: (ctx, setD) => AlertDialog(
          title: const Text('发布活动'),
          content: SingleChildScrollView(
            child: Column(mainAxisSize: MainAxisSize.min, children: [
              TextField(
                  controller: titleCtrl,
                  decoration: const InputDecoration(labelText: '活动标题')),
              const SizedBox(height: 8),
              ListTile(
                contentPadding: EdgeInsets.zero,
                title: Text(start == null
                    ? '选择开始时间'
                    : '${start!.year}-${start!.month.toString().padLeft(2, '0')}-${start!.day.toString().padLeft(2, '0')} ${start!.hour.toString().padLeft(2, '0')}:${start!.minute.toString().padLeft(2, '0')}:00'),
                trailing: const Icon(Icons.schedule),
                onTap: () async {
                  final d = await showDatePicker(
                      context: ctx,
                      initialDate: DateTime.now(),
                      firstDate: DateTime.now(),
                      lastDate: DateTime.now().add(const Duration(days: 180)));
                  if (d == null) return;
                  if (!ctx.mounted) return;
                  final t = await showTimePicker(
                      context: ctx, initialTime: TimeOfDay.now());
                  if (t == null) return;
                  setD(() => start =
                      DateTime(d.year, d.month, d.day, t.hour, t.minute));
                },
              ),
              TextField(
                  controller: locCtrl,
                  decoration: const InputDecoration(labelText: '地点')),
              TextField(
                  controller: contentCtrl,
                  maxLines: 3,
                  decoration: const InputDecoration(labelText: '活动内容')),
            ]),
          ),
          actions: [
            TextButton(
                onPressed: () => Navigator.pop(ctx, false),
                child: const Text('取消')),
            FilledButton(
                onPressed: () => Navigator.pop(ctx, true),
                child: const Text('发布')),
          ],
        ),
      ),
    );
    if (ok == true && mounted) {
      try {
        final vm = context.read<ManagerViewModel>();
        if (vm.currentTeam == null || start == null) {
          showTip(context, '请先选择社团并设置开始时间', error: true);
          return;
        }
        await Repos.club.publishActivity(
            vm.currentTeam!.id,
            titleCtrl.text.trim(),
            contentCtrl.text.trim(),
            locCtrl.text.trim().isEmpty ? null : locCtrl.text.trim(),
            '${start!.year}-${start!.month.toString().padLeft(2, '0')}-${start!.day.toString().padLeft(2, '0')} ${start!.hour.toString().padLeft(2, '0')}:${start!.minute.toString().padLeft(2, '0')}:00');
        if (mounted) showTip(context, '活动已发布');
        _load();
      } catch (e) {
        if (mounted) showTip(context, e.toString(), error: true);
      }
    }
  }

  @override
  Widget build(BuildContext context) {
    final vm = context.watch<ManagerViewModel>();
    return Scaffold(
      appBar: AppBar(title: Text('活动管理 · ${vm.currentTeam?.teamName ?? ''}')),
      floatingActionButton: FloatingActionButton(
        onPressed: _publish,
        child: const Icon(Icons.add),
      ),
      body: RefreshIndicator(
        onRefresh: _load,
        child: _items.isEmpty
            ? ListView(children: const [
                SizedBox(height: 200),
                ErrorView(message: '暂无活动，点击右下角发布', icon: Icons.event_note_outlined),
              ])
            : ListView.builder(
                itemCount: _items.length,
                itemBuilder: (_, i) {
                  final n = _items[i];
                  return Card(
                    margin: const EdgeInsets.symmetric(
                        horizontal: 12, vertical: 6),
                    child: ListTile(
                      title: Text(n.title),
                      subtitle: Text('${n.startTime ?? ''} ${n.location ?? ''}'),
                      trailing: TextButton(
                        onPressed: () => context.push('/manager/signups/${n.id}'),
                        child: const Text('报名名单'),
                      ),
                    ),
                  );
                },
              ),
      ),
    );
  }
}

/// 报名名单与核销
class SignupListPage extends StatefulWidget {
  final int newsId;
  const SignupListPage({super.key, required this.newsId});

  @override
  State<SignupListPage> createState() => _SignupListPageState();
}

class _SignupListPageState extends State<SignupListPage> {
  List<Member> _members = [];

  @override
  void initState() {
    super.initState();
    _load();
  }

  Future<void> _load() async {
    final vm = context.read<ManagerViewModel>();
    final members = await vm.signupMembers(widget.newsId);
    if (mounted) setState(() => _members = members);
  }

  @override
  Widget build(BuildContext context) => Scaffold(
        appBar: AppBar(title: const Text('报名名单')),
        body: ListView.builder(
          itemCount: _members.length,
          itemBuilder: (_, i) {
            final m = _members[i];
            return ListTile(
              leading: CircleAvatar(child: Text(m.nickName.characters.first)),
              title: Text(m.nickName),
              subtitle: Text(m.joinTime ?? ''),
              // BUG-05 / D12：核销需报名记录 ID，当前名单模型未携带；
              // 在接口契约补齐前下线假按钮，避免给用户「已核销」的错误反馈。
              trailing: const Icon(Icons.check_circle_outline, size: 18),
            );
          },
        ),
      );
}

/// 请假审批（§2.5）
class LeaveApprovalPage extends StatefulWidget {
  const LeaveApprovalPage({super.key});

  @override
  State<LeaveApprovalPage> createState() => _LeaveApprovalPageState();
}

class _LeaveApprovalPageState extends State<LeaveApprovalPage> {
  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addPostFrameCallback((_) {
      final teamId = context.read<ManagerViewModel>().currentTeam?.id;
      context.read<LeaveManageViewModel>().load(teamId: teamId);
    });
  }

  @override
  Widget build(BuildContext context) {
    final vm = context.watch<LeaveManageViewModel>();
    return Scaffold(
      appBar: AppBar(title: const Text('请假审批')),
      body: vm.loading
          ? const LoadingView()
          : vm.pending.isEmpty
              ? const ErrorView(
                  message: '暂无待审批的请假申请',
                  icon: Icons.task_alt_outlined)
              : RefreshIndicator(
                  onRefresh: () => vm.load(
                      teamId:
                          context.read<ManagerViewModel>().currentTeam?.id),
                  child: ListView.builder(
                    padding: const EdgeInsets.all(12),
                    itemCount: vm.pending.length,
                    itemBuilder: (_, i) {
                      final l = vm.pending[i];
                      return Card(
                        child: Padding(
                          padding: const EdgeInsets.all(12),
                          child: Column(
                            crossAxisAlignment: CrossAxisAlignment.start,
                            children: [
                              Row(children: [
                                Expanded(
                                    child: Text(l.nickName,
                                        style: Theme.of(context)
                                            .textTheme
                                            .titleSmall)),
                                Text(l.teamName ?? ''),
                              ]),
                              const SizedBox(height: 4),
                              Text('时间：${l.startTime} ~ ${l.endTime}'),
                              Text('原因：${l.reason}'),
                              const SizedBox(height: 8),
                              Row(
                                mainAxisAlignment: MainAxisAlignment.end,
                                children: [
                                  OutlinedButton(
                                    onPressed: () async {
                                      await vm.reject(l.id);
                                      if (context.mounted) {
                                        showTip(context, '已驳回');
                                      }
                                    },
                                    child: const Text('驳回'),
                                  ),
                                  const SizedBox(width: 8),
                                  FilledButton(
                                    onPressed: () async {
                                      await vm.approve(l.id);
                                      if (context.mounted) {
                                        showTip(context, '已通过');
                                      }
                                    },
                                    child: const Text('通过'),
                                  ),
                                ],
                              ),
                            ],
                          ),
                        ),
                      );
                    },
                  ),
                ),
    );
  }
}

/// 报表查询（社长/教师仅自己管理的社团）
class ManagerReportListPage extends StatefulWidget {
  const ManagerReportListPage({super.key});

  @override
  State<ManagerReportListPage> createState() => _ManagerReportListPageState();
}

class _ManagerReportListPageState extends State<ManagerReportListPage> {
  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addPostFrameCallback((_) {
      final teamId = context.read<ManagerViewModel>().currentTeam?.id;
      context.read<ReportViewModel>().load(teamId: teamId);
    });
  }

  @override
  Widget build(BuildContext context) {
    final vm = context.watch<ReportViewModel>();
    return Scaffold(
      appBar: AppBar(
        title: const Text('报表查询'),
        actions: [
          // v1.4：按场次查看（每次开课签到情况）
          TextButton.icon(
            onPressed: () => context.push('/manager/sessions'),
            icon: const Icon(Icons.event_repeat_outlined, size: 18),
            label: const Text('按场次'),
          ),
        ],
      ),
      body: Column(children: [
        SizedBox(
          height: 44,
          child: ListView(
            scrollDirection: Axis.horizontal,
            padding: const EdgeInsets.symmetric(horizontal: 12),
            children: [
              for (final (label, value) in [
                ('全部', null),
                ('日报', 'daily'),
                ('周报', 'weekly'),
                ('月报', 'monthly'),
              ])
                Padding(
                  padding: const EdgeInsets.only(right: 8),
                  child: ChoiceChip(
                    label: Text(label),
                    selected: vm.periodType == value,
                    onSelected: (_) => vm.filterByPeriod(value),
                  ),
                ),
            ],
          ),
        ),
        Expanded(
          child: vm.loading
              ? const LoadingView()
              : vm.reports.isEmpty
                  ? const ErrorView(message: '暂无报表', icon: Icons.insights_outlined)
                  : ListView.builder(
                      padding: const EdgeInsets.all(12),
                      itemCount: vm.reports.length,
                      itemBuilder: (_, i) {
                        final r = vm.reports[i];
                        return Card(
                          child: ListTile(
                            leading: const Icon(Icons.description_outlined),
                            title: Text(r.teamName),
                            subtitle: Text(
                                '${r.periodStart} ~ ${r.periodEnd}（${_periodLabel(r.periodType)}）'),
                            trailing: const Icon(Icons.chevron_right),
                            onTap: () =>
                                context.push('/manager/report/${r.id}'),
                          ),
                        );
                      },
                    ),
        ),
      ]),
    );
  }

  String _periodLabel(String t) =>
      t == 'weekly' ? '周报' : t == 'monthly' ? '月报' : '日报';
}

/// 报表明细：表格展示 + 导出 CSV 分享
class ReportDetailPage extends StatefulWidget {
  final int reportId;
  const ReportDetailPage({super.key, required this.reportId});

  @override
  State<ReportDetailPage> createState() => _ReportDetailPageState();
}

class _ReportDetailPageState extends State<ReportDetailPage> {
  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addPostFrameCallback((_) {
      context.read<ReportViewModel>().loadDetail(widget.reportId);
    });
  }

  Future<void> _exportCsv(ReportDetail d) async {
    // BUG-16：UTF-8 BOM + CSV 字段转义，避免 Excel 打开中文乱码 / 逗号列错位
    String cell(String v) =>
        '"${v.replaceAll('"', '""')}"';
    final buf = StringBuffer('\uFEFF姓名,应到,实到,缺勤,迟到,请假,出勤率\r\n');
    for (final it in d.items) {
      buf.writeln([
        cell(it.nickName),
        it.shouldAttend,
        it.attended,
        it.absent,
        it.late,
        it.leave,
        '${it.rate}%',
      ].join(','));
    }
    try {
      final dir = await getTemporaryDirectory();
      final file =
          File('${dir.path}/report_${d.report.id}_${d.report.periodStart}.csv');
      await file.writeAsString(buf.toString());
      await Share.shareXFiles([XFile(file.path)],
          text: '${d.report.teamName} 考勤报表');
    } catch (e) {
      if (mounted) showTip(context, '导出失败：$e', error: true);
    }
  }

  @override
  Widget build(BuildContext context) {
    final vm = context.watch<ReportViewModel>();
    final d = vm.detail;
    return Scaffold(
      appBar: AppBar(title: const Text('报表明细')),
      // BUG-19：社长/教师也可导出本人社团报表（服务端按 managedTeamIds 收窄）
      floatingActionButton: d == null
          ? null
          : FloatingActionButton.extended(
              onPressed: () => _exportCsv(d),
              icon: const Icon(Icons.ios_share_outlined),
              label: const Text('导出 CSV'),
            ),
      body: vm.loading
          ? const LoadingView()
          : d == null
              ? ErrorView(message: vm.error ?? '报表不存在',
                  onRetry: () => vm.loadDetail(widget.reportId))
              : ListView(children: [
                  Padding(
                    padding: const EdgeInsets.all(16),
                    child: Text(
                        '${d.report.teamName}\n周期：${d.report.periodStart} ~ ${d.report.periodEnd}',
                        style: Theme.of(context).textTheme.titleSmall),
                  ),
                  SingleChildScrollView(
                    scrollDirection: Axis.horizontal,
                    child: DataTable(columns: const [
                      DataColumn(label: Text('姓名')),
                      DataColumn(label: Text('应到'), numeric: true),
                      DataColumn(label: Text('实到'), numeric: true),
                      DataColumn(label: Text('缺勤'), numeric: true),
                      DataColumn(label: Text('迟到'), numeric: true),
                      DataColumn(label: Text('请假'), numeric: true),
                      DataColumn(label: Text('出勤率'), numeric: true),
                    ], rows: [
                      for (final it in d.items)
                        DataRow(cells: [
                          DataCell(Text(it.nickName)),
                          DataCell(Text('${it.shouldAttend}')),
                          DataCell(Text('${it.attended}')),
                          DataCell(Text('${it.absent}')),
                          DataCell(Text('${it.late}')),
                          DataCell(Text('${it.leave}')),
                          DataCell(Text('${it.rate.toStringAsFixed(1)}%')),
                        ]),
                    ]),
                  ),
                ]),
    );
  }
}

/// 场次报表（v1.4）：按每次社团开课查看当次人员签到情况
/// teamId 为空时（管理员）先选社团。
class SessionReportPage extends StatefulWidget {
  final int? teamId;
  const SessionReportPage({super.key, this.teamId});

  @override
  State<SessionReportPage> createState() => _SessionReportPageState();
}

class _SessionReportPageState extends State<SessionReportPage> {
  List<Team> _teams = [];
  int? _teamId;
  List<AttendanceSession> _sessions = [];
  bool _loading = true;

  @override
  void initState() {
    super.initState();
    _teamId = widget.teamId;
    _init();
  }

  Future<void> _init() async {
    setState(() => _loading = true);
    try {
      if (widget.teamId == null) {
        final page = await Repos.club.teamList(currentPage: 1);
        _teams = page.records;
        _teamId ??= _teams.isNotEmpty ? _teams.first.id : null;
      }
      if (_teamId != null) {
        _sessions = await Repos.attendance.teamSessions(_teamId!);
      }
    } catch (_) {
      _sessions = [];
    }
    if (mounted) setState(() => _loading = false);
  }

  Future<void> _loadSessions() async {
    if (_teamId == null) return;
    setState(() => _loading = true);
    try {
      _sessions = await Repos.attendance.teamSessions(_teamId!);
    } catch (_) {
      _sessions = [];
    }
    if (mounted) setState(() => _loading = false);
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(title: const Text('按场次查看')),
      body: Column(children: [
        if (widget.teamId == null)
          Padding(
            padding: const EdgeInsets.fromLTRB(12, 8, 12, 0),
            child: DropdownButtonFormField<int>(
              initialValue: _teamId,
              decoration: const InputDecoration(labelText: '选择社团'),
              items: _teams
                  .map((t) =>
                      DropdownMenuItem(value: t.id, child: Text(t.teamName)))
                  .toList(),
              onChanged: (v) {
                setState(() => _teamId = v);
                _loadSessions();
              },
            ),
          ),
        Expanded(
          child: _loading
              ? const LoadingView()
              : _sessions.isEmpty
                  ? const ErrorView(
                      message: '暂无场次记录', icon: Icons.event_note_outlined)
                  : RefreshIndicator(
                      onRefresh: _loadSessions,
                      child: ListView.builder(
                        padding: const EdgeInsets.all(12),
                        itemCount: _sessions.length,
                        itemBuilder: (_, i) {
                          final s = _sessions[i];
                          return Card(
                            child: ListTile(
                              leading: const Icon(Icons.event_available_outlined),
                              title: Text(s.title.isEmpty ? '签到场次' : s.title),
                              subtitle: Text(s.startTime ?? ''),
                              trailing: const Icon(Icons.chevron_right),
                              onTap: () => context.push('/report/session/${s.id}'),
                            ),
                          );
                        },
                      ),
                    ),
        ),
      ]),
    );
  }
}

/// 单场次签到明细：应到 / 出勤 / 迟到 / 请假 / 缺勤（按当次在册人数）
class SessionDetailReportPage extends StatefulWidget {
  final int sessionId;
  const SessionDetailReportPage({super.key, required this.sessionId});

  @override
  State<SessionDetailReportPage> createState() =>
      _SessionDetailReportPageState();
}

class _SessionDetailReportPageState extends State<SessionDetailReportPage> {
  SessionDetail? _detail;
  bool _loading = true;
  String? _error;

  @override
  void initState() {
    super.initState();
    _load();
  }

  Future<void> _load() async {
    setState(() => _loading = true);
    try {
      _detail = await Repos.attendance.sessionDetail(widget.sessionId);
      _error = null;
    } catch (e) {
      _error = e.toString();
    }
    if (mounted) setState(() => _loading = false);
  }

  @override
  Widget build(BuildContext context) {
    final d = _detail;
    final members = d?.members ?? const <SessionMember>[];
    final attended = members.where((m) => m.status == 1).length;
    final late = members.where((m) => m.status == 2).length;
    final leave = members.where((m) => m.status == 3).length;
    final absent = members
        .where((m) => m.status != 1 && m.status != 2 && m.status != 3)
        .length;
    return Scaffold(
      appBar: AppBar(title: Text(d?.session.title ?? '场次明细')),
      body: _loading
          ? const LoadingView()
          : _error != null
              ? ErrorView(message: _error!, onRetry: _load)
              : ListView(children: [
                  Padding(
                    padding: const EdgeInsets.all(16),
                    child: Text(
                      '应到 ${members.length} 人 · 出勤 $attended · 迟到 $late · '
                      '请假 $leave · 缺勤 $absent',
                      style: Theme.of(context).textTheme.titleSmall,
                    ),
                  ),
                  ...members.map((m) => ListTile(
                        leading: const Icon(Icons.person_outline),
                        title: Text(
                            '${m.nickName}${m.className != null && m.className!.isNotEmpty ? '（${m.className}）' : ''}'),
                        subtitle: Text(
                            '${m.statusLabel}${m.checkinTime != null ? ' · ${m.checkinTime}' : ''}'),
                        trailing: m.phone != null && m.phone!.isNotEmpty
                            ? Text(m.phone!)
                            : null,
                      )),
                ]),
    );
  }
}

/// 批量添加成员（v1.8）：按班级筛选 → 勾选学生 → 一次加入社团
class _BatchAddMemberSheet extends StatefulWidget {
  const _BatchAddMemberSheet();

  @override
  State<_BatchAddMemberSheet> createState() => _BatchAddMemberSheetState();
}

class _BatchAddMemberSheetState extends State<_BatchAddMemberSheet> {
  List<String> _classes = [];
  String? _className;
  String _keyword = '';
  final TextEditingController _keywordCtrl = TextEditingController();
  List<RosterStudent> _students = [];
  final Set<int> _selected = {};
  int _role = 0;
  bool _loading = false;
  bool _searched = false;

  @override
  void initState() {
    super.initState();
    _loadClasses();
  }

  @override
  void dispose() {
    _keywordCtrl.dispose();
    super.dispose();
  }

  Future<void> _loadClasses() async {
    try {
      final classes = await Repos.roster.classes();
      if (mounted) setState(() => _classes = classes);
    } catch (_) {
      // 班级下拉拿不到不阻塞，可以改用关键字搜索
    }
  }

  Future<void> _search() async {
    setState(() => _loading = true);
    try {
      final page = await Repos.roster.list(
        className: _className,
        keyword: _keyword.trim().isEmpty ? null : _keyword.trim(),
        currentPage: 1,
      );
      if (!mounted) return;
      setState(() {
        _students = page.records;
        _searched = true;
        _selected.clear();
      });
    } catch (e) {
      if (mounted) {
        setState(() => _students = []);
        showTip(context, e.toString(), error: true);
      }
    } finally {
      if (mounted) setState(() => _loading = false);
    }
  }

  Future<void> _submit() async {
    if (_selected.isEmpty) {
      showTip(context, '请先勾选要加入的学生', error: true);
      return;
    }
    final vm = context.read<ManagerViewModel>();
    final teamId = vm.currentTeam?.id;
    if (teamId == null) {
      showTip(context, '请先选择社团', error: true);
      return;
    }
    setState(() => _loading = true);
    try {
      final added =
          await Repos.club.batchAddMembers(teamId, _selected.toList(), role: _role);
      if (!mounted) return;
      Navigator.pop(context, added);
    } catch (e) {
      if (!mounted) return;
      showTip(context, e.toString(), error: true);
      setState(() => _loading = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    return DraggableScrollableSheet(
      expand: false,
      initialChildSize: 0.85,
      maxChildSize: 0.95,
      builder: (ctx, scrollController) => Padding(
        padding: const EdgeInsets.fromLTRB(16, 0, 16, 16),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            Text('批量添加成员', style: Theme.of(context).textTheme.titleMedium),
            const SizedBox(height: 12),
            Row(children: [
              Expanded(
                flex: 2,
                child: DropdownButtonFormField<String>(
                  initialValue: _className,
                  isDense: true,
                  decoration: const InputDecoration(labelText: '按班级筛选'),
                  items: [
                    const DropdownMenuItem(value: null, child: Text('全部班级')),
                    ..._classes.map((c) => DropdownMenuItem(
                        value: c,
                        child: Text(c, overflow: TextOverflow.ellipsis))),
                  ],
                  onChanged: (v) => setState(() => _className = v),
                ),
              ),
              const SizedBox(width: 8),
              Expanded(
                flex: 2,
                child: TextField(
                  controller: _keywordCtrl,
                  decoration: const InputDecoration(
                      labelText: '姓名 / 手机号', isDense: true),
                  // 点搜索按钮不会触发 onSubmitted，必须同步 _keyword
                  onChanged: (v) => _keyword = v,
                  onSubmitted: (_) => _search(),
                ),
              ),
              const SizedBox(width: 8),
              IconButton.filled(
                onPressed: _loading ? null : _search,
                icon: const Icon(Icons.search),
                tooltip: '搜索',
              ),
            ]),
            const SizedBox(height: 8),
            Row(children: [
              const Text('角色'),
              const SizedBox(width: 12),
              Expanded(
                child: SegmentedButton<int>(
                  // BUG-03：批量添加的是花名册学生，role=3 是教师专属（服务端会 400 拒绝）
                  segments: const [
                    ButtonSegment(value: 0, label: Text('普通成员')),
                    ButtonSegment(value: 2, label: Text('社长')),
                  ],
                  selected: {_role},
                  onSelectionChanged: (v) => setState(() => _role = v.first),
                ),
              ),
            ]),
            const SizedBox(height: 8),
            if (_searched && _students.isNotEmpty)
              Row(children: [
                TextButton(
                  onPressed: () =>
                      setState(() => _selected.addAll(_students.map((s) => s.id))),
                  child: const Text('全选'),
                ),
                TextButton(
                  onPressed: () => setState(_selected.clear),
                  child: const Text('清空'),
                ),
                const Spacer(),
                Text('已选 ${_selected.length} 人',
                    style: const TextStyle(fontSize: 12)),
              ]),
            const SizedBox(height: 4),
            Expanded(
              child: _loading && _students.isEmpty
                  ? const LoadingView()
                  : !_searched
                      ? const Center(child: Text('选择班级或输入关键字后点击搜索'))
                      : _students.isEmpty
                          ? const Center(child: Text('没有匹配的学生'))
                          : ListView.builder(
                              controller: scrollController,
                              itemCount: _students.length,
                              itemBuilder: (_, i) {
                                final st = _students[i];
                                return CheckboxListTile(
                                  dense: true,
                                  value: _selected.contains(st.id),
                                  title: Text(st.realName),
                                  subtitle: Text('${st.className}'
                                      '${st.phone == null || st.phone!.isEmpty ? '' : ' · ${st.phone}'}'),
                                  onChanged: (v) => setState(() {
                                    if (v == true) {
                                      _selected.add(st.id);
                                    } else {
                                      _selected.remove(st.id);
                                    }
                                  }),
                                );
                              },
                            ),
            ),
            const SizedBox(height: 12),
            FilledButton(
              onPressed: _loading ? null : _submit,
              child: _loading
                  ? const SizedBox(
                      width: 20,
                      height: 20,
                      child: CircularProgressIndicator(strokeWidth: 2))
                  : Text('加入社团（${_selected.length} 人）'),
            ),
          ],
        ),
      ),
    );
  }
}
