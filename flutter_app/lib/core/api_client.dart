// Dio 封装：token 拦截、统一返回结构解析与错误处理
import 'dart:io' show Platform;

import 'package:dio/dio.dart';
import 'package:flutter/foundation.dart' show ValueNotifier, VoidCallback;
import 'package:talker/talker.dart';
import 'package:talker_dio_logger/talker_dio_logger.dart';

import 'app_log.dart';
import 'config.dart';
import 'session.dart';

/// 业务异常：code != 200 或服务不可达
class ApiException implements Exception {
  final int code;
  final String message;

  ApiException(this.code, this.message);

  @override
  String toString() => message;
}

class ApiClient {
  final Dio _dio;
  /// 单元测试可注入带假 HttpClientAdapter 的 Dio，避免真实网络请求
  final bool _injected;

  /// v2.2.2：网络连接异常时写入可读原因，成功响应自动清空；
  /// BrandScaffold 据此显示顶部横幅，不再依赖启动时的 Repos.lastProbe。
  static final ValueNotifier<String?> connectionProblem = ValueNotifier<String?>(null);

  /// v2.2.2：全局 401 回调（清会话并重建 Provider 树），由 main() 注册
  static VoidCallback? onUnauthorized;

  ApiClient({Dio? dio})
      : _injected = dio != null,
        _dio = dio ??
            Dio(BaseOptions(
              baseUrl: AppConfig.apiBase,
              connectTimeout: const Duration(seconds: 10),
              receiveTimeout: const Duration(seconds: 20),
            )) {
    _dio.interceptors.add(InterceptorsWrapper(
      onRequest: (options, handler) {
        // 每次请求读取最新地址，"服务器设置"里修改后立即生效，无需重建 Dio
        if (!_injected) options.baseUrl = Session.apiBase;
        final token = Session.token;
        if (token != null && token.isNotEmpty) {
          // 后端鉴权拦截器读取 token 头；Authorization 保留用于兼容旧版网关/代理
          options.headers['token'] = token;
          options.headers['Authorization'] = token;
        }
        // 服务端操作日志据此识别客户端版本与平台，排查故障时可区分版本
        final platform = Platform.isAndroid ? 'android' : Platform.operatingSystem;
        options.headers['X-Client-Info'] = 'club_app/${AppConfig.appVersion} ($platform)';
        handler.next(options);
      },
    ));
    // v2.2.0：开源 talker_dio_logger 记录请求/响应/网络异常；
    // 关闭请求体、响应体与请求头输出，避免密码、token 等敏感内容进入日志
    _dio.interceptors.add(TalkerDioLogger(
      talker: AppLog.talker,
      settings: const TalkerDioLoggerSettings(
        logLevel: LogLevel.info,
        printRequestData: false,
        printRequestHeaders: false,
        printResponseData: false,
        printResponseHeaders: false,
        printResponseMessage: true,
        printResponseTime: true,
        printErrorData: false,
        printErrorHeaders: false,
        printErrorMessage: true,
        printRequestExtra: false,
        printResponseRedirects: false,
      ),
    ));
  }

  /// 统一解析契约返回 {code,msg,data}，code=200 返回 data，否则抛 ApiException。
  /// 只记录方法+路径，不记录请求体（登录、改密等含明文密码）。
  Future<dynamic> _request(
    String method,
    String path,
    Future<Response<dynamic>> Function() send,
  ) async {
    final sw = Stopwatch()..start();
    try {
      final res = await send();
      // 服务端有响应即代表链路正常，清除此前的断连提示
      connectionProblem.value = null;
      final body = res.data;
      if (body is Map<String, dynamic>) {
        final code = body['code'] as int? ?? 0;
        final msg = (body['msg'] ?? '请求失败').toString();
        if (code == 200) return body['data'];
        // 410 已过期等统一按契约 msg 抛出
        AppLog.w('Api', '$method $path 失败 code=$code msg=$msg 耗时=${sw.elapsedMilliseconds}ms');
        throw ApiException(code, msg);
      }
      AppLog.w('Api', '$method $path 返回结构异常 耗时=${sw.elapsedMilliseconds}ms');
      throw ApiException(-1, '返回结构异常');
    } on DioException catch (e) {
      final status = e.response?.statusCode ?? -1;
      final msg = e.response?.data is Map
          ? ((e.response!.data as Map)['msg'] ?? '网络错误').toString()
          : '网络错误，请检查连接';
      AppLog.e(
        'Api',
        '$method $path 网络异常 status=$status type=${e.type.name} msg=$msg 耗时=${sw.elapsedMilliseconds}ms',
        e,
      );
      if (e.response == null) {
        connectionProblem.value = _describeConnectionError(e);
      }
      if (status == 401) {
        onUnauthorized?.call();
        throw ApiException(401, '登录已过期，请重新登录');
      }
      throw ApiException(status, msg);
    }
  }

  static String _describeConnectionError(DioException e) => switch (e.type) {
        DioExceptionType.connectionTimeout ||
        DioExceptionType.sendTimeout ||
        DioExceptionType.receiveTimeout =>
          '连接超时（请确认服务端已启动、地址与端口正确）',
        DioExceptionType.cancel => '请求已取消',
        _ => '无法连接服务器（请检查网络、服务端是否已启动）',
      };

  Future<dynamic> get(String path, {Map<String, dynamic>? query}) =>
      _request('GET', path, () => _dio.get(path, queryParameters: query));

  Future<dynamic> post(String path, {dynamic data}) =>
      _request('POST', path, () => _dio.post(path, data: data));

  Future<dynamic> put(String path, {dynamic data}) =>
      _request('PUT', path, () => _dio.put(path, data: data));

  Future<dynamic> delete(String path) => _request('DELETE', path, () => _dio.delete(path));

  /// 下载二进制内容（CSV 导出等），不按 {code,msg,data} 契约解析
  Future<List<int>> download(String path, {Map<String, dynamic>? query}) async {
    final sw = Stopwatch()..start();
    try {
      final res = await _dio.get<List<int>>(
        path,
        queryParameters: query,
        options: Options(responseType: ResponseType.bytes),
      );
      connectionProblem.value = null;
      final bytes = res.data ?? <int>[];
      AppLog.i('Api', 'GET $path 下载 ${bytes.length} 字节 耗时=${sw.elapsedMilliseconds}ms');
      return bytes;
    } on DioException catch (e) {
      final status = e.response?.statusCode ?? -1;
      AppLog.e('Api', 'GET $path 下载失败 status=$status 耗时=${sw.elapsedMilliseconds}ms', e);
      if (e.response == null) {
        connectionProblem.value = _describeConnectionError(e);
      }
      if (status == 401) {
        onUnauthorized?.call();
        throw ApiException(401, '登录已过期，请重新登录');
      }
      throw ApiException(status, '导出失败（HTTP $status）');
    }
  }

  /// POST 并返回二进制内容（批量报表导出等接口直接返回 xlsx 文件流）
  Future<List<int>> postBytes(String path, {Object? data}) async {
    final sw = Stopwatch()..start();
    try {
      final res = await _dio.post<List<int>>(
        path,
        data: data,
        options: Options(responseType: ResponseType.bytes),
      );
      connectionProblem.value = null;
      final bytes = res.data ?? <int>[];
      AppLog.i('Api', 'POST $path 下载 ${bytes.length} 字节 耗时=${sw.elapsedMilliseconds}ms');
      return bytes;
    } on DioException catch (e) {
      final status = e.response?.statusCode ?? -1;
      AppLog.e('Api', 'POST $path 下载失败 status=$status 耗时=${sw.elapsedMilliseconds}ms', e);
      if (e.response == null) {
        connectionProblem.value = _describeConnectionError(e);
      }
      if (status == 401) {
        onUnauthorized?.call();
        throw ApiException(401, '登录已过期，请重新登录');
      }
      throw ApiException(status, '导出失败（HTTP $status）');
    }
  }

  Future<dynamic> upload(String path, String filePath, String fileName,
          {Map<String, dynamic>? extra}) =>
      _request('POST', path, () => _dio.post(
            path,
            data: FormData.fromMap({
              'file': MultipartFile.fromFileSync(filePath, filename: fileName),
              ...?extra,
            }),
          ));

  Future<dynamic> uploadBytes(String path, List<int> bytes, String fileName,
          {Map<String, dynamic>? extra}) =>
      _request('POST', path, () => _dio.post(
            path,
            data: FormData.fromMap({
              'file': MultipartFile.fromBytes(bytes, filename: fileName),
              ...?extra,
            }),
          ));
}
