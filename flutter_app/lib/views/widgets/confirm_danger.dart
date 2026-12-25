// 高危操作二次确认（v1.8）
//
// 服务端 WebUI 已有同款「输入指定文字 + 校验当前管理员密码」的确认流程，
// 客户端保持一致：删除社团这类不可逆操作，除了对话��确认，还要再输一次密码，
// 防止误触或者别人拿了手机直接点掉。
// Flutter 3.47 起弃用 material.dart 并建议改用独立包 material_ui；本项目未声明该依赖（非 SDK 内置），
// 保留 Flutter 内置 material.dart 以避免新增外部依赖与运行期/测试兼容风险。
// ignore: deprecated_member_use
import 'package:flutter/material.dart';

import '../../core/api_client.dart';
import '../../core/session.dart';
import '../../data/repositories/repositories.dart';

/// 弹窗确认高危操作
///
/// [requireText] 非空时，用户必须原样输入这段文字（通常是社团名）
/// [verifyPassword] 为 true 时，额外要求输入当前登录密码，
/// 并调用 `POST /api/user/verify-password` 校验（服务端只校验、不改密码）
///
/// 返回 true 表示用户已完成全部确认并执行了 [action]。
Future<bool> confirmDanger(
  BuildContext context, {
  required String title,
  required String message,
  String? requireText,
  bool verifyPassword = true,
  String confirmLabel = '确认执行',
  Future<void> Function()? action,
}) async {
  final textCtrl = TextEditingController();
  final pwdCtrl = TextEditingController();

  final ok = await showDialog<bool>(
    context: context,
    barrierDismissible: false,
    builder: (ctx) {
      // v2.2.2 F-06：高危确认提交中锁定按钮与取消，防止连点重复删除
      var submitting = false;
      String? error;
      return StatefulBuilder(
        builder: (ctx, setState) {
          final textOk =
              requireText == null || requireText.isEmpty || textCtrl.text.trim() == requireText;
          final pwdOk = !verifyPassword || pwdCtrl.text.isNotEmpty;
          final canSubmit = !submitting && textOk && pwdOk;
          return AlertDialog(
            title: Text(title),
            content: SingleChildScrollView(
              child: Column(
                mainAxisSize: MainAxisSize.min,
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(message),
                  if (error != null) ...[
                    const SizedBox(height: 8),
                    Text(error!,
                        style: TextStyle(
                            color: Theme.of(ctx).colorScheme.error,
                            fontSize: 12)),
                  ],
                  if (requireText != null && requireText.isNotEmpty) ...[
                    const SizedBox(height: 12),
                    Text('请输入「$requireText」以确认'),
                    const SizedBox(height: 4),
                    TextField(
                      controller: textCtrl,
                      autofocus: true,
                      decoration: const InputDecoration(
                        labelText: '确认文字',
                        isDense: true,
                      ),
                      onChanged: (_) => setState(() {}),
                    ),
                  ],
                  if (verifyPassword) ...[
                    const SizedBox(height: 12),
                    TextField(
                      controller: pwdCtrl,
                      obscureText: true,
                      decoration: const InputDecoration(
                        labelText: '当前登录密码',
                        isDense: true,
                      ),
                      onChanged: (_) => setState(() {}),
                    ),
                  ],
                ],
              ),
            ),
            actions: [
              TextButton(
                onPressed: submitting ? null : () => Navigator.pop(ctx, false),
                child: const Text('取消'),
              ),
              FilledButton(
                style: canSubmit
                    ? null
                    : FilledButton.styleFrom(backgroundColor: Colors.grey),
                onPressed: !canSubmit
                    ? null
                    : () async {
                        setState(() {
                          submitting = true;
                          error = null;
                        });
                        try {
                          if (verifyPassword) {
                            final api = Repos.apiClient;
                            if (api == null) {
                              throw ApiException(400, '离线模式下无法校验密码，请先连接服务器');
                            }
                            await api.post('/api/user/verify-password',
                                data: {'password': pwdCtrl.text});
                          }
                          if (action != null) await action();
                          if (ctx.mounted) Navigator.pop(ctx, true);
                        } catch (e) {
                          if (!ctx.mounted) return;
                          setState(() => error = e.toString());
                          ScaffoldMessenger.of(ctx).showSnackBar(SnackBar(
                            content: Text(e.toString()),
                            backgroundColor: Theme.of(ctx).colorScheme.error,
                          ));
                        } finally {
                          if (ctx.mounted) {
                            setState(() => submitting = false);
                          }
                        }
                      },
                child: Text(submitting ? '执行中...' : confirmLabel),
              ),
            ],
          );
        },
      );
    },
  );

  textCtrl.dispose();
  pwdCtrl.dispose();
  return ok == true;
}

/// 便捷方法：当前是否是超管（用于隐藏高危入口）
bool get isSuperUser => Session.isSuper;
