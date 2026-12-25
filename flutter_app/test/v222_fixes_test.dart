// v2.2.2（F-01~F-08）回归测试：配置 schema 双契约、断连横幅、会话切换、
// 登录校验、考勤 ViewModel 错误返回与报表/配置页构建稳定性。
import 'dart:convert';
import 'dart:io';
import 'dart:typed_data';

import 'package:dio/dio.dart';
// Flutter 3.47 起弃用 material.dart 并建议改用独立包 material_ui；本项目未声明该依赖（非 SDK 内置），
// 保留 Flutter 内置 material.dart 以避免新增外部依赖与运行期/测试兼容风险。
// ignore: deprecated_member_use
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:shared_preferences/shared_preferences.dart';

import 'package:club_app/core/api_client.dart';
import 'package:club_app/core/config.dart';
import 'package:club_app/core/local_store.dart';
import 'package:club_app/core/session.dart';
import 'package:club_app/data/datasources/manage_datasources.dart';
import 'package:club_app/data/models/models.dart';
import 'package:club_app/data/datasources/v110_datasources.dart';
import 'package:club_app/data/repositories/repositories.dart';
import 'package:club_app/viewmodels/manager_admin_viewmodels.dart';
import 'package:club_app/views/login/login_page.dart';
import 'package:club_app/views/v110/v110_pages.dart';
import 'package:club_app/views/widgets/brand_scaffold.dart';
import 'package:club_app/views/widgets/confirm_danger.dart';

/// 假 HTTP 适配器：记录请求并直接回放 JSON，不触达真实网络
class _FakeAdapter implements HttpClientAdapter {
  final List<RequestOptions> requests = [];
  ResponseBody Function(RequestOptions options)? responder;

  @override
  Future<ResponseBody> fetch(
    RequestOptions options,
    Stream<Uint8List>? requestStream,
    Future<void>? cancelFuture,
  ) async {
    requests.add(options);
    final fn = responder;
    if (fn == null) throw const SocketException('connection refused');
    return fn(options);
  }

  @override
  void close({bool force = false}) {}
}

ResponseBody _jsonBody(Object payload, [int status = 200]) =>
    ResponseBody.fromString(
      jsonEncode(payload),
      status,
      headers: {
        Headers.contentTypeHeader: [Headers.jsonContentType],
      },
    );

ApiClient _clientWith(_FakeAdapter adapter) =>
    ApiClient(dio: Dio()..httpClientAdapter = adapter);

void main() {
  TestWidgetsFlutterBinding.ensureInitialized();

  setUpAll(() async {
    SharedPreferences.setMockInitialValues({});
    await Session.init();
    await LocalStore.instance.init();
    await Session.setDataMode('offline');
    await Repos.init();
  });

  setUp(() async {
    ApiClient.connectionProblem.value = null;
    ApiClient.onUnauthorized = null;
    await LocalStore.instance.reset();
    await Repos.reload();
  });

  group('F-01 系统配置 schema 双契约与保存格式', () {
    test('groups 对象契约：按组展开 items，并合并 unknown 老键', () async {
      final adapter = _FakeAdapter();
      adapter.responder = (_) => _jsonBody({
            'code': 200,
            'msg': '查询成功',
            'data': {
              'groups': [
                {
                  'key': 'attendance',
                  'name': '考勤设置',
                  'description': '考勤相关',
                  'items': [
                    {
                      'key': 'attendance.lateMinutes',
                      'label': '迟到线',
                      'type': 'number',
                      'value': '5',
                      'changed': false,
                    },
                    {
                      'key': 'join.apply.enabled',
                      'label': '自主加入社团',
                      'type': 'switch',
                      'value': 'true',
                      'changed': true,
                    },
                  ],
                },
              ],
              'unknown': [
                {'key': 'legacy.custom', 'value': 'keep', 'remark': '老配置'},
              ],
              'updatedAt': '2026-12-23 10:00:00',
            },
          });
      final repo = ConfigV110ApiDataSource(_clientWith(adapter));
      final items = await repo.schema();
      expect(adapter.requests.single.path, '/api/config/schema');
      expect(items.length, 3);
      expect(items[0].group, '考勤设置');
      expect(items[0].name, '迟到线');
      expect(items[0].value, '5');
      expect(items[1].group, '考勤设置');
      expect(items[1].type, 'switch');
      expect(items[2].key, 'legacy.custom');
      expect(items[2].group, '其它');
      expect(items[2].name, contains('legacy.custom'));
      expect(items[2].value, 'keep');
    });

    test('旧版 List 契约：直接按 item 解析，不崩溃', () async {
      final adapter = _FakeAdapter();
      adapter.responder = (_) => _jsonBody({
            'code': 200,
            'msg': '查询成功',
            'data': [
              {
                'key': 'report.periodType',
                'name': '生成周期',
                'group': '业务开关',
                'type': 'select',
                'value': 'daily',
                'options': [
                  {'value': 'daily', 'label': '每天'},
                ],
              },
            ],
          });
      final items = await ConfigV110ApiDataSource(_clientWith(adapter)).schema();
      expect(items.length, 1);
      expect(items.single.key, 'report.periodType');
      expect(items.single.group, '业务开关');
      expect(items.single.options.single.label, '每天');
    });

    test('updateConfig 按服务端契约提交 {configs: values}', () async {
      final adapter = _FakeAdapter();
      adapter.responder = (_) => _jsonBody({'code': 200, 'msg': '保存成功'});
      await ConfigV110ApiDataSource(_clientWith(adapter))
          .updateConfig({'a': '1', 'b': true});
      final req = adapter.requests.single;
      expect(req.method, 'PUT');
      expect(req.path, '/api/config');
      expect(req.data, {'configs': {'a': '1', 'b': true}});
    });
  });

  group('F-02 断连提示与离线横幅', () {
    test('网络异常写入 connectionProblem，成功响应清空', () async {
      final adapter = _FakeAdapter();
      final api = _clientWith(adapter);
      await expectLater(api.get('/api/config/schema'),
          throwsA(isA<ApiException>()));
      expect(ApiClient.connectionProblem.value, isNotNull);
      expect(ApiClient.connectionProblem.value, contains('无法连接服务器'));

      adapter.responder = (_) => _jsonBody({'code': 200, 'data': {}});
      await api.get('/api/config/schema');
      expect(ApiClient.connectionProblem.value, isNull);
    });

    test('401 触发全局 onUnauthorized 回调', () async {
      final adapter = _FakeAdapter();
      adapter.responder = (_) =>
          _jsonBody({'code': 401, 'msg': '未登录'}, 401);
      var called = 0;
      ApiClient.onUnauthorized = () => called++;
      await expectLater(
          _clientWith(adapter).get('/api/auth/providers'),
          throwsA(isA<ApiException>().having((e) => e.code, 'code', 401)));
      expect(called, 1);
    });

    test('离线装配清空 connectionProblem 并置 apiClient = null', () async {
      ApiClient.connectionProblem.value = '断连';
      await Session.setDataMode('offline');
      await Repos.reload();
      expect(ApiClient.connectionProblem.value, isNull);
      expect(Repos.apiClient, isNull);
    });

    testWidgets('BrandScaffold 显示离线模式 / 断连橙色横幅', (tester) async {
      Repos.isOffline = true;
      await tester.pumpWidget(const MaterialApp(
        home: BrandScaffold(title: '测试页', body: SizedBox()),
      ));
      expect(find.textContaining('离线演示模式'), findsOneWidget);

      Repos.isOffline = false;
      ApiClient.connectionProblem.value = '无法连接服务器（请检查网络）';
      await tester.pumpWidget(const MaterialApp(
        home: BrandScaffold(title: '测试页', body: SizedBox()),
      ));
      expect(find.textContaining('无法连接服务器'), findsOneWidget);

      ApiClient.connectionProblem.value = null;
      await tester.pumpWidget(const MaterialApp(
        home: BrandScaffold(title: '测试页', body: SizedBox()),
      ));
      expect(find.textContaining('离线演示模式'), findsNothing);
      expect(find.textContaining('无法连接服务器'), findsNothing);
      Repos.isOffline = true;
    });
  });

  group('F-03 会话与服务器地址切换', () {
    test('setApiBase 清登录态并递增 sessionEpoch', () async {
      final before = sessionEpoch.value;
      await Session.setDataMode('offline');
      await Session.save(
        token: 't-1',
        userKind: 2,
        profile: {'userId': 1, 'nickname': 'admin'},
      );
      await Session.setApiBase('http://10.0.2.2:8888', clearSession: true);
      expect(Session.token, isNull);
      expect(Session.profile, isEmpty);
      expect(sessionEpoch.value, greaterThan(before));
      expect(Session.apiBase, 'http://10.0.2.2:8888');
      // 还原，避免影响后续用例
      await Session.setApiBase('http://192.168.1.100:8888');
    });
  });

  group('F-04 登录前置校验', () {
    test('身份证允许末位 X/x，手机号与密码强度符合服务端规则', () {
      expect(isValidIdCard('360101200901010031'), isTrue);
      expect(isValidIdCard('36010120090101003X'), isTrue);
      expect(isValidIdCard('36010120090101003x'), isTrue);
      expect(isValidIdCard('36010120090101003'), isFalse);
      expect(isValidIdCard('36010120090101003A'), isFalse);
      expect(isValidPhone('13900001001'), isTrue);
      expect(isValidPhone('12900001001'), isFalse);
      expect(isValidPhone('1390000100'), isFalse);
      expect(isStrongPassword('stu12345'), isTrue);
      expect(isStrongPassword('12345678'), isFalse);
      expect(isStrongPassword('abcdefgh'), isFalse);
      expect(isStrongPassword('abc123'), isFalse);
    });
  });

  group('F-05 考勤 ViewModel 结束场次与手动点名', () {
    test('close / manualMark 优先使用 detail.session.id 并返回错误串', () async {
      final spy = _SpyAttendance();
      final origin = Repos.attendance;
      Repos.attendance = spy;
      addTearDown(() => Repos.attendance = origin);

      final vm = AttendanceViewModel();
      vm.current = AttendanceSession.fromJson(LocalStore.instance.sessions.first);
      await vm.loadDetail(102);
      expect(vm.detail!.session.id, 102);

      expect(await vm.close(), isNull);
      expect(spy.closedId, 102);

      expect(await vm.manualMark(1001, 1), isNull);
      expect(spy.markedSessionId, 102);

      spy.fail = true;
      expect(await vm.close(), contains('已结束'));
      expect(await vm.manualMark(1001, 1), contains('已结束'));
    });
  });

  group('F-07 报表工具与系统配置页构建', () {
    testWidgets('ReportToolsPage 有 TabController 不崩溃', (tester) async {
      await tester.pumpWidget(const MaterialApp(home: ReportToolsPage()));
      await tester.pumpAndSettle();
      expect(find.text('逐人明细'), findsOneWidget);
      expect(tester.takeException(), isNull);
    });

    testWidgets('ConfigSchemaPage 输入框打字不重置', (tester) async {
      await tester.pumpWidget(const MaterialApp(home: ConfigSchemaPage()));
      await tester.pumpAndSettle();
      final fields = find.byType(TextField);
      expect(fields, findsWidgets);
      await tester.enterText(fields.first, '新的配置值');
      await tester.pump();
      expect(find.text('新的配置值'), findsOneWidget);
      // 触发重建后输入内容仍在（controller 未随 build 重建）
      await tester.pump(const Duration(milliseconds: 50));
      expect(find.text('新的配置值'), findsOneWidget);
      expect(tester.takeException(), isNull);
    });
  });

  group('F-06 高危确认防连点', () {
    testWidgets('连续点击确认只执行一次 action', (tester) async {
      var calls = 0;
      await tester.pumpWidget(MaterialApp(
        home: Scaffold(
          body: Builder(
            builder: (context) => FilledButton(
              onPressed: () => confirmDanger(
                context,
                title: '危险操作',
                message: '确认删除？',
                verifyPassword: false,
                action: () async {
                  calls++;
                  await Future<void>.delayed(const Duration(milliseconds: 200));
                },
              ),
              child: const Text('打开'),
            ),
          ),
        ),
      ));
      await tester.tap(find.text('打开'));
      await tester.pumpAndSettle();
      expect(find.text('确认执行'), findsOneWidget);
      final confirm = find.byType(FilledButton).last;
      await tester.tap(confirm);
      await tester.pump();
      expect(find.text('执行中...'), findsOneWidget);
      // 提交中按钮禁用，再次点击不会重复触发
      await tester.tap(confirm);
      await tester.pumpAndSettle();
      expect(calls, 1);
    });
  });

  group('§3.4 移动端报表导出（离线占位补齐 / 批量导出二进制契约）', () {
    test('批量导出按二进制流读取 xlsx，不再按 JSON 解析', () async {
      final adapter = _FakeAdapter();
      adapter.responder = (_) => ResponseBody.fromBytes(
            [0x50, 0x4B, 0x03, 0x04],
            200,
            headers: {
              Headers.contentTypeHeader: [
                'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet'
              ],
            },
          );
      final bytes = await ReportV110ApiDataSource(_clientWith(adapter))
          .batchExport([1, 2]);
      expect(bytes, [0x50, 0x4B, 0x03, 0x04]);
      expect(adapter.requests.single.method, 'POST');
      expect(adapter.requests.single.path, '/api/report/batch-export');
      expect(adapter.requests.single.data, {'ids': [1, 2]});
    });

    test('离线报表导出产出真实 CSV（带 BOM），不再是占位文本', () async {
      final repo = Repos.reportV110;
      final one = await repo.exportReport(501);
      final text = utf8.decode(one.sublist(3));
      expect(one.sublist(0, 3), [0xEF, 0xBB, 0xBF]);
      expect(text, contains('程序设计社团'));
      expect(text, contains('报表编号'));
      expect(text, isNot(contains('占位')));
      final batch = await repo.batchExport([501]);
      expect(utf8.decode(batch.sublist(3)), contains('程序设计社团'));
    });
  });

  group('版本同步', () {
    test('appVersion 与 pubspec 一致为 2.2.3', () {
      expect(AppConfig.appVersion, '2.2.3');
    });
  });
}

class _SpyAttendance extends AttendanceMockDataSource {
  int? closedId;
  int? markedSessionId;
  bool fail = false;

  @override
  Future<void> closeSession(int id) async {
    closedId = id;
    if (fail) throw ApiException(410, '该场次已结束，不能修改点名结果');
    await super.closeSession(id);
  }

  @override
  Future<void> manualMark(int sessionId, int userId, int status) async {
    markedSessionId = sessionId;
    if (fail) throw ApiException(410, '该场次已结束，不能修改点名结果');
    await super.manualMark(sessionId, userId, status);
  }
}
