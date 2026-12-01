// 数据源基座：mock 资源加载与 API 客户端注入
import 'dart:convert';

import 'package:flutter/services.dart' show rootBundle;

import '../../core/api_client.dart';

/// mock 加载器：assets/mock/ 下文件结构严格等于契约 data 字段（§4）
class MockLoader {
  static Future<dynamic> load(String name) async {
    final str = await rootBundle.loadString('assets/mock/$name');
    return jsonDecode(str);
  }

  static Future<Map<String, dynamic>> loadMap(String name) async {
    final data = await load(name);
    return (data as Map).cast<String, dynamic>();
  }

  static Future<List<dynamic>> loadList(String name) async {
    final data = await load(name);
    return data as List<dynamic>;
  }
}

/// API 数据源基类，持统一 ApiClient
abstract class ApiDataSource {
  final ApiClient api;
  ApiDataSource(this.api);
}
