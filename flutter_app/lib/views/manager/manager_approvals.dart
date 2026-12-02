// v1.3 社长/教师端：加入申请审批 + 退出申请审批
import 'package:flutter/material.dart';
import 'package:provider/provider.dart';

import '../../core/session.dart';
import '../../data/models/models.dart';
import '../../data/repositories/repositories.dart';
import '../../viewmodels/manager_admin_viewmodels.dart';
import '../widgets/common.dart';

/// 加入社团申请审批
class JoinApprovalPage extends StatefulWidget {
  const JoinApprovalPage({super.key});

  @override
  State<JoinApprovalPage> createState() => _JoinApprovalPageState();
}

class _JoinApprovalPageState extends State<JoinApprovalPage> {
  List<JoinApply> _items = [];
  bool _loading = true;

  @override
  void initState() {
    super.initState();
    _load();
  }

  Future<void> _load() async {
    setState(() => _loading = true);
    try {
      // 管理员/超管无需选择社团，直接拉取全部待审申请
      final isAdmin = Session.userKind == 2;
      final teamId =
          isAdmin ? null : context.read<ManagerViewModel>().currentTeam?.id;
      _items = await Repos.joinApply.list(teamId: teamId, status: 0);
    } catch (_) {
      _items = [];
    }
    if (mounted) setState(() => _loading = false);
  }

  @override
  Widget build(BuildContext context) {
    final isAdmin = Session.userKind == 2;
    final team = context.read<ManagerViewModel>().currentTeam;
    final needTeam = !isAdmin && team == null;
    return Scaffold(
      appBar: AppBar(title: const Text('加入审批')),
      body: _loading
          ? const LoadingView()
          : needTeam
              ? const ErrorView(message: '请先在社团管理页选择社团', icon: Icons.manage_accounts_outlined)
              : _items.isEmpty
                  ? const ErrorView(
                      message: '暂无待审批的入团申请',
                      icon: Icons.person_add_alt_outlined)
                  : RefreshIndicator(
                      onRefresh: _load,
                      child: ListView.builder(
                        padding: const EdgeInsets.all(12),
                        itemCount: _items.length,
                        itemBuilder: (_, i) {
                          final a = _items[i];
                          return Card(
                            child: Padding(
                              padding: const EdgeInsets.all(12),
                              child: Column(
                                crossAxisAlignment: CrossAxisAlignment.start,
                                children: [
                                  Row(children: [
                                    Expanded(
                                      child: Text('${a.realName}（${a.className}）',
                                          style: Theme.of(context)
                                              .textTheme
                                              .titleSmall),
                                    ),
                                    Text(a.teamName),
                                  ]),
                                  const SizedBox(height: 4),
                                  Text('手机号：${a.phone}'),
                                  Text('身份证：${a.idCardMask}'),
                                  const SizedBox(height: 8),
                                  Row(
                                    mainAxisAlignment: MainAxisAlignment.end,
                                    children: [
                                      OutlinedButton(
                                        onPressed: () async {
                                          await Repos.joinApply.reject(a.id);
                                          if (context.mounted) {
                                            showTip(context, '已驳回');
                                            _load();
                                          }
                                        },
                                        child: const Text('驳回'),
                                      ),
                                      const SizedBox(width: 8),
                                      FilledButton(
                                        onPressed: () async {
                                          await Repos.joinApply.approve(a.id);
                                          if (context.mounted) {
                                            showTip(context, '已通过');
                                            _load();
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

/// 退出社团申请审批
class QuitApprovalPage extends StatefulWidget {
  const QuitApprovalPage({super.key});

  @override
  State<QuitApprovalPage> createState() => _QuitApprovalPageState();
}

class _QuitApprovalPageState extends State<QuitApprovalPage> {
  List<QuitApply> _items = [];
  bool _loading = true;

  @override
  void initState() {
    super.initState();
    _load();
  }

  Future<void> _load() async {
    setState(() => _loading = true);
    try {
      // 管理员/超管无需选择社团，直接拉取全部待审申请
      final isAdmin = Session.userKind == 2;
      final teamId =
          isAdmin ? null : context.read<ManagerViewModel>().currentTeam?.id;
      _items = await Repos.quitApply.list(teamId: teamId, status: 0);
    } catch (_) {
      _items = [];
    }
    if (mounted) setState(() => _loading = false);
  }

  @override
  Widget build(BuildContext context) {
    final isAdmin = Session.userKind == 2;
    final team = context.read<ManagerViewModel>().currentTeam;
    final needTeam = !isAdmin && team == null;
    return Scaffold(
      appBar: AppBar(title: const Text('退出审批')),
      body: _loading
          ? const LoadingView()
          : needTeam
              ? const ErrorView(message: '请先在社团管理页选择社团', icon: Icons.manage_accounts_outlined)
              : _items.isEmpty
                  ? const ErrorView(
                      message: '暂无待审批的退团申请',
                      icon: Icons.logout_outlined)
                  : RefreshIndicator(
                      onRefresh: _load,
                      child: ListView.builder(
                        padding: const EdgeInsets.all(12),
                        itemCount: _items.length,
                        itemBuilder: (_, i) {
                          final a = _items[i];
                          return Card(
                            child: Padding(
                              padding: const EdgeInsets.all(12),
                              child: Column(
                                crossAxisAlignment: CrossAxisAlignment.start,
                                children: [
                                  Row(children: [
                                    Expanded(
                                      child: Text(a.realName,
                                          style: Theme.of(context)
                                              .textTheme
                                              .titleSmall),
                                    ),
                                    Text(a.teamName),
                                  ]),
                                  const SizedBox(height: 4),
                                  if (a.reason?.isNotEmpty == true)
                                    Text('原因：${a.reason}'),
                                  const SizedBox(height: 8),
                                  Row(
                                    mainAxisAlignment: MainAxisAlignment.end,
                                    children: [
                                      OutlinedButton(
                                        onPressed: () async {
                                          await Repos.quitApply.reject(a.id);
                                          if (context.mounted) {
                                            showTip(context, '已驳回');
                                            _load();
                                          }
                                        },
                                        child: const Text('驳回'),
                                      ),
                                      const SizedBox(width: 8),
                                      FilledButton(
                                        onPressed: () async {
                                          await Repos.quitApply.approve(a.id);
                                          if (context.mounted) {
                                            showTip(context, '已通过');
                                            _load();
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
