// 三角色底部导航 Shell（v2.0 · 方案 C 圆润版 B 学院卡片式）
// 悬浮胶囊导航：999px 胶囊 + 悬浮 + 44px 热区 + 金色激活点。
// 注意：goBranch 下标 / 权限过滤逻辑一律保持原样，只改视觉呈现。
import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';

import '../core/session.dart';
import '../core/theme.dart';

/// 悬浮胶囊导航（B 学院卡片式）：居中悬浮、999px 胶囊、金色激活点。
/// 与 NavigationBar 行为一致（selectedIndex / onDestinationSelected），可无缝替换。
class _CapsuleNav extends StatelessWidget {
  final int selected;
  final ValueChanged<int> onSelected;
  final List<NavigationDestination> destinations;

  const _CapsuleNav({
    required this.selected,
    required this.onSelected,
    required this.destinations,
  });

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    // 悬浮容器：底部留白，避免贴边，胶囊圆角 999
    return Padding(
      padding: const EdgeInsets.fromLTRB(16, 0, 16, 12),
      child: Container(
        height: 62,
        decoration: BoxDecoration(
          color: scheme.surface,
          borderRadius: BorderRadius.circular(999),
          border: Border.all(color: scheme.outlineVariant.withAlpha(90)),
          boxShadow: [
            BoxShadow(
              color: Colors.black.withAlpha(28),
              blurRadius: 16,
              offset: const Offset(0, 6),
            ),
          ],
        ),
        child: Row(
          mainAxisAlignment: MainAxisAlignment.spaceEvenly,
          children: [
            for (var i = 0; i < destinations.length; i++)
              _CapsuleItem(
                destination: destinations[i],
                active: i == selected,
                onTap: () => onSelected(i),
              ),
          ],
        ),
      ),
    );
  }
}

/// 单个胶囊导航项：44px 热区、激活态藏青底 + 金色指示点。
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
    return SizedBox(
      width: 56,
      height: 44,
      child: Stack(
        alignment: Alignment.center,
        children: [
          // 透明热区（≥44px）：v2.1.0 用 GestureDetector 替代 Material+InkWell，
          // 避免切 Tab 时每项重建 ripple/splash 层（配合移除 InkSparkle 消除卡顿）。
          Positioned.fill(
            child: GestureDetector(
              behavior: HitTestBehavior.opaque,
              onTap: onTap,
            ),
          ),
          Column(
            mainAxisSize: MainAxisSize.min,
            children: [
              IconTheme(
                data: IconThemeData(
                  size: 21,
                  color: active ? scheme.primary : scheme.onSurfaceVariant,
                ),
                child: active
                    ? (destination.selectedIcon ?? destination.icon ?? const SizedBox())
                    : (destination.icon ?? const SizedBox()),
              ),
              const SizedBox(height: 2),
              Text(
                destination.label,
                style: TextStyle(
                  fontSize: 11,
                  color: active ? scheme.primary : scheme.onSurfaceVariant,
                  fontWeight: active ? FontWeight.w600 : FontWeight.w400,
                ),
              ),
            ],
          ),
          // 金色激活点（暖金仅此一处点缀，≤3%）
          if (active)
            Positioned(
              bottom: 0,
              child: Container(
                width: 12,
                height: 3,
                decoration: BoxDecoration(
                  color: AppTheme.accent,
                  borderRadius: BorderRadius.circular(2),
                ),
              ),
            ),
        ],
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
        onSelected: (i) => shell.goBranch(tabs[i].branchIndex),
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
