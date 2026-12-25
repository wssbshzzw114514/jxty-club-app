// v1.2 管理员账号与权限管理（仅超级管理员，契约 §5.2）
// Flutter 3.47 起弃用 material.dart 并建议改用独立包 material_ui；本项目未声明该依赖（非 SDK 内置），
// 保留 Flutter 内置 material.dart 以避免新增外部依赖与运行期/测试兼容风险。
// ignore: deprecated_member_use
import 'package:flutter/material.dart';
import 'package:provider/provider.dart';

import '../../core/session.dart';
import '../../data/models/models.dart';
import '../../viewmodels/manager_admin_viewmodels.dart';
import '../widgets/common.dart';

class AdminAccountsPage extends StatefulWidget {
  const AdminAccountsPage({super.key});

  @override
  State<AdminAccountsPage> createState() => _AdminAccountsPageState();
}

class _AdminAccountsPageState extends State<AdminAccountsPage> {
  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (Session.isSuper) context.read<AdminAccountViewModel>().load();
    });
  }

  Future<void> _openEditor({AdminAccount? account}) async {
    final vm = context.read<AdminAccountViewModel>();
    final result = await showDialog<_AccountFormResult>(
      context: context,
      barrierDismissible: false,
      builder: (_) => _AccountEditDialog(account: account, vm: vm),
    );
    if (result == null || !mounted) return;
    final err = account == null
        ? await vm.create(
            username: result.username,
            password: result.password,
            realName: result.realName,
            phone: result.phone,
            permissions: result.permissions,
          )
        : await vm.update(
            account.id,
            realName: result.realName,
            phone: result.phone,
            permissions: result.permissions,
          );
    if (!mounted) return;
    // 权限改动对同一 token 立即生效，但对方 Session 里的权限需重新进入页面才刷新
    showTip(
        context,
        err ??
            (account == null
                ? '已创建，新账号可直接登录'
                : '已保存，对方重新进入页面即生效'),
        error: err != null);
  }

  Future<void> _resetPassword(AdminAccount account) async {
    final ctrl = TextEditingController();
    final ok = await showDialog<bool>(
      context: context,
      builder: (ctx) => AlertDialog(
        title: Text('重置密码 · ${account.username}'),
        content: TextField(
          controller: ctrl,
          obscureText: true,
          decoration: const InputDecoration(
              labelText: '新密码', helperText: '最短 6 位'),
        ),
        actions: [
          TextButton(
              onPressed: () => Navigator.pop(ctx, false),
              child: const Text('取消')),
          FilledButton(
              onPressed: () => Navigator.pop(ctx, true),
              child: const Text('确定')),
        ],
      ),
    );
    if (ok != true || !mounted) return;
    final err = await context
        .read<AdminAccountViewModel>()
        .resetPassword(account.id, ctrl.text.trim());
    if (mounted) showTip(context, err ?? '密码已重置', error: err != null);
  }

  Future<void> _toggleStatus(AdminAccount account) async {
    final err = await context
        .read<AdminAccountViewModel>()
        .setStatus(account.id, account.status == 1 ? 0 : 1);
    if (mounted) {
      showTip(context, err ?? (account.status == 1 ? '已禁用' : '已启用'),
          error: err != null);
    }
  }

  Future<void> _delete(AdminAccount account) async {
    final ok = await showDialog<bool>(
      context: context,
      builder: (ctx) => AlertDialog(
        title: const Text('删除管理员'),
        content: Text('确认删除「${account.realName}（${account.username}）」？'
            '删除后该账号立即无法登录。'),
        actions: [
          TextButton(
              onPressed: () => Navigator.pop(ctx, false),
              child: const Text('取消')),
          FilledButton(
              onPressed: () => Navigator.pop(ctx, true),
              child: const Text('删除')),
        ],
      ),
    );
    if (ok != true || !mounted) return;
    final err = await context.read<AdminAccountViewModel>().delete(account.id);
    if (mounted) showTip(context, err ?? '已删除', error: err != null);
  }

  @override
  Widget build(BuildContext context) {
    if (!Session.isSuper) {
      return Scaffold(
        appBar: AppBar(title: const Text('管理员账号')),
        body: const ErrorView(
            message: '仅超级管理员可管理', icon: Icons.lock_outline),
      );
    }
    final vm = context.watch<AdminAccountViewModel>();
    return Scaffold(
      appBar: AppBar(title: const Text('管理员账号')),
      floatingActionButton: FloatingActionButton.extended(
        onPressed: () => _openEditor(),
        icon: const Icon(Icons.person_add_alt),
        label: const Text('新建'),
      ),
      body: vm.loading && vm.accounts.isEmpty
          ? const LoadingView()
          : vm.error != null && vm.accounts.isEmpty
              ? ErrorView(message: vm.error!, onRetry: vm.load)
              : RefreshIndicator(
                  onRefresh: vm.load,
                  child: ListView.builder(
                    padding: const EdgeInsets.fromLTRB(12, 12, 12, 88),
                    itemCount: vm.accounts.length,
                    itemBuilder: (_, i) =>
                        _accountCard(context, vm, vm.accounts[i]),
                  ),
                ),
    );
  }

  Widget _accountCard(
      BuildContext context, AdminAccountViewModel vm, AdminAccount a) {
    final scheme = Theme.of(context).colorScheme;
    final labels = a.isSuper
        ? const ['全部权限']
        : a.permissions.map(vm.labelOf).toList();
    return Card(
      margin: const EdgeInsets.only(bottom: 10),
      child: Padding(
        padding: const EdgeInsets.fromLTRB(14, 12, 4, 12),
        child: Row(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            CircleAvatar(
              backgroundColor:
                  a.isSuper ? scheme.primaryContainer : scheme.surfaceContainerHighest,
              child: Text(
                a.realName.isEmpty ? '管' : a.realName.characters.first,
                style: TextStyle(
                    color: a.isSuper ? scheme.onPrimaryContainer : null),
              ),
            ),
            const SizedBox(width: 12),
            Expanded(
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Row(children: [
                    Flexible(
                      child: Text(a.realName,
                          style: Theme.of(context).textTheme.titleMedium,
                          overflow: TextOverflow.ellipsis),
                    ),
                    const SizedBox(width: 6),
                    if (a.isSuper)
                      _badge(context, '超级管理员', scheme.primary),
                    const SizedBox(width: 6),
                    _badge(
                      context,
                      a.status == 1 ? '启用' : '禁用',
                      a.status == 1 ? Colors.teal : scheme.outline,
                    ),
                  ]),
                  const SizedBox(height: 2),
                  Text(
                    '${a.username} · ${(a.phone == null || a.phone!.isEmpty) ? '未填手机号' : a.phone}',
                    style: Theme.of(context).textTheme.bodySmall,
                  ),
                  const SizedBox(height: 8),
                  Wrap(
                    spacing: 6,
                    runSpacing: 4,
                    children: labels.isEmpty
                        ? [
                            Text('未分配权限',
                                style: TextStyle(
                                    fontSize: 12, color: scheme.outline))
                          ]
                        : labels
                            .map((l) => _chip(context, l, scheme.primary))
                            .toList(),
                  ),
                ],
              ),
            ),
            // 超管行不可编辑/删除（契约 §2）
            if (!a.isSuper)
              PopupMenuButton<String>(
                tooltip: '操作',
                onSelected: (v) {
                  switch (v) {
                    case 'edit':
                      _openEditor(account: a);
                    case 'password':
                      _resetPassword(a);
                    case 'status':
                      _toggleStatus(a);
                    case 'delete':
                      _delete(a);
                  }
                },
                itemBuilder: (_) => [
                  const PopupMenuItem(value: 'edit', child: Text('编辑')),
                  const PopupMenuItem(value: 'password', child: Text('重置密码')),
                  PopupMenuItem(
                      value: 'status',
                      child: Text(a.status == 1 ? '禁用账号' : '启用账号')),
                  const PopupMenuItem(value: 'delete', child: Text('删除')),
                ],
              ),
          ],
        ),
      ),
    );
  }

  Widget _badge(BuildContext context, String text, Color color) => Container(
        padding: const EdgeInsets.symmetric(horizontal: 6, vertical: 1),
        decoration: BoxDecoration(
          color: color.withValues(alpha: 0.15),
          borderRadius: BorderRadius.circular(8),
        ),
        child: Text(text, style: TextStyle(fontSize: 11, color: color)),
      );

  Widget _chip(BuildContext context, String text, Color color) => Container(
        padding: const EdgeInsets.symmetric(horizontal: 8, vertical: 2),
        decoration: BoxDecoration(
          color: color.withValues(alpha: 0.10),
          borderRadius: BorderRadius.circular(10),
        ),
        child: Text(text, style: TextStyle(fontSize: 12, color: color)),
      );
}

/// 新建/编辑结果
class _AccountFormResult {
  final String username;
  final String password;
  final String realName;
  final String? phone;
  final List<String> permissions;

  _AccountFormResult({
    required this.username,
    required this.password,
    required this.realName,
    required this.phone,
    required this.permissions,
  });
}

/// 新建/编辑对话框：账号信息 + 权限多选（按 group 分组，敏感项自动勾父模块）
class _AccountEditDialog extends StatefulWidget {
  final AdminAccount? account;
  final AdminAccountViewModel vm;
  const _AccountEditDialog({this.account, required this.vm});

  @override
  State<_AccountEditDialog> createState() => _AccountEditDialogState();
}

class _AccountEditDialogState extends State<_AccountEditDialog> {
  late final TextEditingController _userCtrl;
  late final TextEditingController _pwdCtrl;
  late final TextEditingController _nameCtrl;
  late final TextEditingController _phoneCtrl;
  late final Set<String> _selected;

  bool get _isEdit => widget.account != null;

  @override
  void initState() {
    super.initState();
    final a = widget.account;
    _userCtrl = TextEditingController(text: a?.username ?? '');
    _pwdCtrl = TextEditingController();
    _nameCtrl = TextEditingController(text: a?.realName ?? '');
    _phoneCtrl = TextEditingController(text: a?.phone ?? '');
    _selected = {...?a?.permissions};
  }

  @override
  void dispose() {
    _userCtrl.dispose();
    _pwdCtrl.dispose();
    _nameCtrl.dispose();
    _phoneCtrl.dispose();
    super.dispose();
  }

  /// 勾选/取消：敏感项联动父模块，取消父模块时清掉其下敏感项
  void _toggle(PermissionItem item, bool checked) {
    setState(() {
      if (checked) {
        _selected.add(item.key);
        final parent = item.parentKey;
        if (parent != null) _selected.add(parent);
      } else {
        _selected.remove(item.key);
        _selected.removeWhere((k) => k.startsWith('${item.key}.'));
      }
    });
  }

  void _submit() {
    final username = _userCtrl.text.trim();
    final password = _pwdCtrl.text;
    final realName = _nameCtrl.text.trim();
    if (username.isEmpty) {
      showTip(context, '请输入登录账号', error: true);
      return;
    }
    if (!_isEdit && password.trim().length < 6) {
      showTip(context, '密码至少 6 位', error: true);
      return;
    }
    if (realName.isEmpty) {
      showTip(context, '请输入姓名', error: true);
      return;
    }
    Navigator.pop(
      context,
      _AccountFormResult(
        username: username,
        password: password,
        realName: realName,
        phone: _phoneCtrl.text.trim(),
        // 输出顺序按清单顺序，便于后端存储稳定
        permissions: widget.vm.catalog
            .where((e) => _selected.contains(e.key))
            .map((e) => e.key)
            .toList(),
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    final grouped = widget.vm.grouped;
    return AlertDialog(
      title: Text(_isEdit ? '编辑管理员' : '新建管理员'),
      content: SizedBox(
        width: 420,
        child: SingleChildScrollView(
          child: Column(
            mainAxisSize: MainAxisSize.min,
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              TextField(
                controller: _userCtrl,
                enabled: !_isEdit,
                decoration: InputDecoration(
                  labelText: '登录账号',
                  helperText: _isEdit ? '账号创建后不可修改' : null,
                ),
              ),
              if (!_isEdit)
                TextField(
                  controller: _pwdCtrl,
                  obscureText: true,
                  decoration: const InputDecoration(
                      labelText: '初始密码', helperText: '最短 6 位'),
                ),
              TextField(
                controller: _nameCtrl,
                decoration: const InputDecoration(labelText: '姓名'),
              ),
              TextField(
                controller: _phoneCtrl,
                keyboardType: TextInputType.phone,
                decoration: const InputDecoration(labelText: '手机号'),
              ),
              const SizedBox(height: 12),
              Text('权限分配', style: Theme.of(context).textTheme.titleSmall),
              const SizedBox(height: 4),
              ...grouped.entries.expand((g) => <Widget>[
                    Padding(
                      padding: const EdgeInsets.only(top: 8, bottom: 2),
                      child: Text(g.key,
                          style: Theme.of(context).textTheme.bodySmall),
                    ),
                    ...g.value.map((item) => CheckboxListTile(
                          dense: true,
                          contentPadding: EdgeInsets.zero,
                          controlAffinity: ListTileControlAffinity.leading,
                          value: _selected.contains(item.key),
                          onChanged: (v) => _toggle(item, v ?? false),
                          title: Row(
                            children: [
                              Text(item.name,
                                  style: const TextStyle(fontSize: 14)),
                              if (item.sensitive) ...[
                                const SizedBox(width: 6),
                                Container(
                                  padding: const EdgeInsets.symmetric(
                                      horizontal: 6, vertical: 1),
                                  decoration: BoxDecoration(
                                    color: Colors.orange.withValues(alpha: 0.15),
                                    borderRadius: BorderRadius.circular(8),
                                  ),
                                  child: const Text('敏感',
                                      style: TextStyle(
                                          fontSize: 11, color: Colors.orange)),
                                ),
                              ],
                            ],
                          ),
                        )),
                  ]),
            ],
          ),
        ),
      ),
      actions: [
        TextButton(
            onPressed: () => Navigator.pop(context), child: const Text('取消')),
        FilledButton(onPressed: _submit, child: const Text('保存')),
      ],
    );
  }
}
