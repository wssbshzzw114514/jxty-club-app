// 应用入口：初始化日志、会话与仓储，装配 provider 与路由
import 'dart:async';

// Flutter 3.47 起弃用 material.dart 并建议改用独立包 material_ui；本项目未声明该依赖（非 SDK 内置），
// 保留 Flutter 内置 material.dart 以避免新增外部依赖与运行期/测试兼容风险。
// ignore: deprecated_member_use
import 'package:flutter/material.dart';
import 'package:provider/provider.dart';

import 'core/api_client.dart';
import 'core/app_log.dart';
import 'core/config.dart';
import 'core/router.dart';
import 'core/session.dart';
import 'core/theme.dart';
import 'data/repositories/repositories.dart';
import 'viewmodels/auth_view_model.dart';
import 'viewmodels/manager_admin_viewmodels.dart';
import 'viewmodels/student_viewmodels.dart';

Future<void> main() async {
  WidgetsFlutterBinding.ensureInitialized();
  // v2.2.0：先就绪本地日志与全局异常捕获，保证启动阶段的问题也能落盘
  await AppLog.init();
  AppLog.installErrorHandlers();
  runZonedGuarded(() async {
    await Session.init();
    // v2.2.2：全局 401（token 过期/失效）清会话并重建 Provider，回到登录页
    ApiClient.onUnauthorized = () async {
      AppLog.w('Auth', '收到 401，清除登录态');
      await Session.clear();
      ApiClient.connectionProblem.value = null;
    };
    await Repos.init();
    final auth = AuthViewModel();
    await auth.restore();
    AppLog.i('App',
        '应用启动完成 version=${AppConfig.appVersion} apiBase=${Session.apiBase} mode=${Session.dataMode} offline=${Repos.isOffline}');
    runApp(ClubApp(auth: auth));
  }, (error, stack) {
    AppLog.e('Zone', '未捕获异常', error, stack);
  });
}

class ClubApp extends StatefulWidget {
  final AuthViewModel auth;
  const ClubApp({super.key, required this.auth});

  @override
  State<ClubApp> createState() => _ClubAppState();
}

class _ClubAppState extends State<ClubApp> {
  @override
  Widget build(BuildContext context) => ValueListenableBuilder<int>(
        valueListenable: sessionEpoch,
        builder: (context, epoch, _) => MultiProvider(
          key: ValueKey('session-$epoch'),
          providers: [
            ChangeNotifierProvider.value(value: widget.auth),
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
        ),
      );
}
