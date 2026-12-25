// v2.1.1 品牌头骨架（对齐 HTML 预览 B 版「学院卡片式」）
// 结构：顶部大藏青品牌头（校徽 + 衬线标题 + 副标题 + 动作）+
//       内容卡片浮起叠压（顶部圆角 + 页面底色）+ 悬浮胶囊导航（shell 提供）。
// 只负责视觉骨架，业务 body / actions / FAB 原样透传，不改任何逻辑。
//
// v2.1.1 修复：v2.1.0 用 Stack + Positioned 包裹 body，导致 body 内的
// RefreshIndicator/ListView 在真机上高度塌陷、内容全空。改为 Column +
// Expanded 结构，body 直接拿到有界高度，内容正常渲染；浮起效果用 header
// 底部圆角 + body 顶部负偏移（Transform）实现。
// Flutter 3.47 起弃用 material.dart 并建议改用独立包 material_ui；本项目未声明该依赖（非 SDK 内置），
// 保留 Flutter 内置 material.dart 以避免新增外部依赖与运行期/测试兼容风险。
// ignore: deprecated_member_use
import 'package:flutter/material.dart';

import '../../core/api_client.dart';
import '../../core/theme.dart';
import '../../data/repositories/repositories.dart';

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

    return Scaffold(
      floatingActionButton: floatingActionButton,
      body: Column(
        children: [
          // v2.2.2 F-02：离线演示模式 / 网络连接异常常驻橙色提示；
          // 不读启动时的 Repos.lastProbe（服务端恢复后会残留误报）
          ValueListenableBuilder<String?>(
            valueListenable: ApiClient.connectionProblem,
            builder: (context, problem, _) {
              final text = Repos.isOffline
                  ? '离线演示模式 · 数据仅保存在本机，未上传服务器'
                  : problem == null
                      ? null
                      : '无法连接服务器：$problem，当前显示的可能不是最新数据';
              if (text == null) return const SizedBox.shrink();
              return _ConnectionBanner(text: text);
            },
          ),
          Expanded(
            child: Stack(
              // v2.1.1 关键修复：StackFit.expand —— 默认 loose 下 Stack 高度由非定位
              // 的 header(~110px) 决定，导致 Positioned.fill 的 body 高度≈0、内容全空白。
              fit: StackFit.expand,
              children: [
                Positioned(
                  top: 0,
                  left: 0,
                  right: 0,
                  child: _BrandHeader(
                    title: title,
                    subtitle: subtitle,
                    logoText: logoText,
                    actions: actions,
                    leading: leading,
                    color: brand,
                  ),
                ),
                // 浮起内容卡片（v2.2.2：top 94→102，避免横幅/副标题被压住）
                Positioned.fill(
                  top: 102,
                  child: ClipRRect(
                    borderRadius: BorderRadius.vertical(top: Radius.circular(cardRadius)),
                    child: Container(
                      color: pageBg,
                      child: body,
                    ),
                  ),
                ),
              ],
            ),
          ),
        ],
      ),
    );
  }
}

class _ConnectionBanner extends StatelessWidget {
  final String text;
  const _ConnectionBanner({required this.text});

  @override
  Widget build(BuildContext context) => SafeArea(
        bottom: false,
        child: Container(
          width: double.infinity,
          padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 8),
          color: Colors.orange.shade700,
          child: Row(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              const Icon(Icons.wifi_off, size: 18, color: Colors.white),
              const SizedBox(width: 8),
              Expanded(
                child: Text(
                  text,
                  style: const TextStyle(fontSize: 12, color: Colors.white),
                ),
              ),
            ],
          ),
        ),
      );
}

class _BrandHeader extends StatelessWidget {
  final String title;
  final String? subtitle;
  final String logoText;
  final List<Widget>? actions;
  final Widget? leading;
  final Color color;

  const _BrandHeader({
    required this.title,
    this.subtitle,
    required this.logoText,
    this.actions,
    this.leading,
    required this.color,
  });

  @override
  Widget build(BuildContext context) {
    return Container(
      color: color,
      child: SafeArea(
        bottom: false,
        child: Padding(
          padding: const EdgeInsets.fromLTRB(16, 14, 16, 18),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            mainAxisSize: MainAxisSize.min,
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
