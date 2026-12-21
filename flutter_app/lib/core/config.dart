// 全局配置：API 基地址与 mock 开关（契约 §4）
class AppConfig {
  /// 运行模式：--dart-define=USE_MOCK=true 时数据源读取 assets/mock/（演示包）；
  /// 默认 false，走真实后端 API（正式 v1 包）。
  static const bool useMock =
      bool.fromEnvironment('USE_MOCK', defaultValue: false);

  /// 后端基地址，可用 --dart-define=API_BASE 覆盖打包默认值；
  /// 运行时由"服务器设置"持久化覆盖（见 Session.apiBase），无需重新打包。
  static const String apiBase = String.fromEnvironment(
    'API_BASE',
    defaultValue: 'http://192.168.1.100:8888',
  );

  static const String appName = '校园社团管理';

  /// 客户端版本号（与 pubspec.yaml 的 version 前缀保持一致，发版时同步修改）
  static const String appVersion = '2.2.0';
}
