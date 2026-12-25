// 服务器设置：运行时修改后端地址与数据模式（持久化，免重新打包）
// v1.7 起"保存即测试并切换"：改完地址立刻探测后端，成功就切换到联网数据源，
// 失败则明确告诉你原因，不再静默回落到内置演示数据。
// Flutter 3.47 起弃用 material.dart 并建议改用独立包 material_ui；本项目未声明该依赖（非 SDK 内置），
// 保留 Flutter 内置 material.dart 以避免新增外部依赖与运行期/测试兼容风险。
// ignore: deprecated_member_use
import 'package:flutter/material.dart';

import '../../core/config.dart';
import '../../core/local_store.dart';
import '../../core/session.dart';
import '../../data/repositories/repositories.dart';
import 'common.dart';

/// 弹出服务器设置对话框；返回 true 表示数据源已切换（调用方最好刷新一下页面状态）
Future<bool> showServerSettings(BuildContext context) async {
  final ctrl = TextEditingController(text: Session.apiBase);
  var mode = Session.dataMode;
  var busy = false;
  ProbeResult? probeView;

  final changed = await showDialog<bool>(
    context: context,
    barrierDismissible: false,
    builder: (ctx) => StatefulBuilder(
      builder: (ctx, setState) => AlertDialog(
        title: const Text('服务器设置'),
        content: SingleChildScrollView(
          child: Column(
            mainAxisSize: MainAxisSize.min,
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              _StatusCard(isOffline: Repos.isOffline, apiBase: Session.apiBase),
              const SizedBox(height: 12),
              TextField(
                controller: ctrl,
                keyboardType: TextInputType.url,
                decoration: const InputDecoration(
                  labelText: '后端 API 地址',
                  hintText: 'http://192.168.1.100:8888',
                  helperText: '手机需与电脑在同一网络；模拟器用 http://10.0.2.2:8888',
                  border: OutlineInputBorder(),
                ),
              ),
              const SizedBox(height: 12),
              FilledButton.icon(
                onPressed: busy
                    ? null
                    : () async {
                        setState(() {
                          busy = true;
                          probeView = null;
                        });
                        final result = await Repos.probeBackend(apiBase: ctrl.text.trim());
                        if (!ctx.mounted) return;
                        setState(() {
                          busy = false;
                          probeView = result;
                        });
                      },
                icon: const Icon(Icons.wifi_tethering, size: 18),
                label: Text(busy ? '正在测试...' : '测试连接'),
              ),
              if (probeView != null) ...[
                const SizedBox(height: 8),
                _ProbeBanner(view: probeView!),
              ],
              const SizedBox(height: 16),
              Text('数据模式', style: Theme.of(ctx).textTheme.titleSmall),
              RadioGroup<String>(
                groupValue: mode,
                onChanged: (v) async {
                  final next = v ?? 'auto';
                  setState(() => mode = next);
                  await Session.setDataMode(next);
                },
                child: const Column(
                  children: [
                    RadioListTile<String>(
                      dense: true,
                      title: Text('自动（能连服务器就联网，否则用演示数据）'),
                      value: 'auto',
                    ),
                    RadioListTile<String>(
                      dense: true,
                      title: Text('仅联网（连不上就报错，不回落演示数据）'),
                      value: 'online',
                    ),
                    RadioListTile<String>(
                      dense: true,
                      title: Text('仅离线（内置演示数据）'),
                      value: 'offline',
                    ),
                  ],
                ),
              ),
              const SizedBox(height: 4),
              OutlinedButton.icon(
                onPressed: () async {
                  await LocalStore.instance.reset();
                  if (ctx.mounted) {
                    showTip(ctx, '演示数据已恢复，切换到离线模式后生效');
                  }
                },
                icon: const Icon(Icons.restore, size: 18),
                label: const Text('恢复演示数据'),
              ),
              if (AppConfig.useMock) ...[
                const SizedBox(height: 8),
                Text(
                  '当前安装包是演示构建（USE_MOCK），地址设置对正式包才生效。',
                  style: Theme.of(ctx).textTheme.bodySmall,
                ),
              ],
            ],
          ),
        ),
        actions: [
          TextButton(
            onPressed: () => Navigator.pop(ctx, false),
            child: const Text('关闭'),
          ),
          FilledButton(
            onPressed: busy
                ? null
                : () async {
                    final value = ctrl.text.trim();
                    if (value.isEmpty ||
                        (!value.startsWith('http://') && !value.startsWith('https://'))) {
                      showTip(ctx, '地址需以 http:// 或 https:// 开头', error: true);
                      return;
                    }
                    setState(() => busy = true);
                    final probe = await Repos.probeBackend(apiBase: value);
                    if (!ctx.mounted) return;
                    if (!probe.ok) {
                      // v2.2.2 F-03：探测失败绝不覆盖原本可用的服务器地址与模式
                      setState(() {
                        busy = false;
                        probeView = probe;
                      });
                      showTip(ctx, '连接失败，原服务器地址未改动：${probe.message}',
                          error: true);
                      return;
                    }
                    final nextMode = mode == 'offline' ? 'offline' : 'online';
                    final addressChanged = value != Session.apiBase;
                    final shouldClear = addressChanged || nextMode != Session.dataMode;
                    if (addressChanged && Session.token != null && Session.token!.isNotEmpty) {
                      final confirmed = await showDialog<bool>(
                        context: ctx,
                        builder: (c) => AlertDialog(
                          title: const Text('切换服务器地址'),
                          content: const Text(
                              '切换服务器地址将退出当前登录并清除本机缓存的账号数据，是否继续？'),
                          actions: [
                            TextButton(
                              onPressed: () => Navigator.pop(c, false),
                              child: const Text('取消'),
                            ),
                            FilledButton(
                              onPressed: () => Navigator.pop(c, true),
                              child: const Text('确认切换'),
                            ),
                          ],
                        ),
                      );
                      if (!ctx.mounted) return;
                      if (confirmed != true) {
                        setState(() => busy = false);
                        return;
                      }
                    }
                    await Session.setApiBase(value, clearSession: shouldClear);
                    await Session.setDataMode(nextMode);
                    final result = await Repos.reload();
                    if (!ctx.mounted) return;
                    setState(() {
                      busy = false;
                      probeView = result;
                    });
                    Navigator.pop(ctx, true);
                  },
            child: Text(busy ? '切换中...' : '保存并切换'),
          ),
        ],
      ),
    ),
  );

  ctrl.dispose();
  return changed == true;
}

class _StatusCard extends StatelessWidget {
  final bool isOffline;
  final String apiBase;
  const _StatusCard({required this.isOffline, required this.apiBase});

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final version = Repos.lastProbe?.version;
    final text = isOffline
        ? '当前使用：内置演示数据（不是服务器上的数据）'
        : '当前使用：服务器数据${version == null || version.isEmpty ? '' : ' · 服务端 v$version'}';
    return Container(
      width: double.infinity,
      padding: const EdgeInsets.all(12),
      decoration: BoxDecoration(
        color: isOffline ? scheme.errorContainer.withValues(alpha: .35) : scheme.primaryContainer.withValues(alpha: .35),
        borderRadius: BorderRadius.circular(10),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Text(text, style: Theme.of(context).textTheme.bodyMedium),
          const SizedBox(height: 4),
          Text(apiBase, style: Theme.of(context).textTheme.bodySmall),
        ],
      ),
    );
  }
}

class _ProbeBanner extends StatelessWidget {
  final ProbeResult view;
  const _ProbeBanner({required this.view});

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    return Container(
      width: double.infinity,
      padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 10),
      decoration: BoxDecoration(
        color: view.ok ? scheme.secondaryContainer.withValues(alpha: .4) : scheme.errorContainer.withValues(alpha: .4),
        borderRadius: BorderRadius.circular(8),
      ),
      child: Row(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Icon(view.ok ? Icons.check_circle_outline : Icons.error_outline,
              size: 18, color: view.ok ? scheme.primary : scheme.error),
          const SizedBox(width: 8),
          Expanded(
            child: Text(
              view.ok
                  ? '连接成功${view.version == null || view.version!.isEmpty ? '' : '，服务端 v${view.version}'}'
                  : '连接失败：${view.error}',
              style: Theme.of(context).textTheme.bodySmall,
            ),
          ),
        ],
      ),
    );
  }
}
