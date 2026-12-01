// 服务器设置：运行时修改后端地址与数据模式（持久化，免重新打包）
import 'package:flutter/material.dart';

import '../../core/config.dart';
import '../../core/local_store.dart';
import '../../core/session.dart';
import 'common.dart';

/// 弹出服务器设置对话框；保存后立即对后续请求生效
Future<void> showServerSettings(BuildContext context) async {
  final ctrl = TextEditingController(text: Session.apiBase);
  var mode = Session.dataMode;

  final saved = await showDialog<bool>(
    context: context,
    builder: (ctx) => StatefulBuilder(
      builder: (ctx, setState) => AlertDialog(
        title: const Text('服务器设置'),
        content: SingleChildScrollView(
          child: Column(
            mainAxisSize: MainAxisSize.min,
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              TextField(
                controller: ctrl,
                keyboardType: TextInputType.url,
                decoration: const InputDecoration(
                  labelText: '后端 API 地址',
                  hintText: 'http://192.168.1.100:8888',
                  border: OutlineInputBorder(),
                ),
              ),
              const SizedBox(height: 16),
              Text('数据模式', style: Theme.of(ctx).textTheme.titleSmall),
              RadioGroup<String>(
                groupValue: mode,
                onChanged: (v) async {
                  final next = v ?? 'auto';
                  setState(() => mode = next);
                  await Session.setDataMode(next);
                  if (ctx.mounted) {
                    showTip(ctx, '已保存，重启应用后生效');
                  }
                },
                child: Column(
                  children: const [
                    RadioListTile<String>(
                      dense: true,
                      title: Text('自动（探测后端，默认）'),
                      value: 'auto',
                    ),
                    RadioListTile<String>(
                      dense: true,
                      title: Text('仅离线（内置测试数据）'),
                      value: 'offline',
                    ),
                    RadioListTile<String>(
                      dense: true,
                      title: Text('仅联网'),
                      value: 'online',
                    ),
                  ],
                ),
              ),
              const SizedBox(height: 8),
              OutlinedButton.icon(
                onPressed: () async {
                  await LocalStore.instance.reset();
                  if (ctx.mounted) {
                    showTip(ctx, '演示数据已恢复（重启应用后生效）');
                  }
                },
                icon: const Icon(Icons.restore, size: 18),
                label: const Text('恢复演示数据'),
              ),
              const SizedBox(height: 12),
              Text(
                AppConfig.useMock
                    ? '当前为演示模式（本地 mock 数据），地址设置仅对正式包生效。'
                    : '手机需与运行后端的电脑处于同一局域网；模拟器用 http://10.0.2.2:8888。',
                style: Theme.of(ctx).textTheme.bodySmall,
              ),
            ],
          ),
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

  if (saved == true) {
    final value = ctrl.text.trim();
    if (value.isEmpty || !value.startsWith('http')) {
      if (context.mounted) {
        showTip(context, '地址需以 http:// 或 https:// 开头', error: true);
      }
      return;
    }
    await Session.setApiBase(value);
    // 数据模式在单选切换时已保存，这里确保取消/重建对话框后仍与选择一致
    await Session.setDataMode(mode);
    if (context.mounted) {
      showTip(context, '已保存，重新登录或刷新页面后生效');
    }
  }
}
