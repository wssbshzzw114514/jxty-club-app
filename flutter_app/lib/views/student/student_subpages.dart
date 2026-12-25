// 学生端子页面：社团详情 / 活动详情 / 我的报名 / 我的考勤 / 请假申请 / 扫码签到
// Flutter 3.47 起弃用 material.dart 并建议改用独立包 material_ui；本项目未声明该依赖（非 SDK 内置），
// 保留 Flutter 内置 material.dart 以避免新增外部依赖与运行期/测试兼容风险。
// ignore: deprecated_member_use
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:go_router/go_router.dart';
import 'package:mobile_scanner/mobile_scanner.dart';
import 'package:permission_handler/permission_handler.dart';
import 'package:provider/provider.dart';

import '../../core/session.dart';
import '../../data/models/models.dart';
import '../../data/repositories/repositories.dart';
import '../../viewmodels/auth_view_model.dart';
import '../../viewmodels/manager_admin_viewmodels.dart';
import '../../viewmodels/student_viewmodels.dart';
import '../widgets/common.dart';
import '../v110/v110_pages.dart' show markdownBody;

/// 社团详情
class ClubDetailPage extends StatefulWidget {
  final int clubId;
  const ClubDetailPage({super.key, required this.clubId});

  @override
  State<ClubDetailPage> createState() => _ClubDetailPageState();
}

class _ClubDetailPageState extends State<ClubDetailPage> {
  Team? _team;
  bool _loading = true;
  String? _error;

  /// 平台管理员（教师/管理员账号）无需入社即可管理任意社团
  bool get _isPlatformAdmin => Session.userKind == 2;

  /// 当前用户是否能管理这个社团：管理员，或本人是该校社团的社长/指导教师
  bool get _canManageThisClub {
    if (_isPlatformAdmin) return true;
    final auth = context.read<AuthViewModel>();
    return auth.managedTeams.any((t) => t.teamId == widget.clubId);
  }

  void _openManager() {
    if (_team != null) {
      context.read<ManagerViewModel>().selectTeam(_team!);
    }
    context.push('/manager/manage');
  }

  void _openMembers() {
    if (_team != null) {
      context.read<ManagerViewModel>().selectTeam(_team!);
    }
    context.push('/manager/members');
  }

  @override
  void initState() {
    super.initState();
    _load();
  }

  Future<void> _load() async {
    try {
      _team = await Repos.club.teamDetail(widget.clubId);
    } catch (e) {
      _error = e.toString();
    }
    if (mounted) setState(() => _loading = false);
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(title: Text(_team?.teamName ?? '社团详情')),
      body: _loading
          ? const LoadingView()
          : _error != null && _team == null
              ? ErrorView(message: _error!, onRetry: _load)
              : _team == null
                  ? const ErrorView(message: '社团不存在')
                  : ListView(children: [
                      CoverImage(
                          url: _team!.cover,
                          fallbackText: _team!.teamName,
                          height: 200),
                      Padding(
                        padding: const EdgeInsets.all(16),
                        child: Column(
                          crossAxisAlignment: CrossAxisAlignment.start,
                          children: [
                            Row(children: [
                              Expanded(
                                child: Text(_team!.teamName,
                                    style: Theme.of(context)
                                        .textTheme
                                        .titleLarge),
                              ),
                              Chip(
                                  label: Text(
                                      _team!.categoryName ?? '未分类')),
                            ]),
                            Text('${_team!.memberCount} 名成员 · 创建于 ${_team!.createTime ?? '-'}',
                                style: Theme.of(context).textTheme.bodySmall),
                            // v1.10：服务端 v1.11.1 起按 member.role 实时反查
                            const SizedBox(height: 4),
                            Text('学生社长：${_team!.studentLeader ?? '无'} · 指导老师：${_team!.advisor ?? '无'}',
                                style: Theme.of(context).textTheme.bodySmall),
                            const SizedBox(height: 12),
                            Text(_team!.intro ?? '暂无简介'),
                            const SizedBox(height: 24),
                            // v1.3：联系社长按钮
                            OutlinedButton.icon(
                              onPressed: _contactPresident,
                              icon: const Icon(Icons.perm_phone_msg_outlined),
                              label: const Text('联系社长'),
                            ),
                            const SizedBox(height: 12),
                            // v1.7：管理员/社长直接给「进入管理」，普通学生才显示「申请加入」
                            if (_canManageThisClub) ...[
                              FilledButton.icon(
                                onPressed: _openManager,
                                icon: const Icon(Icons.tune),
                                label: Text(_isPlatformAdmin ? '管理该社团' : '进入管理端'),
                              ),
                              const SizedBox(height: 8),
                              OutlinedButton.icon(
                                onPressed: _openMembers,
                                icon: const Icon(Icons.groups_outlined),
                                label: const Text('成员管理'),
                              ),
                            ] else
                              FilledButton(
                                onPressed: () => _showJoinDialog(),
                                child: const Text('申请加入'),
                              ),
                          ],
                        ),
                      ),
                    ]),
    );
  }

  /// 联系社长：展示姓名+手机号，可一键拨号
  Future<void> _contactPresident() async {
    try {
      final contacts = await Repos.club.president(widget.clubId);
      if (!mounted) return;
      if (contacts.isEmpty) {
        showTip(context, '该社团暂无社长', error: true);
        return;
      }
      showDialog<void>(
        context: context,
        builder: (ctx) => AlertDialog(
          title: const Text('联系社长'),
          content: Column(
            mainAxisSize: MainAxisSize.min,
            children: contacts.map((c) {
              return ListTile(
                contentPadding: EdgeInsets.zero,
                leading: const Icon(Icons.person_outline),
                title: Text(c.realName),
                subtitle: Text(c.phone?.isNotEmpty == true ? c.phone! : '未填写手机号'),
                trailing: c.phone?.isNotEmpty == true
                    ? IconButton(
                        icon: const Icon(Icons.copy_outlined),
                        tooltip: '复制手机号',
                        onPressed: () => _copyPhone(c.phone!),
                      )
                    : null,
              );
            }).toList(),
          ),
          actions: [
            TextButton(
                onPressed: () => Navigator.pop(ctx), child: const Text('关闭')),
          ],
        ),
      );
    } catch (e) {
      if (mounted) showTip(context, e.toString(), error: true);
    }
  }

  Future<void> _copyPhone(String phone) async {
    await Clipboard.setData(ClipboardData(text: phone));
    if (mounted) showTip(context, '手机号已复制');
  }

  /// 申请加入：提交班级/姓名/联系方式/身份证号，等待社长审核
  Future<void> _showJoinDialog() async {
    // BUG-09/D14：登录已核验过姓名与手机号，直接带出，减少重复采集身份证
    final classNameCtrl = TextEditingController();
    final nameCtrl = TextEditingController(text: Session.nickname);
    final phoneCtrl = TextEditingController(
        text: (Session.profile['phone'] ?? '').toString());
    final idCardCtrl = TextEditingController();
    final ok = await showDialog<bool>(
      context: context,
      builder: (ctx) => AlertDialog(
        title: const Text('申请加入社团'),
        content: SingleChildScrollView(
          child: Column(
            mainAxisSize: MainAxisSize.min,
            children: [
              TextField(
                  controller: classNameCtrl,
                  decoration: const InputDecoration(labelText: '班级')),
              TextField(
                  controller: nameCtrl,
                  decoration: const InputDecoration(labelText: '姓名')),
              TextField(
                  controller: phoneCtrl,
                  keyboardType: TextInputType.phone,
                  decoration: const InputDecoration(labelText: '联系方式（手机号）')),
              TextField(
                  controller: idCardCtrl,
                  decoration: const InputDecoration(labelText: '身份证号')),
              const SizedBox(height: 8),
              Text('提交后请等待社长审核联系',
                  style: Theme.of(ctx).textTheme.bodySmall),
            ],
          ),
        ),
        actions: [
          TextButton(
              onPressed: () => Navigator.pop(ctx, false), child: const Text('取消')),
          FilledButton(
              onPressed: () => Navigator.pop(ctx, true), child: const Text('提交')),
        ],
      ),
    );
    if (ok == true && mounted) {
      try {
        await Repos.joinApply.submit(
          widget.clubId,
          classNameCtrl.text,
          nameCtrl.text,
          phoneCtrl.text,
          idCardCtrl.text,
        );
        if (mounted) showTip(context, '申请已提交，等待社长审核');
      } catch (e) {
        if (mounted) showTip(context, e.toString(), error: true);
      }
    }
  }
}

/// 活动详情：报名 / 取消报名
class ActivityDetailPage extends StatefulWidget {
  final int activityId;
  const ActivityDetailPage({super.key, required this.activityId});

  @override
  State<ActivityDetailPage> createState() => _ActivityDetailPageState();
}

class _ActivityDetailPageState extends State<ActivityDetailPage> {
  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addPostFrameCallback((_) {
      context.read<ActivityViewModel>().loadDetail(widget.activityId);
    });
  }

  @override
  Widget build(BuildContext context) {
    final vm = context.watch<ActivityViewModel>();
    final n = vm.detail;
    return Scaffold(
      appBar: AppBar(title: const Text('活动详情')),
      bottomNavigationBar: n == null
          ? null
          : SafeArea(
              child: Padding(
                padding: const EdgeInsets.all(12),
                child: FilledButton(
                  onPressed: () async {
                    final err = await vm.toggleSignup();
                    if (context.mounted) {
                      showTip(context,
                          err ?? (vm.isSignedUp ? '报名成功' : '已取消报名'),
                          error: err != null);
                    }
                  },
                  child: Text(vm.isSignedUp ? '取消报名' : '立即报名'),
                ),
              ),
            ),
      body: vm.loading
          ? const LoadingView()
          : n == null
              ? ErrorView(message: vm.error ?? '活动不存在', onRetry: () => vm.loadDetail(widget.activityId))
              : ListView(children: [
                  if (n.cover != null && n.cover!.isNotEmpty)
                    Image.network(n.cover!,
                        height: 180,
                        width: double.infinity,
                        fit: BoxFit.cover,
                        errorBuilder: (_, _, _) => const SizedBox.shrink()),
                  Padding(
                    padding: const EdgeInsets.all(16),
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Text(n.title,
                            style: Theme.of(context).textTheme.titleLarge),
                        const SizedBox(height: 8),
                        _infoRow(Icons.group_outlined, '社团', n.teamName ?? '-'),
                        _infoRow(Icons.schedule_outlined, '时间',
                            '${n.startTime ?? '-'} ~ ${n.endTime ?? '-'}'),
                        _infoRow(Icons.place_outlined, '地点', n.location ?? '-'),
                        const Divider(height: 24),
                        markdownBody(context, n.content),
                      ],
                    ),
                  ),
                ]),
    );
  }

  Widget _infoRow(IconData icon, String label, String value) => Padding(
        padding: const EdgeInsets.symmetric(vertical: 4),
        child: Row(children: [
          Icon(icon, size: 18),
          const SizedBox(width: 8),
          Text('$label：$value'),
        ]),
      );
}

/// 我的报名
class MySignupsPage extends StatefulWidget {
  const MySignupsPage({super.key});

  @override
  State<MySignupsPage> createState() => _MySignupsPageState();
}

class _MySignupsPageState extends State<MySignupsPage> {
  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addPostFrameCallback((_) {
      context.read<MySignupViewModel>().load();
    });
  }

  @override
  Widget build(BuildContext context) {
    final vm = context.watch<MySignupViewModel>();
    return Scaffold(
      appBar: AppBar(title: const Text('我的报名')),
      body: vm.loading
          ? const LoadingView()
          : vm.items.isEmpty
              ? const ErrorView(
                  message: '暂无报名记录', icon: Icons.event_busy_outlined)
              : ListView.builder(
                  itemCount: vm.items.length,
                  itemBuilder: (_, i) {
                    final s = vm.items[i];
                    return ListTile(
                      leading: const Icon(Icons.event_available_outlined),
                      title: Text(s.title),
                      subtitle: Text(s.createTime ?? ''),
                      trailing: const Chip(label: Text('已报名')),
                      onTap: () => context.push('/activity/${s.newsId}'),
                    );
                  },
                ),
    );
  }
}

/// 我的考勤记录（§2.4 /api/attendance/my）
class MyAttendancePage extends StatefulWidget {
  const MyAttendancePage({super.key});

  @override
  State<MyAttendancePage> createState() => _MyAttendancePageState();
}

class _MyAttendancePageState extends State<MyAttendancePage> {
  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addPostFrameCallback((_) {
      context.read<ProfileViewModel>().load();
    });
  }

  @override
  Widget build(BuildContext context) {
    final vm = context.watch<ProfileViewModel>();
    Color statusColor(int s) => s == 1
        ? Colors.green
        : s == 2
            ? Colors.orange
            : s == 3
                ? Colors.blue
                : Colors.red;
    return Scaffold(
      appBar: AppBar(title: const Text('我的考勤')),
      body: vm.loading
          ? const LoadingView()
          : vm.myAttendance.isEmpty
              ? const ErrorView(
                  message: '暂无考勤记录', icon: Icons.assignment_outlined)
              : ListView.builder(
                  itemCount: vm.myAttendance.length,
                  itemBuilder: (_, i) {
                    final r = vm.myAttendance[i];
                    return Card(
                      margin: const EdgeInsets.symmetric(
                          horizontal: 12, vertical: 6),
                      child: ListTile(
                        leading: Icon(Icons.fingerprint_outlined,
                            color: statusColor(r.status)),
                        title: Text(r.title ?? '考勤'),
                        subtitle: Text(
                            '${r.teamName ?? ''} · 签到 ${r.checkinTime ?? '-'}'),
                        trailing: Chip(
                          label: Text(r.statusLabel),
                          labelStyle:
                              TextStyle(color: statusColor(r.status)),
                        ),
                      ),
                    );
                  },
                ),
    );
  }
}

/// 请假申请（§2.5）
class LeaveApplyPage extends StatefulWidget {
  const LeaveApplyPage({super.key});

  @override
  State<LeaveApplyPage> createState() => _LeaveApplyPageState();
}

class _LeaveApplyPageState extends State<LeaveApplyPage> {
  Team? _team;
  DateTime? _start;
  DateTime? _end;
  final _reasonCtrl = TextEditingController();
  bool _submitting = false;

  Future<void> _pick(bool isStart) async {
    final now = DateTime.now();
    final picked = await showDatePicker(
      context: context,
      initialDate: now,
      firstDate: now.subtract(const Duration(days: 1)),
      lastDate: now.add(const Duration(days: 90)),
    );
    if (picked == null) return;
    if (!mounted) return;
    final time = await showTimePicker(context: context, initialTime: TimeOfDay.now());
    final dt = DateTime(picked.year, picked.month, picked.day,
        time?.hour ?? 12, time?.minute ?? 0);
    setState(() => isStart ? _start = dt : _end = dt);
  }

  String _fmt(DateTime d) =>
      '${d.year.toString().padLeft(4, '0')}-${d.month.toString().padLeft(2, '0')}-${d.day.toString().padLeft(2, '0')} ${d.hour.toString().padLeft(2, '0')}:${d.minute.toString().padLeft(2, '0')}:00';

  Future<void> _submit() async {
    if (_team == null || _start == null || _end == null || _reasonCtrl.text.isEmpty) {
      showTip(context, '请完整填写请假信息', error: true);
      return;
    }
    // BUG-10：结束时间必须晚于开始时间
    if (!_end!.isAfter(_start!)) {
      showTip(context, '结束时间必须晚于开始时间', error: true);
      return;
    }
    setState(() => _submitting = true);
    try {
      await Repos.leave.apply(
          _team!.id, _fmt(_start!), _fmt(_end!), _reasonCtrl.text.trim());
      if (mounted) {
        showTip(context, '请假申请已提交，等待审批');
        Navigator.pop(context);
      }
    } catch (e) {
      if (mounted) showTip(context, e.toString(), error: true);
    } finally {
      if (mounted) setState(() => _submitting = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    final vm = context.watch<ProfileViewModel>();
    return Scaffold(
      appBar: AppBar(title: const Text('请假申请')),
      body: ListView(padding: const EdgeInsets.all(16), children: [
        DropdownButtonFormField<int>(
          initialValue: _team?.id,
          decoration: const InputDecoration(labelText: '所属社团'),
          items: vm.myTeams
              .map((t) => DropdownMenuItem(value: t.id, child: Text(t.teamName)))
              .toList(),
          onChanged: (v) => setState(() =>
              _team = vm.myTeams.where((t) => t.id == v).firstOrNull),
        ),
        const SizedBox(height: 12),
        ListTile(
          contentPadding: EdgeInsets.zero,
          leading: const Icon(Icons.play_circle_outline),
          title: Text(_start == null ? '选择开始时间' : _fmt(_start!)),
          onTap: () => _pick(true),
        ),
        ListTile(
          contentPadding: EdgeInsets.zero,
          leading: const Icon(Icons.stop_circle_outlined),
          title: Text(_end == null ? '选择结束时间' : _fmt(_end!)),
          onTap: () => _pick(false),
        ),
        TextField(
          controller: _reasonCtrl,
          maxLines: 4,
          decoration: const InputDecoration(labelText: '请假原因'),
        ),
        const SizedBox(height: 16),
        FilledButton(
          onPressed: _submitting ? null : _submit,
          child: Text(_submitting ? '提交中…' : '提交申请'),
        ),
      ]),
    );
  }
}

/// 扫码签到：扫码 + 手动输入 6 位签到码（§2.4）
class ScanCheckinPage extends StatefulWidget {
  const ScanCheckinPage({super.key});

  @override
  State<ScanCheckinPage> createState() => _ScanCheckinPageState();
}

class _ScanCheckinPageState extends State<ScanCheckinPage> {
  final _codeCtrl = TextEditingController();
  MobileScannerController? _scanner;
  bool _granted = false;
  bool _handled = false;

  @override
  void initState() {
    super.initState();
    _requestPermission();
  }

  Future<void> _requestPermission() async {
    final status = await Permission.camera.request();
    if (mounted) {
      setState(() {
        _granted = status.isGranted;
        if (_granted) _scanner = MobileScannerController();
      });
    }
  }

  Future<void> _checkin(String raw) async {
    if (_handled) return;
    _handled = true;
    String? code;
    String? qrToken;
    if (raw.startsWith('attend://')) {
      qrToken = raw.substring('attend://'.length);
    } else {
      code = raw.trim();
    }
    final vm = context.read<CheckinViewModel>();
    await vm.checkin(code: code, qrToken: qrToken);
    if (mounted) {
      final result = vm.result;
      final error = vm.error;
      await showDialog(
        context: context,
        builder: (ctx) => AlertDialog(
          icon: Icon(
            result != null
                ? (result.status == 1 ? Icons.check_circle : Icons.watch_later)
                : Icons.error_outline,
            color: result != null
                ? (result.status == 1 ? Colors.green : Colors.orange)
                : Theme.of(ctx).colorScheme.error,
            size: 48,
          ),
          title: Text(result != null
              ? (result.status == 1 ? '签到成功（出勤）' : '签到成功（迟到）')
              : '签到失败'),
          content: Text(result != null
              ? '签到时间：${result.checkinTime}'
              : (error ?? '未知错误')),
          actions: [
            FilledButton(
                onPressed: () => Navigator.pop(ctx), child: const Text('好的')),
          ],
        ),
      );
      _handled = false;
    }
  }

  @override
  void dispose() {
    _scanner?.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(title: const Text('扫码签到')),
      body: Column(children: [
        Expanded(
          child: _granted && _scanner != null
              ? MobileScanner(
                  controller: _scanner,
                  onDetect: (capture) {
                    final raw = capture.barcodes.firstOrNull?.rawValue;
                    if (raw != null && raw.isNotEmpty) _checkin(raw);
                  },
                )
              : ErrorView(
                  message: _granted ? '相机初始化中…' : '需要相机权限才能扫码',
                  onRetry: _granted ? null : _requestPermission,
                  icon: Icons.no_photography_outlined),
        ),
        Padding(
          padding: const EdgeInsets.all(16),
          child: Row(children: [
            Expanded(
              child: TextField(
                controller: _codeCtrl,
                keyboardType: TextInputType.number,
                maxLength: 6,
                decoration: const InputDecoration(
                    labelText: '或输入 6 位签到码', counterText: ''),
              ),
            ),
            const SizedBox(width: 8),
            FilledButton(
              onPressed: () {
                if (_codeCtrl.text.trim().length == 6) {
                  _checkin(_codeCtrl.text.trim());
                } else {
                  showTip(context, '请输入 6 位签到码', error: true);
                }
              },
              child: const Text('签到'),
            ),
          ]),
        ),
      ]),
    );
  }
}

/// 我的社团列表：展示我加入的社团，支持申请退出（v1.3）
class MyClubsPage extends StatefulWidget {
  const MyClubsPage({super.key});

  @override
  State<MyClubsPage> createState() => _MyClubsPageState();
}

class _MyClubsPageState extends State<MyClubsPage> {
  List<Team> _teams = [];
  bool _loading = true;

  /// 平台管理员看的是"全部社团（可直接管理）"，普通用户看的是"我已加入的社团"
  bool get _isPlatformAdmin => Session.userKind == 2;

  @override
  void initState() {
    super.initState();
    _load();
  }

  Future<void> _load() async {
    setState(() => _loading = true);
    try {
      _teams = _isPlatformAdmin
          ? (await Repos.club.teamList(currentPage: 1)).records
          : await Repos.club.joinedTeams();
    } catch (_) {
      _teams = [];
    }
    if (mounted) setState(() => _loading = false);
  }

  Future<void> _quit(Team team) async {
    final ok = await showDialog<bool>(
      context: context,
      builder: (ctx) => AlertDialog(
        title: const Text('申请退出社团'),
        content: Text('确定申请退出「${team.teamName}」吗？提交后等待社长审核。'),
        actions: [
          TextButton(
              onPressed: () => Navigator.pop(ctx, false),
              child: const Text('取消')),
          FilledButton(
              onPressed: () => Navigator.pop(ctx, true),
              child: const Text('确认申请')),
        ],
      ),
    );
    if (ok == true && mounted) {
      try {
        await Repos.quitApply.submit(team.id);
        if (mounted) showTip(context, '退出申请已提交，等待审核');
      } catch (e) {
        if (mounted) showTip(context, e.toString(), error: true);
      }
    }
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(title: Text(_isPlatformAdmin ? '全部社团（可直管）' : '我的社团')),
      body: _loading
          ? const LoadingView()
          : _teams.isEmpty
              ? ErrorView(
                  message: _isPlatformAdmin ? '还没有社团，可到后台创建' : '暂未加入社团',
                  icon: Icons.groups_outlined)
              : ListView.separated(
                  itemCount: _teams.length,
                  separatorBuilder: (_, _) => const Divider(height: 1),
                  itemBuilder: (context, i) {
                    final team = _teams[i];
                    return ListTile(
                      leading: const Icon(Icons.groups_outlined),
                      title: Text(team.teamName),
                      subtitle: Text(team.categoryName ?? '未分类'),
                      // v1.4：点进查看成员（不含联系方式）
                      onTap: () =>
                          context.push('/club/${team.id}/members'),
                      trailing: _isPlatformAdmin
                          ? TextButton(
                              onPressed: () {
                                context.read<ManagerViewModel>().selectTeam(team);
                                context.push('/manager/members');
                              },
                              child: const Text('管理'),
                            )
                          : TextButton(
                              onPressed: () => _quit(team),
                              child: const Text('申请退出'),
                            ),
                    );
                  },
                ),
    );
  }
}

/// 社团成员列表（学生视角，v1.4）：可查看成员与身份，不展示联系方式
class ClubMembersPage extends StatefulWidget {
  final int clubId;
  const ClubMembersPage({super.key, required this.clubId});

  @override
  State<ClubMembersPage> createState() => _ClubMembersPageState();
}

class _ClubMembersPageState extends State<ClubMembersPage> {
  List<Member> _members = [];
  bool _loading = true;

  @override
  void initState() {
    super.initState();
    _load();
  }

  Future<void> _load() async {
    setState(() => _loading = true);
    try {
      _members = await Repos.club.members(widget.clubId);
    } catch (_) {
      _members = [];
    }
    if (mounted) setState(() => _loading = false);
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(title: const Text('社团成员')),
      body: _loading
          ? const LoadingView()
          : _members.isEmpty
              ? const ErrorView(message: '暂无成员', icon: Icons.groups_outlined)
              : RefreshIndicator(
                  onRefresh: _load,
                  child: ListView.separated(
                    itemCount: _members.length,
                    separatorBuilder: (_, _) => const Divider(height: 1),
                    itemBuilder: (_, i) {
                      final m = _members[i];
                      return ListTile(
                        leading: CircleAvatar(
                            child: Text(m.nickName.characters.first)),
                        title: Text(m.nickName),
                        // 学生不可见联系方式，仅展示身份
                        trailing: Text(m.roleLabel),
                      );
                    },
                  ),
                ),
    );
  }
}

/// v1.12 BUG-01：我的请假记录（复用 /api/leave/my）
class MyLeaveRecordsPage extends StatefulWidget {
  const MyLeaveRecordsPage({super.key});

  @override
  State<MyLeaveRecordsPage> createState() => _MyLeaveRecordsPageState();
}

class _MyLeaveRecordsPageState extends State<MyLeaveRecordsPage> {
  List<LeaveRequest> _rows = [];
  bool _loading = true;
  String? _error;

  @override
  void initState() {
    super.initState();
    _load();
  }

  Future<void> _load() async {
    try {
      final rows = await Repos.leave.my();
      if (mounted) setState(() => _rows = rows);
    } catch (e) {
      if (mounted) setState(() => _error = e.toString());
    } finally {
      if (mounted) setState(() => _loading = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(title: const Text('我的请假记录')),
      floatingActionButton: FloatingActionButton(
        onPressed: () => context.push('/leave/apply'),
        tooltip: '发起请假',
        child: const Icon(Icons.add),
      ),
      body: _loading
          ? const Center(child: CircularProgressIndicator())
          : _error != null
              ? Center(child: Text('加载失败：$_error'))
              : _rows.isEmpty
                  ? const Center(child: Text('暂无请假记录'))
                  : ListView.builder(
                      itemCount: _rows.length,
                      itemBuilder: (_, i) {
                        final r = _rows[i];
                        return ListTile(
                          title: Text('${r.teamName ?? '社团'} · ${r.statusLabel}'),
                          subtitle: Text('${r.startTime} 至 ${r.endTime}\n${r.reason}'
                              '${r.comment == null || r.comment!.isEmpty ? '' : '\n审批意见：${r.comment}'}'),
                          isThreeLine: true,
                        );
                      },
                    ),
    );
  }
}
