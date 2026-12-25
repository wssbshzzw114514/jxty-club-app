// 通用组件：加载/错误/空态、图片、标签
// Flutter 3.47 起弃用 material.dart 并建议改用独立包 material_ui；本项目未声明该依赖（非 SDK 内置），
// 保留 Flutter 内置 material.dart 以避免新增外部依赖与运行期/测试兼容风险。
// ignore: deprecated_member_use
import 'package:flutter/material.dart';

/// 加载中视图
class LoadingView extends StatelessWidget {
  final String? tip;
  const LoadingView({super.key, this.tip});

  @override
  Widget build(BuildContext context) =>
      Center(child: Column(mainAxisSize: MainAxisSize.min, children: [
        const CircularProgressIndicator(),
        if (tip != null) ...[
          const SizedBox(height: 12),
          Text(tip!, style: Theme.of(context).textTheme.bodySmall),
        ],
      ]));
}

/// 空态视图（BUG-11/D7）：与错误态视觉区分，不显示重试按钮
class EmptyView extends StatelessWidget {
  final String message;
  final IconData icon;
  const EmptyView({super.key, required this.message, this.icon = Icons.inbox_outlined});

  @override
  Widget build(BuildContext context) => Center(
        child: Column(mainAxisSize: MainAxisSize.min, children: [
          Icon(icon, size: 48, color: Theme.of(context).colorScheme.outline),
          const SizedBox(height: 8),
          Padding(
            padding: const EdgeInsets.symmetric(horizontal: 32),
            child: Text(message,
                textAlign: TextAlign.center,
                style: Theme.of(context).textTheme.bodyMedium),
          ),
        ]),
      );
}

/// 错误视图，带重试
class ErrorView extends StatelessWidget {
  final String message;
  final VoidCallback? onRetry;
  final IconData icon;
  const ErrorView(
      {super.key, required this.message, this.onRetry, this.icon = Icons.error_outline});

  @override
  Widget build(BuildContext context) => Center(
        child: Column(mainAxisSize: MainAxisSize.min, children: [
          Icon(icon, size: 48, color: Theme.of(context).colorScheme.outline),
          const SizedBox(height: 8),
          Padding(
            padding: const EdgeInsets.symmetric(horizontal: 32),
            child: Text(message, textAlign: TextAlign.center),
          ),
          if (onRetry != null) ...[
            const SizedBox(height: 12),
            FilledButton.tonal(onPressed: onRetry, child: const Text('重试')),
          ],
        ]),
      );
}

/// 封面图（无图时用首字占位）
class CoverImage extends StatelessWidget {
  final String? url;
  final String fallbackText;
  final double height;
  const CoverImage(
      {super.key, this.url, this.fallbackText = '', this.height = 140});

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    if (url == null || url!.isEmpty) {
      return Container(
        height: height,
        color: scheme.primaryContainer,
        alignment: Alignment.center,
        child: Text(
          fallbackText.isEmpty ? '社团' : fallbackText.characters.first,
          style: TextStyle(fontSize: 28, color: scheme.onPrimaryContainer),
        ),
      );
    }
    return Image.network(url!,
        height: height,
        width: double.infinity,
        fit: BoxFit.cover,
        errorBuilder: (_, _, _) => Container(
              height: height,
              color: scheme.primaryContainer,
              alignment: Alignment.center,
              child: const Icon(Icons.image_not_supported_outlined),
            ));
  }
}

/// 角色标签：社长(role=2) / 指导教师(role=3) / 普通成员(role=0)
/// v1.5：role=1 已删除，二者即社团管理员。
class RoleChip extends StatelessWidget {
  final int role;
  const RoleChip({super.key, required this.role});

  @override
  Widget build(BuildContext context) {
    final label = role == 2
        ? '社长'
        : role == 3
            ? '指导教师'
            : '成员';
    final color = role == 2
        ? Colors.amber
        : role == 3
            ? Colors.teal
            : Theme.of(context).colorScheme.outline;
    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 8, vertical: 2),
      decoration: BoxDecoration(
        color: color.withValues(alpha: 0.15),
        borderRadius: BorderRadius.circular(10),
      ),
      child: Text(label, style: TextStyle(fontSize: 12, color: color)),
    );
  }
}

/// 统一页面内提示
void showTip(BuildContext context, String message, {bool error = false}) {
  ScaffoldMessenger.of(context).showSnackBar(SnackBar(
    content: Text(message),
    backgroundColor: error ? Theme.of(context).colorScheme.error : null,
  ));
}
