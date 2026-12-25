// Material 3 主题：方案 C「学院温润藏青金」· 圆润版（v2.0）
// 与服务端 WebUI 视觉统一：藏青为骨、暖金为饰、米白为纸、衬线为声。
// 圆润档位（移动端放宽，Web 端仍 0/2/4/6/8）：
//   小件 8 / 控件 12 / 容器 16 / 弹层 20 / 胶囊 999（仅状态标签与导航）。
// Flutter 3.47 起弃用 material.dart 并建议改用独立包 material_ui；本项目未声明该依赖（非 SDK 内置），
// 保留 Flutter 内置 material.dart 以避免新增外部依赖与运行期/测试兼容风险。
// ignore: deprecated_member_use
import 'package:flutter/material.dart';

class AppTheme {
  // 藏青主色（与后端 #1E3A5F 同源；Material seed 生成同色系 tonals）
  static const Color seed = Color(0xFF1E3A5F);
  // 暖金点缀（仅用于焦点/激活细线，覆盖率 ≤3%，不进按钮/标签/边框）
  static const Color accent = Color(0xFFC8A45C);
  // 暖米白页面底（Light）/ 深藏青（Dark）
  static const Color bgLight = Color(0xFFF7F4ED);
  static const Color bgDark = Color(0xFF0C1725);
  // 品牌头藏青块：Light 用方案 C 主色，Dark 用深色变体（与 WebUI C 深色同源）
  static const Color brandLight = Color(0xFF1E3A5F);
  static const Color brandDark = Color(0xFF162E4B);

  static ThemeData light() => _base(Brightness.light);
  static ThemeData dark() => _base(Brightness.dark);

  static ThemeData _base(Brightness brightness) {
    final isDark = brightness == Brightness.dark;
    final scheme = ColorScheme.fromSeed(
      seedColor: seed,
      brightness: brightness,
    );

    // 页面底：用暖米白覆盖 seed 生成的冷灰 surface，贴近方案 C
    final scaffoldBg = isDark ? bgDark : bgLight;
    final cardBorder = isDark ? const Color(0xFF2B3441) : const Color(0xFFE8E2D6);

    final base = ThemeData(
      useMaterial3: true,
      colorScheme: scheme,
      scaffoldBackgroundColor: scaffoldBg,
      // 衬线标题 + 无衬线正文：方案 C 最核心的记忆点
      textTheme: _textTheme(scheme),
      appBarTheme: AppBarTheme(
        centerTitle: true,
        backgroundColor: scheme.surface,
        foregroundColor: scheme.onSurface,
        elevation: 0,
        scrolledUnderElevation: 0,
        surfaceTintColor: Colors.transparent,
        titleTextStyle: TextStyle(
          fontFamily: 'serif',
          fontSize: 20,
          fontWeight: FontWeight.w600,
          color: scheme.onSurface,
        ),
      ),
      // 卡片：16px 圆润 + 1px 暖描边（强光下边界不丢）+ 弥散双层影
      cardTheme: CardThemeData(
        color: scheme.surface,
        elevation: 0,
        margin: const EdgeInsets.symmetric(vertical: 6),
        shape: RoundedRectangleBorder(
          borderRadius: BorderRadius.circular(16),
          side: BorderSide(color: cardBorder, width: 1),
        ),
        shadowColor: Colors.transparent,
      ),
      // 按钮：12px 圆角 + 44px 最小高度（单手拇指热区）
      elevatedButtonTheme: ElevatedButtonThemeData(
        style: ElevatedButton.styleFrom(
          minimumSize: const Size(0, 44),
          shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(12)),
          elevation: 0,
        ),
      ),
      filledButtonTheme: FilledButtonThemeData(
        style: FilledButton.styleFrom(
          minimumSize: const Size(0, 44),
          shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(12)),
          elevation: 0,
        ),
      ),
      outlinedButtonTheme: OutlinedButtonThemeData(
        style: OutlinedButton.styleFrom(
          minimumSize: const Size(0, 44),
          shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(12)),
        ),
      ),
      textButtonTheme: TextButtonThemeData(
        style: TextButton.styleFrom(
          shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(12)),
        ),
      ),
      // 输入控件：12px 圆角 + 44px 高
      inputDecorationTheme: InputDecorationTheme(
        border: OutlineInputBorder(borderRadius: BorderRadius.circular(12)),
        enabledBorder: OutlineInputBorder(
          borderRadius: BorderRadius.circular(12),
          borderSide: BorderSide(color: cardBorder),
        ),
        focusedBorder: OutlineInputBorder(
          borderRadius: BorderRadius.circular(12),
          borderSide: BorderSide(color: scheme.primary, width: 2),
        ),
        isDense: true,
        contentPadding: const EdgeInsets.symmetric(horizontal: 14, vertical: 12),
      ),
      // 底部导航：胶囊悬浮感（真正在 shells.dart 里做悬浮，这里定义主题色）
      navigationBarTheme: NavigationBarThemeData(
        height: 64,
        elevation: 0,
        backgroundColor: scheme.surface,
        surfaceTintColor: Colors.transparent,
        indicatorShape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(999)),
        labelTextStyle: WidgetStateProperty.resolveWith((states) => TextStyle(
              fontSize: 12,
              color: states.contains(WidgetState.selected) ? scheme.primary : scheme.onSurfaceVariant,
              fontWeight: states.contains(WidgetState.selected) ? FontWeight.w600 : FontWeight.w400,
            )),
      ),
      chipTheme: ChipThemeData(
        shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(8)),
        side: BorderSide(color: cardBorder),
      ),
      dialogTheme: DialogThemeData(
        shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(20)),
        elevation: 0,
      ),
      bottomSheetTheme: BottomSheetThemeData(
        shape: RoundedRectangleBorder(
          borderRadius: BorderRadius.vertical(top: Radius.circular(24)),
        ),
        elevation: 0,
      ),
      snackBarTheme: const SnackBarThemeData(behavior: SnackBarBehavior.floating),
      // v2.1.0：移除 InkSparkle —— 水波纹 shader 在模拟器/低端机首次编译有明显卡顿，
      // 切 Tab 时导航项重建会反复触发；回退 Material 默认 InkRipple，零 shader 开销。
    );

    // 卡片阴影通过 CardTheme 的 shape 无法承载弥散影，包一层 cardTheme copy with shadow
    // （Flutter 3.x CardThemeData 无 shadow 属性，阴影由 Card 的 surfaceTint/elevation 控制；
    //   此处用 elevation 0 + 描边保证克制，避免重投影。）
    return base.copyWith(
      cardTheme: base.cardTheme.copyWith(elevation: 0),
    );
  }

  /// 标题衬线（宋体族）、正文无衬线；字号仅 12/14/16/20/24/30 六档
  static TextTheme _textTheme(ColorScheme scheme) {
    const serif = 'serif';
    return TextTheme(
      displayLarge: TextStyle(fontSize: 30, fontWeight: FontWeight.w600, color: scheme.onSurface),
      headlineLarge: TextStyle(fontSize: 24, fontFamily: serif, fontWeight: FontWeight.w600, color: scheme.onSurface),
      headlineMedium: TextStyle(fontSize: 20, fontFamily: serif, fontWeight: FontWeight.w600, color: scheme.onSurface),
      titleLarge: TextStyle(fontSize: 16, fontFamily: serif, fontWeight: FontWeight.w600, color: scheme.onSurface),
      titleMedium: TextStyle(fontSize: 14, fontWeight: FontWeight.w600, color: scheme.onSurface),
      bodyLarge: TextStyle(fontSize: 16, color: scheme.onSurface),
      bodyMedium: TextStyle(fontSize: 14, color: scheme.onSurface),
      bodySmall: TextStyle(fontSize: 12, color: scheme.onSurfaceVariant),
      labelLarge: TextStyle(fontSize: 14, fontWeight: FontWeight.w600, color: scheme.onSurface),
      labelMedium: TextStyle(fontSize: 12, color: scheme.onSurfaceVariant),
      labelSmall: TextStyle(fontSize: 12, color: scheme.onSurfaceVariant),
    );
  }
}
