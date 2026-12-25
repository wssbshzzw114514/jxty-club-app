// 考勤中心：发起场次 / 历史场次 / 场次页（二维码、签到码、手动点名、实时名单）
import 'dart:async';

// Flutter 3.47 起弃用 material.dart 并建议改用独立包 material_ui；本项目未声明该依赖（非 SDK 内置），
// 保留 Flutter 内置 material.dart 以避免新增外部依赖与运行期/测试兼容风险。
// ignore: deprecated_member_use
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:go_router/go_router.dart';
import 'package:provider/provider.dart';
import 'package:qr_flutter/qr_flutter.dart';

import '../../data/models/models.dart';
import '../../viewmodels/manager_admin_viewmodels.dart';
import '../widgets/common.dart';

/// 考勤中心：历史场次列表 + 发起新场次
class AttendanceCenterPage extends StatefulWidget {
  const AttendanceCenterPage({super.key});

  @override
  State<AttendanceCenterPage> createState() => _AttendanceCenterPageState();
}

class _AttendanceCenterPageState extends State<AttendanceCenterPage> {
  /// v2.2.2 F-05：发起场次串行锁，防止连点创建多个场次
  bool _creating = false;

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addPostFrameCallback((_) => _load());
  }

  void _load() {
    final teamId = context.read<ManagerViewModel>().currentTeam?.id;
    if (teamId != null) {
      context.read<AttendanceViewModel>().loadHistory(teamId);
    }
  }

  Future<void> _create() async {
    if (_creating) return;
    setState(() => _creating = true);
    try {
      await _createInner();
    } finally {
      if (mounted) setState(() => _creating = false);
    }
  }

  Future<void> _createInner() async {
    final vm = context.read<AttendanceViewModel>();
    final teamId = context.read<ManagerViewModel>().currentTeam?.id;
    if (teamId == null) {
      showTip(context, '请先在"管理"页选择社团', error: true);
      return;
    }
    final titleCtrl = TextEditingController();
    var minutes = 15;
    var lateMinutes = 5;
    final ok = await showDialog<bool>(
      context: context,
      builder: (ctx) => StatefulBuilder(
        builder: (ctx, setD) => AlertDialog(
          title: const Text('发起考勤场次'),
          content: Column(mainAxisSize: MainAxisSize.min, children: [
            TextField(
                controller: titleCtrl,
                decoration: const InputDecoration(labelText: '场次标题')),
            const SizedBox(height: 8),
            DropdownButtonFormField<int>(
              initialValue: minutes,
              decoration: const InputDecoration(labelText: '签到时长（分钟）'),
              items: [5, 10, 15, 30, 45, 60]
                  .map((m) => DropdownMenuItem(value: m, child: Text('$m 分钟')))
                  .toList(),
              onChanged: (v) => setD(() => minutes = v ?? 15),
            ),
            const SizedBox(height: 8),
            DropdownButtonFormField<int>(
              initialValue: lateMinutes,
              decoration: const InputDecoration(labelText: '迟到线（分钟后算迟到）'),
              items: [0, 3, 5, 10, 15]
                  .map((m) => DropdownMenuItem(value: m, child: Text('$m 分钟')))
                  .toList(),
              onChanged: (v) => setD(() => lateMinutes = v ?? 5),
            ),
          ]),
          actions: [
            TextButton(
                onPressed: () => Navigator.pop(ctx, false),
                child: const Text('取消')),
            FilledButton(
                onPressed: () => Navigator.pop(ctx, true),
                child: const Text('发起')),
          ],
        ),
      ),
    );
    if (ok == true && mounted) {
      final err = await vm.createSession(
          teamId, titleCtrl.text.trim().isEmpty ? '考勤' : titleCtrl.text.trim(),
          minutes, lateMinutes);
      if (!mounted) return;
      if (err != null) {
        showTip(context, err, error: true);
      } else if (vm.current != null) {
        context.push('/manager/session/${vm.current!.id}');
      }
    }
  }

  @override
  Widget build(BuildContext context) {
    final vm = context.watch<AttendanceViewModel>();
    final team = context.watch<ManagerViewModel>().currentTeam;
    return Scaffold(
      appBar: AppBar(title: Text('考勤中心 · ${team?.teamName ?? ''}')),
      floatingActionButton: FloatingActionButton.extended(
        onPressed: _creating ? null : _create,
        icon: const Icon(Icons.play_arrow),
        label: Text(_creating ? '发起中...' : '发起场次'),
      ),
      body: vm.loading
          ? const LoadingView()
          : vm.history.isEmpty
              ? const ErrorView(
                  message: '暂无历史场次', icon: Icons.history_edu_outlined)
              : RefreshIndicator(
                  onRefresh: () async => _load(),
                  child: ListView.builder(
                    padding: const EdgeInsets.all(12),
                    itemCount: vm.history.length,
                    itemBuilder: (_, i) {
                      final s = vm.history[i];
                      return Card(
                        child: ListTile(
                          leading: Icon(
                            s.status == 1
                                ? Icons.radio_button_checked
                                : Icons.check_circle_outline,
                            color: s.status == 1 ? Colors.green : null,
                          ),
                          title: Text(s.title),
                          subtitle: Text(
                              '签到码 ${s.code} · ${s.startTime ?? ''} ~ ${s.expireTime ?? ''}'),
                          trailing: const Icon(Icons.chevron_right),
                          onTap: () => context.push('/manager/session/${s.id}'),
                        ),
                      );
                    },
                  ),
                ),
    );
  }
}

/// 场次页：二维码 / 签到码 / 手动点名 / 实时名单，倒计时按 serverTime 校准
class SessionPage extends StatefulWidget {
  final int sessionId;
  const SessionPage({super.key, required this.sessionId});

  @override
  State<SessionPage> createState() => _SessionPageState();
}

class _SessionPageState extends State<SessionPage> {
  Timer? _timer;
  Duration _offset = Duration.zero; // 服务端时间 - 本地时间
  Duration _remain = Duration.zero;
  /// v2.2.2 F-05：结束场次与手动点名串行锁，防止连点重复提交
  bool _closing = false;
  int? _markingUserId;

  static DateTime? _parseTime(String? s) {
    if (s == null || s.isEmpty) return null;
    try {
      return DateTime.parse(s.replaceFirst(' ', 'T'));
    } catch (_) {
      return null;
    }
  }

  @override
  void initState() {
    super.initState();
    _refresh();
    _timer = Timer.periodic(const Duration(seconds: 1), (_) => _tick());
  }

  Future<void> _refresh() async {
    final vm = context.read<AttendanceViewModel>();
    await vm.loadDetail(widget.sessionId);
    final detail = vm.detail;
    if (detail != null && mounted) {
      final server = _parseTime(detail.serverTime);
      if (server != null) {
        setState(() => _offset = server.difference(DateTime.now()));
      }
    }
    _tick();
  }

  void _tick() {
    final detail = context.read<AttendanceViewModel>().detail;
    final expire = _parseTime(detail?.session.expireTime);
    if (expire == null || !mounted) return;
    // setState 前捕获归零前状态，倒计时刚归零时刷新详情以同步服务端场次状态
    final wasActive = _remain > Duration.zero;
    final serverNow = DateTime.now().add(_offset);
    final remain = expire.difference(serverNow);
    if (remain != _remain) {
      setState(() => _remain = remain);
    }
    if (wasActive && remain <= Duration.zero) {
      _refresh();
    }
  }

  /// 场次是否仍处于可签到/可点名状态
  bool _isActive(SessionDetail detail) =>
      detail.session.status == 1 && _remain > Duration.zero;

  Future<void> _close() async {
    if (_closing) return;
    setState(() => _closing = true);
    try {
      final err = await context.read<AttendanceViewModel>().close();
      if (!mounted) return;
      showTip(context, err ?? '场次已结束', error: err != null);
    } finally {
      if (mounted) setState(() => _closing = false);
    }
  }

  Future<void> _onMark(int userId, int status) async {
    if (_markingUserId != null) return;
    setState(() => _markingUserId = userId);
    try {
      final err =
          await context.read<AttendanceViewModel>().manualMark(userId, status);
      if (!mounted) return;
      if (err != null) showTip(context, err, error: true);
    } finally {
      if (mounted) setState(() => _markingUserId = null);
    }
  }

  @override
  void dispose() {
    _timer?.cancel();
    super.dispose();
  }

  String get _remainText {
    if (_remain.isNegative) return '已结束';
    final m = _remain.inMinutes.toString().padLeft(2, '0');
    final s = (_remain.inSeconds % 60).toString().padLeft(2, '0');
    return '$m:$s';
  }

  @override
  Widget build(BuildContext context) {
    final vm = context.watch<AttendanceViewModel>();
    final detail = vm.detail;
    final active = detail != null && _isActive(detail);
    return Scaffold(
      appBar: AppBar(
        title: Text(detail?.session.title ?? '考勤场次'),
        actions: [
          if (active)
            TextButton(
              onPressed: _closing ? null : _close,
              child: Text(_closing ? '结束中...' : '结束场次'),
            ),
        ],
      ),
      body: vm.loading && detail == null
          ? const LoadingView()
          : detail == null
              ? ErrorView(message: vm.error ?? '场次不存在', onRetry: _refresh)
              : DefaultTabController(
                  length: 4,
                  child: Column(children: [
                    Padding(
                      padding: const EdgeInsets.all(12),
                      child: Row(
                        mainAxisAlignment: MainAxisAlignment.center,
                        children: [
                          Icon(
                            active ? Icons.timer_outlined : Icons.check_circle_outline,
                            size: 20,
                          ),
                          const SizedBox(width: 6),
                          Text(
                            active ? '剩余 $_remainText' : '场次已结束',
                            style: Theme.of(context).textTheme.titleMedium,
                          ),
                        ],
                      ),
                    ),
                    const TabBar(tabs: [
                      Tab(text: '二维码', icon: Icon(Icons.qr_code_2)),
                      Tab(text: '签到码', icon: Icon(Icons.pin_outlined)),
                      Tab(text: '手动点名', icon: Icon(Icons.how_to_reg_outlined)),
                      Tab(text: '实时名单', icon: Icon(Icons.groups_outlined)),
                    ]),
                    Expanded(
                      child: TabBarView(children: [
                        _QrTab(detail: detail, active: active),
                        _CodeTab(code: detail.session.code, active: active),
                        _ManualTab(
                          detail: detail,
                          ended: !active,
                          markingUserId: _markingUserId,
                          onMark: _onMark,
                        ),
                        _LiveTab(detail: detail, onRefresh: _refresh),
                      ]),
                    ),
                  ]),
                ),
    );
  }
}

class _QrTab extends StatelessWidget {
  final SessionDetail detail;
  final bool active;
  const _QrTab({required this.detail, required this.active});

  @override
  Widget build(BuildContext context) {
    if (!active) {
      return const ErrorView(
          message: '场次已结束，二维码已失效', icon: Icons.qr_code_2);
    }
    final qrToken = detail.session.qrToken ?? '';
    return Center(
      child: Column(mainAxisSize: MainAxisSize.min, children: [
        Card(
          elevation: 4,
          child: Padding(
            padding: const EdgeInsets.all(16),
            child: QrImageView(
              data: 'attend://$qrToken',
              size: 240,
              backgroundColor: Colors.white,
            ),
          ),
        ),
        const SizedBox(height: 12),
        const Text('学生使用 APP 扫码即可签到'),
      ]),
    );
  }
}

class _CodeTab extends StatelessWidget {
  final String code;
  final bool active;
  const _CodeTab({required this.code, required this.active});

  @override
  Widget build(BuildContext context) {
    if (!active) {
      return const ErrorView(
          message: '场次已结束，签到码已失效', icon: Icons.pin_outlined);
    }
    return Center(
        child: Column(mainAxisSize: MainAxisSize.min, children: [
          Text('6 位签到码', style: Theme.of(context).textTheme.titleMedium),
          const SizedBox(height: 12),
          SelectableText(
            code,
            style: const TextStyle(
                fontSize: 64, fontWeight: FontWeight.bold, letterSpacing: 12),
          ),
          const SizedBox(height: 12),
          FilledButton.tonalIcon(
            onPressed: () async {
              await Clipboard.setData(ClipboardData(text: code));
              if (context.mounted) showTip(context, '已复制签到码');
            },
            icon: const Icon(Icons.copy_outlined),
            label: const Text('复制'),
          ),
        ]),
      );
  }
}

class _ManualTab extends StatelessWidget {
  final SessionDetail detail;
  final bool ended;
  final int? markingUserId;
  final Future<void> Function(int userId, int status) onMark;
  const _ManualTab({
    required this.detail,
    required this.ended,
    required this.markingUserId,
    required this.onMark,
  });

  @override
  Widget build(BuildContext context) => ListView.builder(
        itemCount: detail.members.length,
        itemBuilder: (_, i) {
          final m = detail.members[i];
          final busy = markingUserId != null;
          final disabled = ended || busy;
          return ListTile(
            leading: CircleAvatar(child: Text(m.nickName.characters.first)),
            title: Text(m.nickName),
            subtitle: Text(m.checked ? '已签（${m.checkinTime ?? ''}）' : '未签到'),
            trailing: m.checked
                ? Chip(
                    label: Text(m.status == 3
                        ? '请假'
                        : m.status == 2
                            ? '迟到'
                            : '出勤'),
                    labelStyle: TextStyle(
                        color: m.status == 3
                            ? Colors.purple
                            : m.status == 2
                                ? Colors.orange
                                : Colors.green),
                  )
                : Row(mainAxisSize: MainAxisSize.min, children: [
                    TextButton(
                      onPressed: disabled
                          ? null
                          : () => onMark(m.userId, 1),
                      child: Text(markingUserId == m.userId ? '提交中' : '出勤'),
                    ),
                    TextButton(
                      onPressed: disabled
                          ? null
                          : () => onMark(m.userId, 2),
                      child: const Text('迟到'),
                    ),
                    // v1.12 BUG-01：手动点名补上「请假」，与 attendanceBadge 3 对齐
                    TextButton(
                      onPressed: disabled
                          ? null
                          : () => onMark(m.userId, 3),
                      child: const Text('请假'),
                    ),
                  ]),
          );
        },
      );
}

/// 实时名单：已签 / 未签，进入本 Tab 时每 5 秒刷新
class _LiveTab extends StatefulWidget {
  final SessionDetail detail;
  final Future<void> Function() onRefresh;
  const _LiveTab({required this.detail, required this.onRefresh});

  @override
  State<_LiveTab> createState() => _LiveTabState();
}

class _LiveTabState extends State<_LiveTab> {
  Timer? _timer;

  @override
  void initState() {
    super.initState();
    _timer = Timer.periodic(const Duration(seconds: 5), (_) {
      if (mounted) widget.onRefresh();
    });
  }

  @override
  void dispose() {
    _timer?.cancel();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final members = widget.detail.members;
    final checked = members.where((m) => m.checked).toList();
    final unchecked = members.where((m) => !m.checked).toList();
    return ListView(padding: const EdgeInsets.all(12), children: [
      Text('已签到 ${checked.length} / ${members.length}',
          style: Theme.of(context).textTheme.titleSmall),
      ...checked.map((m) => ListTile(
            dense: true,
            leading: const Icon(Icons.check_circle, color: Colors.green, size: 20),
            title: Text(m.nickName),
            subtitle: Text('${m.checkinTime ?? ''} · ${m.method ?? ''}'),
            trailing: Text(m.status == 2 ? '迟到' : '出勤'),
          )),
      const Divider(),
      Text('未签到 ${unchecked.length}',
          style: Theme.of(context).textTheme.titleSmall),
      ...unchecked.map((m) => ListTile(
            dense: true,
            leading: Icon(Icons.radio_button_unchecked,
                size: 20, color: Theme.of(context).colorScheme.outline),
            title: Text(m.nickName),
          )),
    ]);
  }
}
