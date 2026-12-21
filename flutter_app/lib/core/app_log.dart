// 应用日志：基于开源 talker（MIT）统一分级、历史缓冲与全局异常捕获，
// 另加本地按日文件落盘（保留 7 天）、敏感信息脱敏与导出，便于故障排查。
import 'dart:async';
import 'dart:io';

import 'package:flutter/foundation.dart';
import 'package:path_provider/path_provider.dart';
import 'package:talker/talker.dart';

/// 文件日志观察者：talker 的每条日志/异常都会回调到这里写文件
class _FileLogObserver extends TalkerObserver {
  const _FileLogObserver();

  @override
  void onLog(TalkerData log) => AppLog._persist(log);

  @override
  void onError(TalkerError err) => AppLog._persist(err);

  @override
  void onException(TalkerException err) => AppLog._persist(err);
}

class AppLog {
  AppLog._();

  /// 保留天数
  static const int keepDays = 7;

  /// talker 实例：全局唯一，网络日志（TalkerDioLogger）也写入这里
  static final Talker talker = Talker(
    observer: const _FileLogObserver(),
    settings: TalkerSettings(
      maxHistoryItems: 1000,
      // 单元测试时不刷控制台；真机 debug 构建保留控制台输出以便调试
      useConsoleLogs: kDebugMode && !Platform.environment.containsKey('FLUTTER_TEST'),
      timeFormat: TimeFormat.timeAndSeconds,
    ),
  );

  static Directory? _dir;
  static String? _logDirPath;
  static bool _fileReady = false;
  static bool _initialized = false;
  static String _currentDay = '';
  static Future<void> _pending = Future<void>.value();

  /// 日志目录（初始化后可用）
  static String? get logDirPath => _logDirPath;

  /// 本地文件落盘是否可用（测试环境或初始化失败时为 false，仅保留内存历史）
  static bool get fileEnabled => _fileReady;

  /// 初始化：创建日志目录、清理过期文件；重复调用无副作用
  static Future<void> init() async {
    if (_initialized) return;
    _initialized = true;
    try {
      final base = await getApplicationDocumentsDirectory();
      final dir = Directory('${base.path}${Platform.pathSeparator}logs');
      if (!await dir.exists()) {
        await dir.create(recursive: true);
      }
      _dir = dir;
      _logDirPath = dir.path;
      _fileReady = true;
      await _pruneOldFiles(dir);
      _currentDay = _day(DateTime.now());
      i('App', '日志系统就绪，目录=${dir.path}');
    } catch (e) {
      // 测试环境无 path_provider 插件时降级为仅内存历史
      _fileReady = false;
      i('App', '日志文件不可用，仅保留内存记录：$e');
    }
  }

  /// info 级操作日志
  static void i(String tag, String message) => talker.info('[$tag] ${sanitize(message)}');

  /// warning 级：业务失败/降级但仍可继续
  static void w(String tag, String message) => talker.warning('[$tag] ${sanitize(message)}');

  /// error 级：异常（可带异常对象与堆栈）
  static void e(String tag, String message, [Object? error, StackTrace? stack]) {
    final text = '[$tag] ${sanitize(message)}';
    if (error == null) {
      talker.error(text);
    } else {
      talker.handle(error, stack, text);
    }
  }

  /// 捕获 Flutter / 平台未处理异常，写入本地日志后再交给默认处理
  static void installErrorHandlers() {
    final previous = FlutterError.onError;
    FlutterError.onError = (details) {
      e('Flutter', '界面异常：${details.exceptionAsString()}', details.exception, details.stack);
      if (previous != null) {
        previous(details);
      } else {
        FlutterError.presentError(details);
      }
    };
    PlatformDispatcher.instance.onError = (error, stack) {
      e('Platform', '未捕获异常', error, stack);
      return false;
    };
  }

  /// 最近的内存日志行（按时间正序，最新在最后）
  static List<String> recentLines({int limit = 300}) {
    final items = talker.history;
    final start = items.length > limit ? items.length - limit : 0;
    return items.sublist(start).map(formatData).toList(growable: false);
  }

  /// 等待未完成的写盘任务
  static Future<void> flush() async {
    try {
      await _pending;
    } catch (_) {
      // 忽略写盘异常，避免阻塞界面
    }
  }

  /// 清空内存历史与当天日志文件
  static Future<void> clear() async {
    await flush();
    talker.cleanHistory();
    final dir = _dir;
    if (dir != null && _fileReady) {
      try {
        final file = File('${dir.path}${Platform.pathSeparator}${_fileName(_currentDay)}');
        if (await file.exists()) {
          await file.writeAsString('', flush: true);
        }
      } catch (_) {
        // 忽略清空失败
      }
    }
    i('App', '日志已清空');
  }

  /// 导出诊断日志到临时文件（供分享/发给维护人员），返回导出文件；失败返回 null
  static Future<File?> exportBundle({Map<String, String>? info}) async {
    await flush();
    try {
      final tmp = await getTemporaryDirectory();
      final now = DateTime.now();
      final out = File(
          '${tmp.path}${Platform.pathSeparator}club-app-log-${_stampFile(now)}.txt');
      final buf = StringBuffer();
      buf.writeln('校园社团管理客户端诊断日志');
      info?.forEach((key, value) => buf.writeln('$key：$value'));
      buf.writeln('导出时间：${_stamp(now)}');
      buf.writeln('日志文件落盘：${_fileReady ? '可用' : '不可用（仅内存记录）'}');
      buf.writeln('----------------------------------------');
      // 优先附当天落盘文件（含完整堆栈），文件不存在时退回内存历史
      String? fileContent;
      final dir = _dir;
      if (dir != null && _fileReady) {
        try {
          final file = File('${dir.path}${Platform.pathSeparator}${_fileName(_currentDay)}');
          if (await file.exists()) {
            final text = await file.readAsString();
            // 最多导出最近约 1MB，避免分享文件过大
            fileContent = text.length > 1024 * 1024
                ? text.substring(text.length - 1024 * 1024)
                : text;
          }
        } catch (_) {
          fileContent = null;
        }
      }
      if (fileContent != null && fileContent.trim().isNotEmpty) {
        buf.write(fileContent);
      } else {
        buf.writeln('（以下为本次运行内存记录）');
        buf.write(recentLines(limit: 1000).join('\n'));
        buf.writeln();
      }
      await out.writeAsString(buf.toString(), flush: true);
      return out;
    } catch (_) {
      return null;
    }
  }

  /// 日志行格式化（同时用于页面展示与文件落盘）
  static String formatData(TalkerData data) {
    final time = _stamp(data.time);
    final title = data.title ?? 'log';
    final level = (data.logLevel ?? LogLevel.info).name.toUpperCase();
    final buf = StringBuffer('$time $level [$title] ${sanitize(data.message?.toString() ?? '')}');
    if (data.exception != null) {
      buf.write(' | ${sanitize(data.exception.toString())}');
    }
    if (data.error != null) {
      buf.write(' | ${sanitize(data.error.toString())}');
    }
    final st = data.stackTrace;
    if (st != null && st != StackTrace.empty) {
      final text = sanitize(st.toString().trim());
      if (text.isNotEmpty) {
        buf.write('\n$text');
      }
    }
    return buf.toString();
  }

  static final RegExp _secretPair = RegExp(
      r'(password|passwd|pwd|token|authorization|idcard|id_card|secret)(["\s:=]+)([^\s,}]+)',
      caseSensitive: false);
  static final RegExp _jwtLike = RegExp(r'eyJ[A-Za-z0-9._-]{20,}');

  /// 敏感信息脱敏：password/token/authorization 等键值与 JWT 形态字符串
  static String sanitize(String input) {
    if (input.isEmpty) return input;
    return input
        .replaceAllMapped(_secretPair, (m) => '${m[1]}${m[2]}***')
        .replaceAll(_jwtLike, '***');
  }

  // ---------------- 内部：文件落盘 ----------------

  static void _persist(TalkerData data) {
    if (!_fileReady) return;
    final line = formatData(data);
    final time = data.time;
    final day = _day(time);
    _pending = _pending.then((_) => _append(day, '$line\n')).catchError((_) {});
  }

  static Future<void> _append(String day, String text) async {
    final dir = _dir;
    if (dir == null) return;
    if (day != _currentDay) {
      _currentDay = day;
      unawaited(_pruneOldFiles(dir));
    }
    try {
      final file = File('${dir.path}${Platform.pathSeparator}${_fileName(day)}');
      if (!await file.exists()) {
        await file.create(recursive: true);
      }
      await file.writeAsString(text, mode: FileMode.append, flush: true);
    } catch (_) {
      _fileReady = false;
    }
  }

  static Future<void> _pruneOldFiles(Directory dir) async {
    try {
      final files = <File>[];
      await for (final entity in dir.list()) {
        if (entity is File) {
          final name = entity.uri.pathSegments.isEmpty ? '' : entity.uri.pathSegments.last;
          if (name.startsWith('club-app-') && name.endsWith('.log')) {
            files.add(entity);
          }
        }
      }
      if (files.length <= keepDays) return;
      files.sort((a, b) => a.path.compareTo(b.path));
      final removeCount = files.length - keepDays;
      for (var i = 0; i < removeCount; i++) {
        try {
          await files[i].delete();
        } catch (_) {
          // 单个文件删除失败不影响其余
        }
      }
    } catch (_) {
      // 清理失败不影响日志功能
    }
  }

  static String _fileName(String day) => 'club-app-$day.log';

  static String _day(DateTime time) =>
      '${time.year.toString().padLeft(4, '0')}-${time.month.toString().padLeft(2, '0')}-${time.day.toString().padLeft(2, '0')}';

  static String _stamp(DateTime time) =>
      '${_day(time)} ${time.hour.toString().padLeft(2, '0')}:${time.minute.toString().padLeft(2, '0')}:${time.second.toString().padLeft(2, '0')}.${time.millisecond.toString().padLeft(3, '0')}';

  static String _stampFile(DateTime time) =>
      '${time.year}${time.month.toString().padLeft(2, '0')}${time.day.toString().padLeft(2, '0')}-'
      '${time.hour.toString().padLeft(2, '0')}${time.minute.toString().padLeft(2, '0')}${time.second.toString().padLeft(2, '0')}';
}
