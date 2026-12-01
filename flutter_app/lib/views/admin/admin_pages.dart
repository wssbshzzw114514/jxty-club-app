// 管理员端：工作台 / 教师管理 / 花名册 / 更多（配置、报表周期、审批、报表总览）
import 'package:file_picker/file_picker.dart';
import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';
import 'package:provider/provider.dart';

import '../../core/session.dart';
import '../../data/models/models.dart';
import '../../viewmodels/manager_admin_viewmodels.dart';
import '../../viewmodels/student_viewmodels.dart';
import '../student/student_tabs.dart';
import '../widgets/common.dart';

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
    return Scaffold(
      appBar: AppBar(title: const Text('工作台')),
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
                                  if (context.mounted) showTip(context, '已通过');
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
          padding: const EdgeInsets.all(12),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            mainAxisAlignment: MainAxisAlignment.center,
            children: [
              Icon(icon,
                  size: 20, color: Theme.of(context).colorScheme.primary),
              const Spacer(),
              Text('$value', style: Theme.of(context).textTheme.headlineSmall),
              Text(label, style: Theme.of(context).textTheme.bodySmall),
            ],
          ),
        ),
      );
}

/// 社团与分类 Tab（管理员）：复用社团浏览组件
class AdminTeamsTab extends StatefulWidget {
  const AdminTeamsTab({super.key});

  @override
  State<AdminTeamsTab> createState() => _AdminTeamsTabState();
}

class _AdminTeamsTabState extends State<AdminTeamsTab> {
  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addPostFrameCallback((_) {
      context.read<ClubBrowseViewModel>().init();
    });
  }

  @override
  Widget build(BuildContext context) => const ClubsTab();
}

/// 教师管理（§2.3）
class TeacherManagePage extends StatefulWidget {
  const TeacherManagePage({super.key});

  @override
  State<TeacherManagePage> createState() => _TeacherManagePageState();
}

class _TeacherManagePageState extends State<TeacherManagePage> {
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

  @override
  Widget build(BuildContext context) {
    final vm = context.watch<TeacherViewModel>();
    return Scaffold(
      appBar: AppBar(title: const Text('教师管理')),
      floatingActionButton: FloatingActionButton(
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
                      return ListTile(
                        leading:
                            CircleAvatar(child: Text(t.realName.characters.first)),
                        title: Text(t.realName),
                        subtitle: Text('${t.username} · ${t.phone ?? '-'}'),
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
  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addPostFrameCallback((_) {
      context.read<RosterViewModel>().init();
    });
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
    // 模板下载走 /api/roster/template（浏览器/下载器打开）
    showTip(context, '模板下载：/api/roster/template（联调期接入下载）');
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
    return Scaffold(
      appBar: AppBar(title: const Text('花名册')),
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
                  value: vm.selectedSemester,
                  items: RosterViewModel.semesters
                      .map((s) => DropdownMenuItem(value: s, child: Text(s)))
                      .toList(),
                  onChanged: (v) {
                    if (v != null) vm.selectSemester(v);
                  },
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
                        return ListTile(
                          leading: CircleAvatar(
                              child: Text(s.realName.characters.first)),
                          title: Text(s.realName),
                          subtitle: Text(s.className),
                          trailing: FilledButton.tonal(
                            onPressed: () => vm.toggle(s),
                            child: Text(s.status == 1 ? '停用' : '启用'),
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
      if (Session.hasPermission('report'))
        _entry(context, Icons.insights_outlined, '签到数据总览（全社团报表）', '生成并查看考勤报表',
            '/admin/reports'),
      if (Session.hasPermission('config'))
        _entry(context, Icons.settings_outlined, '软件自定义', '轮播图、公告跑马灯、欢迎语',
            '/admin/config'),
      if (Session.hasPermission('config'))
        _entry(context, Icons.schedule_outlined, '报表周期配置', 'cron 与周期类型',
            '/admin/report-schedule'),
    ];
    return Scaffold(
      appBar: AppBar(title: const Text('更多')),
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
                                        showTip(context, '已通过');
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
      appBar: AppBar(title: const Text('签到数据总览')),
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
                          title: Text(r.teamName),
                          subtitle:
                              Text('${r.periodStart} ~ ${r.periodEnd}'),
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
