// v2.1.0 品牌头骨架（对齐 HTML 预览 B 版「学院卡片式」）
// 结构：顶部大藏青品牌头（校徽 + 衬线标题 + 副标题 + 动作）+
//       内容卡片负 margin 浮起叠压（顶部圆角 + 页面底色）+ 悬浮胶囊导航（shell 提供）。
// 只负责视觉骨架，业务 body / actions / FAB 原样透传，不改任何逻辑。
import 'package:flutter/material.dart';

import '../../core/theme.dart';

/// 品牌头 + 浮起内容骨架。
/// 用法：把原来的 Scaffold(appBar: AppBar(...), body: ...) 换成
///       BrandScaffold(title: '花名册', subtitle: '...', actions: [...], body: ...)
class BrandScaffold extends StatelessWidget {
  /// 品牌头主标题（衬线白字）
  final String title;

  /// 品牌头副标题（浅白小字，可空）
  final String? subtitle;

  /// 校徽内文字，默认「校」
  final String logoText;

  /// 品牌头右侧动作（自动染白）
  final List<Widget>? actions;

  /// 品牌头左上角额外组件（如返回键），自动染白
  final Widget? leading;

  /// 页面主体
  final Widget body;

  /// 悬浮按钮（原样透传给 Scaffold；可为单个 FAB 或 Column 组合）
  final Widget? floatingActionButton;

  /// 浮起卡片顶部圆角，默认 20
  final double cardRadius;

  const BrandScaffold({
    super.key,
    required this.title,
    this.subtitle,
    this.logoText = '校',
    this.actions,
    this.leading,
    required this.body,
    this.floatingActionButton,
    this.cardRadius = 20,
  });

  @override
  Widget build(BuildContext context) {
    final isDark = Theme.of(context).brightness == Brightness.dark;
    final brand = isDark ? AppTheme.brandDark : AppTheme.brandLight;
    final pageBg = Theme.of(context).scaffoldBackgroundColor;
    const headH = 132.0; // 品牌头总高（含状态栏 24 + 内容 74 + 叠压留白 34）
    const overlap = 34.0; // 内容浮起叠压高度

    return Scaffold(
      floatingActionButton: floatingActionButton,
      body: Stack(
        children: [
          // 藏青品牌头
          _BrandHeader(
            title: title,
            subtitle: subtitle,
            logoText: logoText,
            actions: actions,
            leading: leading,
            height: headH,
            color: brand,
          ),
          // 浮起内容卡片：从品牌头底部上移 overlap，顶角圆润
          Positioned(
            top: headH - overlap,
            left: 0,
            right: 0,
            bottom: 0,
            child: ClipRRect(
              borderRadius: BorderRadius.vertical(top: Radius.circular(cardRadius)),
              child: Container(
                color: pageBg,
                child: body,
              ),
            ),
          ),
          // 顶部细描边在浮起卡片上沿（强光下边界不丢，暖金 1px ≤3%）
          Positioned(
            top: headH - overlap,
            left: 0,
            right: 0,
            child: Container(height: 1, color: AppTheme.accent.withAlpha(90)),
          ),
        ],
      ),
    );
  }
}

class _BrandHeader extends StatelessWidget {
  final String title;
  final String? subtitle;
  final String logoText;
  final List<Widget>? actions;
  final Widget? leading;
  final double height;
  final Color color;

  const _BrandHeader({
    required this.title,
    this.subtitle,
    required this.logoText,
    this.actions,
    this.leading,
    required this.height,
    required this.color,
  });

  @override
  Widget build(BuildContext context) {
    return Container(
      height: height,
      color: color,
      child: SafeArea(
        bottom: false,
        child: Padding(
          padding: const EdgeInsets.fromLTRB(16, 14, 16, 0),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Row(
                children: [
                  if (leading != null) ...[
                    IconTheme(data: const IconThemeData(color: Colors.white), child: leading!),
                    const SizedBox(width: 4),
                  ],
                  Container(
                    width: 30,
                    height: 30,
                    decoration: BoxDecoration(
                      color: Colors.white,
                      shape: BoxShape.circle,
                      border: Border.all(color: AppTheme.accent, width: 1),
                    ),
                    alignment: Alignment.center,
                    child: Text(
                      logoText,
                      style: const TextStyle(
                        fontFamily: 'serif',
                        fontSize: 13,
                        color: AppTheme.brandLight,
                        fontWeight: FontWeight.w600,
                      ),
                    ),
                  ),
                  const SizedBox(width: 10),
                  Expanded(
                    child: Text(
                      title,
                      maxLines: 1,
                      overflow: TextOverflow.ellipsis,
                      style: const TextStyle(
                        fontFamily: 'serif',
                        fontSize: 20,
                        fontWeight: FontWeight.w600,
                        color: Color(0xFFF4F0E6),
                      ),
                    ),
                  ),
                  if (actions != null)
                    IconTheme(
                      data: const IconThemeData(color: Color(0xFFF4F0E6)),
                      child: DefaultTextStyle(
                        style: const TextStyle(color: Color(0xFFF4F0E6), fontSize: 14),
                        child: Row(mainAxisSize: MainAxisSize.min, children: actions!),
                      ),
                    ),
                ],
              ),
              if (subtitle != null) ...[
                const SizedBox(height: 12),
                Text(
                  subtitle!,
                  style: const TextStyle(
                    fontSize: 12,
                    color: Color(0xB3F4F0E6), // rgba(244,240,230,.7)
                  ),
                ),
              ],
            ],
          ),
        ),
      ),
    );
  }
}
