// 三角色底部导航 Shell（v2.1.2 · 方案 C 圆润版 B 学院卡片式）
// 悬浮胶囊导航：999px 胶囊 + 悬浮 + 44px 热区 + 金色激活点。
// v2.1.2 卡顿修复：① 点击节流 60ms（防抖动，不吞正常快速连点）；
//   ② RepaintBoundary 隔离导航重绘；③ 导航项
//   去掉多层 Stack/Positioned，减为单层 GestureDetector+Column；④ 阴影 blur 16→8。
// goBranch 下标 / 权限过滤逻辑一律保持原样。
// Flutter 3.47 起弃用 material.dart 并建议改用独立包 material_ui；本项目未声明该依赖（非 SDK 内置），
// 保留 Flutter 内置 material.dart 以避免新增外部依赖与运行期/测试兼容风险。
// ignore: deprecated_member_use
import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';

import '../core/session.dart';
import '../core/theme.dart';

/// 悬浮胶囊导航（B 学院卡片式）：居中悬浮、999px 胶囊、金色激活点。
/// 与 NavigationBar 行为一致（selectedIndex / onDestinationSelected），可无缝替换。
class _CapsuleNav extends StatefulWidget {
  final int selected;
  final ValueChanged<int> onSelected;
  final List<NavigationDestination> destinations;

  const _CapsuleNav({
    required this.selected,
    required this.onSelected,
    required this.destinations,
  });

  @override
  State<_CapsuleNav> createState() => _CapsuleNavState();
}

class _CapsuleNavState extends State<_CapsuleNav> {
  DateTime? _lastTapAt;

  /// 节流：60ms 内的重复点击忽略（只拦截真抖动，不吞正常快速连点）。
  void _handleTap(int i) {
    final now = DateTime.now();
    if (_lastTapAt != null &&
        now.difference(_lastTapAt!).inMilliseconds < 60) {
      return;
    }
    _lastTapAt = now;
    widget.onSelected(i);
  }

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    // 重绘隔离：导航条独立于页面 body，切 Tab 页面重建不带动导航重绘
    return RepaintBoundary(
      child: Padding(
        padding: const EdgeInsets.fromLTRB(16, 0, 16, 12),
        child: Container(
          height: 62,
          decoration: BoxDecoration(
            color: scheme.surface,
            borderRadius: BorderRadius.circular(999),
            border: Border.all(color: scheme.outlineVariant.withAlpha(90)),
            boxShadow: [
              BoxShadow(
                color: Colors.black.withAlpha(24),
                blurRadius: 8,
                offset: const Offset(0, 4),
              ),
            ],
          ),
          child: Row(
            mainAxisAlignment: MainAxisAlignment.spaceEvenly,
            children: [
              for (var i = 0; i < widget.destinations.length; i++)
                _CapsuleItem(
                  destination: widget.destinations[i],
                  active: i == widget.selected,
                  onTap: () => _handleTap(i),
                ),
            ],
          ),
        ),
      ),
    );
  }
}

/// 单个胶囊导航项：44px 热区、激活态藏青底 + 金色指示点。
/// v2.1.2：去掉 Stack + Positioned.fill 多层，单层 GestureDetector+Column，
/// 减少每次导航重绘的 widget 层数。
class _CapsuleItem extends StatelessWidget {
  final NavigationDestination destination;
  final bool active;
  final VoidCallback onTap;

  const _CapsuleItem({
    required this.destination,
    required this.active,
    required this.onTap,
  });

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final color = active ? scheme.primary : scheme.onSurfaceVariant;
    return SizedBox(
      width: 56,
      height: 44,
      child: GestureDetector(
        behavior: HitTestBehavior.opaque,
        onTap: onTap,
        child: Column(
          mainAxisSize: MainAxisSize.min,
          mainAxisAlignment: MainAxisAlignment.center,
          children: [
            IconTheme(
              data: IconThemeData(size: 21, color: color),
              child: active
                  ? (destination.selectedIcon ?? destination.icon)
                  : destination.icon,
            ),
            const SizedBox(height: 2),
            Text(
              destination.label,
              style: TextStyle(
                fontSize: 11,
                color: color,
                fontWeight: active ? FontWeight.w600 : FontWeight.w400,
              ),
            ),
            // 金色激活点（暖金仅此一处点缀，≤3%）
            if (active)
              Container(
                margin: const EdgeInsets.only(top: 2),
                width: 12,
                height: 3,
                decoration: BoxDecoration(
                  color: AppTheme.accent,
                  borderRadius: BorderRadius.circular(2),
                ),
              ),
          ],
        ),
      ),
    );
  }
}

/// 学生 Shell：首页 / 社团 / 活动 / 消息 / 我的
class StudentShell extends StatelessWidget {
  final StatefulNavigationShell shell;
  const StudentShell({super.key, required this.shell});

  @override
  Widget build(BuildContext context) => Scaffold(
        body: shell,
        bottomNavigationBar: _CapsuleNav(
          selected: shell.currentIndex,
          onSelected: (i) => shell.goBranch(i),
          destinations: const [
            NavigationDestination(icon: Icon(Icons.home_outlined), selectedIcon: Icon(Icons.home), label: '首页'),
            NavigationDestination(icon: Icon(Icons.groups_outlined), selectedIcon: Icon(Icons.groups), label: '社团'),
            NavigationDestination(icon: Icon(Icons.event_outlined), selectedIcon: Icon(Icons.event), label: '活动'),
            NavigationDestination(icon: Icon(Icons.mail_outline), selectedIcon: Icon(Icons.mail), label: '消息'),
            NavigationDestination(icon: Icon(Icons.person_outline), selectedIcon: Icon(Icons.person), label: '我的'),
          ],
        ),
      );
}

/// 教师&社长 Shell：首页 / 社团 / 管理 / 消息 / 我的
class ManagerShell extends StatelessWidget {
  final StatefulNavigationShell shell;
  const ManagerShell({super.key, required this.shell});

  @override
  Widget build(BuildContext context) => Scaffold(
        body: shell,
        bottomNavigationBar: _CapsuleNav(
          selected: shell.currentIndex,
          onSelected: (i) => shell.goBranch(i),
          destinations: const [
            NavigationDestination(icon: Icon(Icons.home_outlined), selectedIcon: Icon(Icons.home), label: '首页'),
            NavigationDestination(icon: Icon(Icons.groups_outlined), selectedIcon: Icon(Icons.groups), label: '社团'),
            NavigationDestination(icon: Icon(Icons.dashboard_customize_outlined), selectedIcon: Icon(Icons.dashboard_customize), label: '管理'),
            NavigationDestination(icon: Icon(Icons.mail_outline), selectedIcon: Icon(Icons.mail), label: '消息'),
            NavigationDestination(icon: Icon(Icons.person_outline), selectedIcon: Icon(Icons.person), label: '我的'),
          ],
        ),
      );
}

/// 管理员底部导航项：branchIndex 对应 StatefulShellBranch 下标（固定，不随权限变化）
class AdminTab {
  final int branchIndex;
  final String label;
  final IconData icon;
  final IconData selectedIcon;

  /// 所需模块权限 key；null 表示恒显示（工作台 / 更多）
  final String? permission;

  const AdminTab({
    required this.branchIndex,
    required this.label,
    required this.icon,
    required this.selectedIcon,
    this.permission,
  });
}

/// 管理员导航全量定义（下标即分支下标，勿调整顺序）
const List<AdminTab> kAdminTabs = [
  AdminTab(
      branchIndex: 0,
      label: '工作台',
      icon: Icons.dashboard_outlined,
      selectedIcon: Icons.dashboard),
  AdminTab(
      branchIndex: 1,
      label: '社团',
      icon: Icons.groups_outlined,
      selectedIcon: Icons.groups,
      permission: 'team'),
  AdminTab(
      branchIndex: 2,
      label: '教师',
      icon: Icons.badge_outlined,
      selectedIcon: Icons.badge,
      permission: 'teacher'),
  AdminTab(
      branchIndex: 3,
      label: '花名册',
      icon: Icons.contacts_outlined,
      selectedIcon: Icons.contacts,
      permission: 'roster'),
  AdminTab(
      branchIndex: 4,
      label: '更多',
      icon: Icons.more_horiz,
      selectedIcon: Icons.more),
];

/// 按权限生成可见 Tab（纯函数，便于单测）。同一份列表同时驱动
/// destinations 与点击后的 goBranch，避免下标错位。
List<AdminTab> buildAdminTabs(bool Function(String key) hasPermission) =>
    kAdminTabs
        .where((t) => t.permission == null || hasPermission(t.permission!))
        .toList();

/// 管理员 Shell：工作台 / 社团 / 教师 / 花名册 / 更多（按当前管理员权限动态显示）
class AdminShell extends StatelessWidget {
  final StatefulNavigationShell shell;
  const AdminShell({super.key, required this.shell});

  @override
  Widget build(BuildContext context) {
    final tabs = buildAdminTabs(Session.hasPermission);
    // 当前分支在可见 Tab 中的位置；分支被隐藏（越权直达）时回落到首项
    final selected = tabs.indexWhere((t) => t.branchIndex == shell.currentIndex);
    return Scaffold(
      body: shell,
      bottomNavigationBar: _CapsuleNav(
        selected: selected < 0 ? 0 : selected,
        onSelected: (i) {
          shell.goBranch(tabs[i].branchIndex);
          // 切 Tab 时通知花名册等页面重拉社团下拉（分支 State 常驻，不会重跑 initState）
          clubCatalogVersion.value++;
        },
        destinations: [
          for (final t in tabs)
            NavigationDestination(
              icon: Icon(t.icon),
              selectedIcon: Icon(t.selectedIcon),
              label: t.label,
            ),
        ],
      ),
    );
  }
}
