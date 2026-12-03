// Dio 封装：token 拦截、统一返回结构解析与错误处理
import 'package:dio/dio.dart';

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

  ApiClient()
      : _dio = Dio(BaseOptions(
          baseUrl: AppConfig.apiBase,
          connectTimeout: const Duration(seconds: 10),
          receiveTimeout: const Duration(seconds: 20),
        )) {
    _dio.interceptors.add(InterceptorsWrapper(
      onRequest: (options, handler) {
        // 每次请求读取最新地址，"服务器设置"里修改后立即生效，无需重建 Dio
        options.baseUrl = Session.apiBase;
        final token = Session.token;
        if (token != null && token.isNotEmpty) {
          // 后端鉴权拦截器读取 token 头；Authorization 保留用于兼容旧版网关/代理
          options.headers['token'] = token;
          options.headers['Authorization'] = token;
        }
        handler.next(options);
      },
    ));
  }

  /// 统一解析契约返回 {code,msg,data}，code=200 返回 data，否则抛 ApiException
  Future<dynamic> _request(
    Future<Response<dynamic>> Function() send,
  ) async {
    try {
      final res = await send();
      final body = res.data;
      if (body is Map<String, dynamic>) {
        final code = body['code'] as int? ?? 0;
        final msg = (body['msg'] ?? '请求失败').toString();
        if (code == 200) return body['data'];
        // 410 已过期等统一按契约 msg 抛出
        throw ApiException(code, msg);
      }
      throw ApiException(-1, '返回结构异常');
    } on DioException catch (e) {
      final status = e.response?.statusCode ?? -1;
      final msg = e.response?.data is Map
          ? ((e.response!.data as Map)['msg'] ?? '网络错误').toString()
          : '网络错误，请检查连接';
      if (status == 401) throw ApiException(401, '登录已过期，请重新登录');
      throw ApiException(status, msg);
    }
  }

  Future<dynamic> get(String path, {Map<String, dynamic>? query}) =>
      _request(() => _dio.get(path, queryParameters: query));

  Future<dynamic> post(String path, {dynamic data}) =>
      _request(() => _dio.post(path, data: data));

  Future<dynamic> put(String path, {dynamic data}) =>
      _request(() => _dio.put(path, data: data));

  Future<dynamic> delete(String path) => _request(() => _dio.delete(path));

  /// 下载二进制内容（CSV 导出等），不按 {code,msg,data} 契约解析
  Future<List<int>> download(String path, {Map<String, dynamic>? query}) async {
    try {
      final res = await _dio.get<List<int>>(
        path,
        queryParameters: query,
        options: Options(responseType: ResponseType.bytes),
      );
      return res.data ?? <int>[];
    } on DioException catch (e) {
      final status = e.response?.statusCode ?? -1;
      if (status == 401) throw ApiException(401, '登录已过期，请重新登录');
      throw ApiException(status, '导出失败（HTTP $status）');
    }
  }

  Future<dynamic> upload(String path, String filePath, String fileName,
          {Map<String, dynamic>? extra}) =>
      _request(() => _dio.post(
            path,
            data: FormData.fromMap({
              'file': MultipartFile.fromFileSync(filePath, filename: fileName),
              ...?extra,
            }),
          ));

  Future<dynamic> uploadBytes(String path, List<int> bytes, String fileName,
          {Map<String, dynamic>? extra}) =>
      _request(() => _dio.post(
            path,
            data: FormData.fromMap({
              'file': MultipartFile.fromBytes(bytes, filename: fileName),
              ...?extra,
            }),
          ));
}
