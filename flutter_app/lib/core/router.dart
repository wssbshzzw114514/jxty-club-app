// go_router 路由表 + 登录/角色守卫
// Flutter 3.47 起弃用 material.dart 并建议改用独立包 material_ui；本项目未声明该依赖（非 SDK 内置），
// 保留 Flutter 内置 material.dart 以避免新增外部依赖与运行期/测试兼容风险。
// ignore: deprecated_member_use
import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';

import '../viewmodels/auth_view_model.dart';
import '../views/admin/admin_accounts_page.dart';
import '../views/admin/admin_pages.dart';
import '../views/login/login_page.dart';
import '../views/logs/diagnostic_page.dart';
import '../views/manager/manager_approvals.dart';
import '../views/manager/manager_attendance.dart';
import '../views/manager/manager_pages.dart';
import '../views/manager/manager_tabs.dart';
import '../views/shells.dart';
import '../views/student/student_subpages.dart';
import '../views/student/student_tabs.dart';
import '../views/v110/v110_pages.dart';
import 'session.dart';

/// 管理端路径 → 所需权限 key（未列入的路径不做模块级校验）
String? adminModuleFor(String loc) {
  if (loc == '/admin/roster') return 'roster';
  if (loc == '/admin/teachers') return 'teacher';
  if (loc == '/admin/teams' || loc.startsWith('/admin/applies')) return 'team';
  // 报表周期配置归 config，需先于 /admin/report 前缀判断
  if (loc == '/admin/config' || loc == '/admin/report-schedule') return 'config';
  if (loc.startsWith('/admin/report')) return 'report';
  // v1.10 新页面权限映射
  if (loc == '/admin/class-list' || loc == '/admin/graduate' ||
      loc == '/admin/orphans') {
    return 'roster';
  }
  if (loc == '/admin/categories' || loc == '/admin/presidents' ||
      loc.startsWith('/admin/teacher-teams/')) {
    return 'team';
  }
  if (loc == '/admin/config-schema') return 'config';
  return null;
}

GoRouter buildRouter(AuthViewModel auth) => GoRouter(
      initialLocation: '/login',
      refreshListenable: auth,
      redirect: (context, state) {
        final loggedIn = auth.isLoggedIn;
        final loc = state.matchedLocation;
        if (!loggedIn) return loc == '/login' ? null : '/login';
        if (loc == '/login' || loc == '/') return auth.homePath;
        // 角色守卫
        if (loc.startsWith('/admin') && auth.userKind != 2) {
          return auth.homePath;
        }
        // 管理员账号仅超管可进（契约 §5.2 路由守卫）
        if (loc.startsWith('/admin/accounts') && !Session.isSuper) {
          return '/admin/more';
        }
        // 模块级守卫：普通管理员越权直达无权限页面时回到工作台
        final module = adminModuleFor(loc);
        if (module != null && !Session.hasPermission(module)) return '/admin';
        if (loc.startsWith('/manager') && !auth.canManage) {
          return auth.homePath;
        }
        if (loc.startsWith('/student') && auth.userKind == 2) {
          return auth.homePath;
        }
        // v1.8（需求 8）：教师与管理员账号不需要学生端的扫码签到 / 我的报名 / 请假说明。
        // 学生社长是学生身份（userKind=0），仍可正常访问 —— 否则社长无法加入别的社团。
        if (auth.userKind == 1 || auth.userKind == 2) {
          const staffOnlyPaths = ['/scan', '/me/signups', '/me/attendance'];
          if (staffOnlyPaths.any((p) => loc == p || loc.startsWith('$p/'))) {
            return auth.homePath;
          }
        }
        return null;
      },
      routes: [
        GoRoute(path: '/login', builder: (_, _) => const LoginPage()),
        // v2.2.0：诊断日志（所有已登录角色可看本机日志）
        GoRoute(path: '/logs', builder: (_, _) => const DiagnosticLogsPage()),

        // 学生 Shell
        StatefulShellRoute.indexedStack(
          builder: (_, _, shell) => StudentShell(shell: shell),
          branches: [
            StatefulShellBranch(routes: [
              GoRoute(path: '/student', builder: (_, _) => const StudentHomeTab()),
            ]),
            StatefulShellBranch(routes: [
              GoRoute(path: '/student/clubs', builder: (_, _) => const ClubsTab()),
            ]),
            StatefulShellBranch(routes: [
              GoRoute(path: '/student/activities', builder: (_, _) => const ActivitiesTab()),
            ]),
            StatefulShellBranch(routes: [
              GoRoute(path: '/student/messages', builder: (_, _) => const MessagesTab()),
            ]),
            StatefulShellBranch(routes: [
              GoRoute(path: '/student/profile', builder: (_, _) => const ProfileTab()),
            ]),
          ],
        ),

        // 教师&社长 Shell
        StatefulShellRoute.indexedStack(
          builder: (_, _, shell) => ManagerShell(shell: shell),
          branches: [
            StatefulShellBranch(routes: [
              GoRoute(path: '/manager', builder: (_, _) => const StudentHomeTab()),
            ]),
            StatefulShellBranch(routes: [
              GoRoute(path: '/manager/clubs', builder: (_, _) => const ClubsTab()),
            ]),
            StatefulShellBranch(routes: [
              GoRoute(path: '/manager/manage', builder: (_, _) => const ManagerManageTab()),
            ]),
            StatefulShellBranch(routes: [
              GoRoute(path: '/manager/messages', builder: (_, _) => const MessagesTab()),
            ]),
            StatefulShellBranch(routes: [
              GoRoute(path: '/manager/profile', builder: (_, _) => const ProfileTab()),
            ]),
          ],
        ),

        // 管理员 Shell
        StatefulShellRoute.indexedStack(
          builder: (_, _, shell) => AdminShell(shell: shell),
          branches: [
            StatefulShellBranch(routes: [
              GoRoute(path: '/admin', builder: (_, _) => const AdminWorkbenchTab()),
            ]),
            StatefulShellBranch(routes: [
              GoRoute(path: '/admin/teams', builder: (_, _) => const AdminTeamsTab()),
            ]),
            StatefulShellBranch(routes: [
              GoRoute(path: '/admin/teachers', builder: (_, _) => const TeacherManagePage()),
            ]),
            StatefulShellBranch(routes: [
              GoRoute(path: '/admin/roster', builder: (_, _) => const RosterPage()),
            ]),
            StatefulShellBranch(routes: [
              GoRoute(path: '/admin/more', builder: (_, _) => const AdminMoreTab()),
            ]),
          ],
        ),

        // 公共子页面
        GoRoute(
          path: '/club/:id',
          builder: (_, s) =>
              ClubDetailPage(clubId: int.parse(s.pathParameters['id']!)),
        ),
        // v1.4：学生查看社团成员（不含联系方式）
        GoRoute(
          path: '/club/:id/members',
          builder: (_, s) =>
              ClubMembersPage(clubId: int.parse(s.pathParameters['id']!)),
        ),
        GoRoute(
          path: '/activity/:id',
          builder: (_, s) =>
              ActivityDetailPage(activityId: int.parse(s.pathParameters['id']!)),
        ),
        GoRoute(path: '/scan', builder: (_, _) => const ScanCheckinPage()),
        GoRoute(path: '/me/signups', builder: (_, _) => const MySignupsPage()),
        GoRoute(
            path: '/me/attendance', builder: (_, _) => const MyAttendancePage()),
        // v1.3：我的社团（含申请退出）
        GoRoute(path: '/me/clubs', builder: (_, _) => const MyClubsPage()),

        // 管理端子页面
        GoRoute(path: '/manager/members', builder: (_, _) => const MembersPage()),
        GoRoute(
            path: '/manager/activities',
            builder: (_, _) => const ActivityManagePage()),
        GoRoute(
          path: '/manager/signups/:newsId',
          builder: (_, s) =>
              SignupListPage(newsId: int.parse(s.pathParameters['newsId']!)),
        ),
        GoRoute(
            path: '/manager/attendance',
            builder: (_, _) => const AttendanceCenterPage()),
        GoRoute(
          path: '/manager/session/:id',
          builder: (_, s) =>
              SessionPage(sessionId: int.parse(s.pathParameters['id']!)),
        ),
        // v1.12 BUG-01：学生请假申请入口（LeaveApplyPage 此前是死代码，无路由）
        GoRoute(
            path: '/leave/apply',
            builder: (_, _) => const LeaveApplyPage()),
        GoRoute(
            path: '/leave/mine',
            builder: (_, _) => const MyLeaveRecordsPage()),
        GoRoute(
            path: '/manager/approvals',
            builder: (_, _) => const LeaveApprovalPage()),
        GoRoute(
            path: '/manager/join-approvals',
            builder: (_, _) => const JoinApprovalPage()),
        GoRoute(
            path: '/manager/quit-approvals',
            builder: (_, _) => const QuitApprovalPage()),
        GoRoute(
            path: '/manager/reports',
            builder: (_, _) => const ManagerReportListPage()),
        GoRoute(
          path: '/manager/report/:id',
          builder: (_, s) =>
              ReportDetailPage(reportId: int.parse(s.pathParameters['id']!)),
        ),
        // v1.4：场次报表（每次开课的签到情况）
        GoRoute(
          path: '/manager/sessions',
          builder: (_, _) => const SessionReportPage()),
        // v1.10：多社团场次 / 报表工具 / 联系方式 / 社长自助
        GoRoute(
            path: '/manager/multi-sessions',
            builder: (_, _) => const MultiSessionPage()),
        GoRoute(
            path: '/manager/report-tools',
            builder: (_, _) => const ReportToolsPage()),
        GoRoute(
            path: '/me/contacts',
            builder: (_, _) => const ContactPage()),
        GoRoute(
            path: '/me/contacts/admins',
            builder: (_, _) => const ContactPage(adminMode: true)),
        GoRoute(
            path: '/me/president',
            builder: (_, _) => const MyPresidentPage()),
        GoRoute(
          path: '/report/session/:id',
          builder: (_, s) => SessionDetailReportPage(
              sessionId: int.parse(s.pathParameters['id']!)),
        ),

        // 管理员子页面
        GoRoute(
            path: '/admin/accounts',
            builder: (_, _) => const AdminAccountsPage()),
        GoRoute(
            path: '/admin/config', builder: (_, _) => const AppConfigPage()),
        GoRoute(
            path: '/admin/report-schedule',
            builder: (_, _) => const ReportSchedulePage()),
        GoRoute(
            path: '/admin/applies',
            builder: (_, _) => const TeamApplyListPage()),
        GoRoute(
            path: '/admin/reports',
            builder: (_, _) => const AdminReportListPage()),
        GoRoute(
          path: '/admin/report/:id',
          builder: (_, s) =>
              ReportDetailPage(reportId: int.parse(s.pathParameters['id']!)),
        ),
        // v1.10：班级名单 / 毕业归档 / 分类 / 社长 / 教师多社团 / 配置目录 / 孤儿体检
        GoRoute(
            path: '/admin/class-list',
            builder: (_, _) => const ClassListPage()),
        GoRoute(
            path: '/admin/graduate',
            builder: (_, _) => const GraduateArchivePage()),
        GoRoute(
            path: '/admin/categories',
            builder: (_, _) => const CategoryManagePage()),
        GoRoute(
            path: '/admin/presidents',
            builder: (_, _) => const PresidentManagePage()),
        GoRoute(
          path: '/admin/teacher-teams/:id',
          builder: (_, s) => TeacherTeamsPage(
            teacherId: int.parse(s.pathParameters['id']!),
            teacherName: s.uri.queryParameters['name'] ?? '教师',
          ),
        ),
        GoRoute(
            path: '/admin/config-schema',
            builder: (_, _) => const ConfigSchemaPage()),
        GoRoute(
            path: '/admin/orphans',
            builder: (_, _) => const OrphanCheckPage()),
      ],
      errorBuilder: (_, _) => const Scaffold(
        body: Center(child: Text('页面不存在')),
      ),
    );
