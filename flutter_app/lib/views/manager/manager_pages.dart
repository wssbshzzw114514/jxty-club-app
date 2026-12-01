// 教师&社长端子页面：成员管理 / 活动管理 / 报名名单 / 请假审批 / 报表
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
  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addPostFrameCallback((_) {
      context.read<ManagerViewModel>().loadMembers();
    });
  }

  Future<void> _addMember() async {
    final ctrl = TextEditingController();
    final ok = await showDialog<bool>(
      context: context,
      builder: (ctx) => AlertDialog(
        title: const Text('添加成员'),
        content: TextField(
            controller: ctrl,
            keyboardType: TextInputType.number,
            decoration: const InputDecoration(labelText: '用户 ID')),
        actions: [
          TextButton(
              onPressed: () => Navigator.pop(ctx, false),
              child: const Text('取消')),
          FilledButton(
              onPressed: () => Navigator.pop(ctx, true),
              child: const Text('添加')),
        ],
      ),
    );
    if (ok == true && mounted) {
      final vm = context.read<ManagerViewModel>();
      final err = await _add(vm, int.tryParse(ctrl.text.trim()) ?? 0);
      if (mounted) showTip(context, err ?? '已添加', error: err != null);
    }
  }

  Future<String?> _add(ManagerViewModel vm, int userId) async {
    if (userId <= 0 || vm.currentTeam == null) return '请输入有效用户 ID';
    try {
      await Repos.club.addMember(vm.currentTeam!.id, userId);
      await vm.loadMembers();
      return null;
    } catch (e) {
      return e.toString();
    }
  }

  @override
  Widget build(BuildContext context) {
    final vm = context.watch<ManagerViewModel>();
    return Scaffold(
      appBar: AppBar(title: Text('成员管理 · ${vm.currentTeam?.teamName ?? ''}')),
      floatingActionButton: FloatingActionButton(
        onPressed: _addMember,
        child: const Icon(Icons.person_add_alt),
      ),
      body: ListView.builder(
        itemCount: vm.members.length,
        itemBuilder: (_, i) {
          final m = vm.members[i];
          return ListTile(
            leading: CircleAvatar(child: Text(m.nickName.characters.first)),
            title: Text(m.nickName),
            subtitle: Text('加入于 ${m.joinTime ?? '-'}'),
            trailing: Row(mainAxisSize: MainAxisSize.min, children: [
              RoleChip(role: m.role),
              PopupMenuButton<String>(
                onSelected: (v) async {
                  String? err;
                  if (v == 'remove') {
                    err = await vm.removeMember(m.userId);
                  }
                  if (context.mounted) {
                    showTip(context, err ?? '操作成功', error: err != null);
                  }
                },
                itemBuilder: (_) => const [
                  PopupMenuItem(value: 'remove', child: Text('移除成员')),
                ],
              ),
            ]),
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
              trailing: FilledButton.tonal(
                onPressed: () =>
                    showTip(context, '已核销 ${m.nickName}（联调期接入）'),
                child: const Text('核销'),
              ),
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
      appBar: AppBar(title: const Text('报表查询')),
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
    final buf = StringBuffer();
    buf.writeln('姓名,应到,实到,缺勤,迟到,请假,出勤率');
    for (final it in d.items) {
      buf.writeln(
          '${it.nickName},${it.shouldAttend},${it.attended},${it.absent},${it.late},${it.leave},${it.rate}%');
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
