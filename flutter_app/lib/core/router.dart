// go_router 路由表 + 登录/角色守卫
import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';

import '../viewmodels/auth_view_model.dart';
import '../views/admin/admin_pages.dart';
import '../views/login/login_page.dart';
import '../views/manager/manager_attendance.dart';
import '../views/manager/manager_pages.dart';
import '../views/manager/manager_tabs.dart';
import '../views/shells.dart';
import '../views/student/student_subpages.dart';
import '../views/student/student_tabs.dart';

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
        if (loc.startsWith('/manager') && !auth.canManage) {
          return auth.homePath;
        }
        if (loc.startsWith('/student') && auth.userKind == 2) {
          return auth.homePath;
        }
        return null;
      },
      routes: [
        GoRoute(path: '/login', builder: (_, __) => const LoginPage()),

        // 学生 Shell
        StatefulShellRoute.indexedStack(
          builder: (_, __, shell) => StudentShell(shell: shell),
          branches: [
            StatefulShellBranch(routes: [
              GoRoute(path: '/student', builder: (_, __) => const StudentHomeTab()),
            ]),
            StatefulShellBranch(routes: [
              GoRoute(path: '/student/clubs', builder: (_, __) => const ClubsTab()),
            ]),
            StatefulShellBranch(routes: [
              GoRoute(path: '/student/activities', builder: (_, __) => const ActivitiesTab()),
            ]),
            StatefulShellBranch(routes: [
              GoRoute(path: '/student/messages', builder: (_, __) => const MessagesTab()),
            ]),
            StatefulShellBranch(routes: [
              GoRoute(path: '/student/profile', builder: (_, __) => const ProfileTab()),
            ]),
          ],
        ),

        // 教师&社长 Shell
        StatefulShellRoute.indexedStack(
          builder: (_, __, shell) => ManagerShell(shell: shell),
          branches: [
            StatefulShellBranch(routes: [
              GoRoute(path: '/manager', builder: (_, __) => const StudentHomeTab()),
            ]),
            StatefulShellBranch(routes: [
              GoRoute(path: '/manager/clubs', builder: (_, __) => const ClubsTab()),
            ]),
            StatefulShellBranch(routes: [
              GoRoute(path: '/manager/manage', builder: (_, __) => const ManagerManageTab()),
            ]),
            StatefulShellBranch(routes: [
              GoRoute(path: '/manager/messages', builder: (_, __) => const MessagesTab()),
            ]),
            StatefulShellBranch(routes: [
              GoRoute(path: '/manager/profile', builder: (_, __) => const ProfileTab()),
            ]),
          ],
        ),

        // 管理员 Shell
        StatefulShellRoute.indexedStack(
          builder: (_, __, shell) => AdminShell(shell: shell),
          branches: [
            StatefulShellBranch(routes: [
              GoRoute(path: '/admin', builder: (_, __) => const AdminWorkbenchTab()),
            ]),
            StatefulShellBranch(routes: [
              GoRoute(path: '/admin/teams', builder: (_, __) => const AdminTeamsTab()),
            ]),
            StatefulShellBranch(routes: [
              GoRoute(path: '/admin/teachers', builder: (_, __) => const TeacherManagePage()),
            ]),
            StatefulShellBranch(routes: [
              GoRoute(path: '/admin/roster', builder: (_, __) => const RosterPage()),
            ]),
            StatefulShellBranch(routes: [
              GoRoute(path: '/admin/more', builder: (_, __) => const AdminMoreTab()),
            ]),
          ],
        ),

        // 公共子页面
        GoRoute(
          path: '/club/:id',
          builder: (_, s) =>
              ClubDetailPage(clubId: int.parse(s.pathParameters['id']!)),
        ),
        GoRoute(
          path: '/activity/:id',
          builder: (_, s) =>
              ActivityDetailPage(activityId: int.parse(s.pathParameters['id']!)),
        ),
        GoRoute(path: '/scan', builder: (_, __) => const ScanCheckinPage()),
        GoRoute(path: '/me/signups', builder: (_, __) => const MySignupsPage()),
        GoRoute(
            path: '/me/attendance', builder: (_, __) => const MyAttendancePage()),
        GoRoute(
            path: '/me/leave', builder: (_, __) => const LeaveApplyPage()),

        // 管理端子页面
        GoRoute(path: '/manager/members', builder: (_, __) => const MembersPage()),
        GoRoute(
            path: '/manager/activities',
            builder: (_, __) => const ActivityManagePage()),
        GoRoute(
          path: '/manager/signups/:newsId',
          builder: (_, s) =>
              SignupListPage(newsId: int.parse(s.pathParameters['newsId']!)),
        ),
        GoRoute(
            path: '/manager/attendance',
            builder: (_, __) => const AttendanceCenterPage()),
        GoRoute(
          path: '/manager/session/:id',
          builder: (_, s) =>
              SessionPage(sessionId: int.parse(s.pathParameters['id']!)),
        ),
        GoRoute(
            path: '/manager/approvals',
            builder: (_, __) => const LeaveApprovalPage()),
        GoRoute(
            path: '/manager/reports',
            builder: (_, __) => const ManagerReportListPage()),
        GoRoute(
          path: '/manager/report/:id',
          builder: (_, s) =>
              ReportDetailPage(reportId: int.parse(s.pathParameters['id']!)),
        ),

        // 管理员子页面
        GoRoute(
            path: '/admin/config', builder: (_, __) => const AppConfigPage()),
        GoRoute(
            path: '/admin/report-schedule',
            builder: (_, __) => const ReportSchedulePage()),
        GoRoute(
            path: '/admin/applies',
            builder: (_, __) => const TeamApplyListPage()),
        GoRoute(
            path: '/admin/reports',
            builder: (_, __) => const AdminReportListPage()),
        GoRoute(
          path: '/admin/report/:id',
          builder: (_, s) =>
              ReportDetailPage(reportId: int.parse(s.pathParameters['id']!)),
        ),
      ],
      errorBuilder: (_, __) => const Scaffold(
        body: Center(child: Text('页面不存在')),
      ),
    );
