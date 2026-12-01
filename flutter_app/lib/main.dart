// 应用入口：初始化会话与仓储，装配 provider 与路由
import 'package:flutter/material.dart';
import 'package:provider/provider.dart';

import 'core/router.dart';
import 'core/session.dart';
import 'core/theme.dart';
import 'data/repositories/repositories.dart';
import 'viewmodels/auth_view_model.dart';
import 'viewmodels/manager_admin_viewmodels.dart';
import 'viewmodels/student_viewmodels.dart';

Future<void> main() async {
  WidgetsFlutterBinding.ensureInitialized();
  await Session.init();
  await Repos.init();
  final auth = AuthViewModel();
  await auth.restore();
  runApp(ClubApp(auth: auth));
}

class ClubApp extends StatelessWidget {
  final AuthViewModel auth;
  const ClubApp({super.key, required this.auth});

  @override
  Widget build(BuildContext context) => MultiProvider(
        providers: [
          ChangeNotifierProvider.value(value: auth),
          ChangeNotifierProvider(create: (_) => HomeViewModel()),
          ChangeNotifierProvider(create: (_) => ClubBrowseViewModel()),
          ChangeNotifierProvider(create: (_) => ActivityViewModel()),
          ChangeNotifierProvider(create: (_) => MySignupViewModel()),
          ChangeNotifierProvider(create: (_) => NotificationViewModel()),
          ChangeNotifierProvider(create: (_) => ProfileViewModel()),
          ChangeNotifierProvider(create: (_) => ManagerViewModel()),
          ChangeNotifierProvider(create: (_) => AttendanceViewModel()),
          ChangeNotifierProvider(create: (_) => CheckinViewModel()),
          ChangeNotifierProvider(create: (_) => LeaveManageViewModel()),
          ChangeNotifierProvider(create: (_) => ReportViewModel()),
          ChangeNotifierProvider(create: (_) => AdminHomeViewModel()),
          ChangeNotifierProvider(create: (_) => AdminAccountViewModel()),
          ChangeNotifierProvider(create: (_) => RosterViewModel()),
          ChangeNotifierProvider(create: (_) => TeacherViewModel()),
          ChangeNotifierProvider(create: (_) => ConfigViewModel()),
        ],
        child: Builder(
          builder: (context) => MaterialApp.router(
            title: '校园社团管理',
            debugShowCheckedModeBanner: false,
            theme: AppTheme.light(),
            darkTheme: AppTheme.dark(),
            themeMode: ThemeMode.system,
            routerConfig: buildRouter(context.read<AuthViewModel>()),
          ),
        ),
      );
}
