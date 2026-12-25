// v1.3 社长/教师端：加入申请审批 + 退出申请审批
// Flutter 3.47 起弃用 material.dart 并建议改用独立包 material_ui；本项目未声明该依赖（非 SDK 内置），
// 保留 Flutter 内置 material.dart 以避免新增外部依赖与运行期/测试兼容风险。
// ignore: deprecated_member_use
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
  // v1.11：社长/老师可在本社团筛选待审与已处理记录；管理员可切到任意社团。
  int? _teamId;
  String _filter = '待审批';

  @override
  void initState() {
    super.initState();
    final vm = context.read<ManagerViewModel>();
    _teamId = vm.currentTeam?.id;
    _load();
  }

  Future<void> _load() async {
    setState(() => _loading = true);
    final vm = context.read<ManagerViewModel>();
    final isAdmin = Session.userKind == 2;
    final teamId = _teamId ?? (isAdmin ? null : vm.currentTeam?.id);
    try {
      _items = await Repos.joinApply.list(
          teamId: teamId, status: _filter == '待审批' ? 0 : null);
      if (_filter == '已处理') {
        _items = _items.where((a) => a.status != 0).toList();
      }
    } catch (_) {
      _items = [];
    }
    if (mounted) setState(() => _loading = false);
  }

  @override
  Widget build(BuildContext context) {
    final isAdmin = Session.userKind == 2;
    final vm = context.read<ManagerViewModel>();
    final team = vm.currentTeam;
    final needTeam = !isAdmin && team == null && _teamId == null;
    return Scaffold(
      appBar: AppBar(
        title: const Text('加入审批'),
        bottom: PreferredSize(
          preferredSize: const Size.fromHeight(92),
          child: Padding(
            padding: const EdgeInsets.fromLTRB(12, 0, 12, 8),
            child: Column(children: [
              Row(children: [
                Expanded(
                  child: DropdownButton<int?>(
                    isExpanded: true,
                    value: _teamId,
                    hint: const Text('选择社团'),
                    items: [
                      if (isAdmin)
                        const DropdownMenuItem<int?>(value: null, child: Text('全部社团')),
                      ...vm.myTeams.map((t) => DropdownMenuItem<int?>(
                            value: t.id, child: Text(t.teamName))),
                    ],
                    onChanged: (v) {
                      setState(() => _teamId = v);
                      _load();
                    },
                  ),
                ),
              ]),
              Row(children: [
                for (final f in ['待审批', '已处理'])
                  Padding(
                    padding: const EdgeInsets.only(right: 8),
                    child: ChoiceChip(
                      label: Text(f),
                      selected: _filter == f,
                      onSelected: (_) {
                        setState(() => _filter = f);
                        _load();
                      },
                    ),
                  ),
              ]),
            ]),
          ),
        ),
      ),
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
                                  Text('状态：${a.statusLabel}'),
                                  const SizedBox(height: 8),
                                  if (a.status == 0) Row(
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
  int? _teamId;
  String _filter = '待审批';

  @override
  void initState() {
    super.initState();
    _teamId = context.read<ManagerViewModel>().currentTeam?.id;
    _load();
  }

  Future<void> _load() async {
    setState(() => _loading = true);
    final vm = context.read<ManagerViewModel>();
    final isAdmin = Session.userKind == 2;
    final teamId = _teamId ?? (isAdmin ? null : vm.currentTeam?.id);
    try {
      _items = await Repos.quitApply.list(
          teamId: teamId, status: _filter == '待审批' ? 0 : null);
      if (_filter == '已处理') {
        _items = _items.where((a) => a.status != 0).toList();
      }
    } catch (_) {
      _items = [];
    }
    if (mounted) setState(() => _loading = false);
  }

  @override
  Widget build(BuildContext context) {
    final isAdmin = Session.userKind == 2;
    final vm = context.read<ManagerViewModel>();
    final team = vm.currentTeam;
    final needTeam = !isAdmin && team == null && _teamId == null;
    return Scaffold(
      appBar: AppBar(
        title: const Text('退出审批'),
        bottom: PreferredSize(
          preferredSize: const Size.fromHeight(92),
          child: Padding(
            padding: const EdgeInsets.fromLTRB(12, 0, 12, 8),
            child: Column(children: [
              DropdownButton<int?>(
                isExpanded: true,
                value: _teamId,
                hint: const Text('选择社团'),
                items: [
                  if (isAdmin)
                    const DropdownMenuItem<int?>(value: null, child: Text('全部社团')),
                  ...vm.myTeams.map((t) => DropdownMenuItem<int?>(
                        value: t.id, child: Text(t.teamName))),
                ],
                onChanged: (v) {
                  setState(() => _teamId = v);
                  _load();
                },
              ),
              Row(children: [
                for (final f in ['待审批', '已处理'])
                  Padding(
                    padding: const EdgeInsets.only(right: 8),
                    child: ChoiceChip(
                      label: Text(f),
                      selected: _filter == f,
                      onSelected: (_) {
                        setState(() => _filter = f);
                        _load();
                      },
                    ),
                  ),
              ]),
            ]),
          ),
        ),
      ),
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
                                  Text('状态：${a.statusLabel}'),
                                  const SizedBox(height: 8),
                                  if (a.status == 0) Row(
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
