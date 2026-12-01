// 服务器设置：运行时修改后端地址（持久化，免重新打包）
import 'package:flutter/material.dart';

import '../../core/config.dart';
import '../../core/session.dart';
import 'common.dart';

/// 弹出服务器地址设置对话框；保存后立即对后续请求生效
Future<void> showServerSettings(BuildContext context) async {
  final ctrl = TextEditingController(text: Session.apiBase);
  final saved = await showDialog<bool>(
    context: context,
    builder: (ctx) => AlertDialog(
      title: const Text('服务器设置'),
      content: Column(mainAxisSize: MainAxisSize.min, crossAxisAlignment: CrossAxisAlignment.start, children: [
        TextField(
          controller: ctrl,
          keyboardType: TextInputType.url,
          decoration: const InputDecoration(
            labelText: '后端 API 地址',
            hintText: 'http://192.168.1.100:8888',
            border: OutlineInputBorder(),
          ),
        ),
        const SizedBox(height: 12),
        Text(
          AppConfig.useMock
              ? '当前为演示模式（本地 mock 数据），地址设置仅对正式包生效。'
              : '手机需与运行后端的电脑处于同一局域网；模拟器用 http://10.0.2.2:8888。',
          style: Theme.of(ctx).textTheme.bodySmall,
        ),
      ]),
      actions: [
        TextButton(onPressed: () => Navigator.pop(ctx, false), child: const Text('取消')),
        FilledButton(onPressed: () => Navigator.pop(ctx, true), child: const Text('保存')),
      ],
    ),
  );
  if (saved == true) {
    final value = ctrl.text.trim();
    if (value.isEmpty || !value.startsWith('http')) {
      if (context.mounted) showTip(context, '地址需以 http:// 或 https:// 开头', error: true);
      return;
    }
    await Session.setApiBase(value);
    if (context.mounted) showTip(context, '已保存，重新登录或刷新页面后生效');
  }
}
