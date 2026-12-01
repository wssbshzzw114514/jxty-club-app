// 三角色底部导航 Shell
import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';

import '../core/session.dart';

/// 学生 Shell：首页 / 社团 / 活动 / 消息 / 我的
class StudentShell extends StatelessWidget {
  final StatefulNavigationShell shell;
  const StudentShell({super.key, required this.shell});

  @override
  Widget build(BuildContext context) => Scaffold(
        body: shell,
        bottomNavigationBar: NavigationBar(
          selectedIndex: shell.currentIndex,
          onDestinationSelected: (i) => shell.goBranch(i),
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
        bottomNavigationBar: NavigationBar(
          selectedIndex: shell.currentIndex,
          onDestinationSelected: (i) => shell.goBranch(i),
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
      bottomNavigationBar: NavigationBar(
        selectedIndex: selected < 0 ? 0 : selected,
        onDestinationSelected: (i) => shell.goBranch(tabs[i].branchIndex),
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
