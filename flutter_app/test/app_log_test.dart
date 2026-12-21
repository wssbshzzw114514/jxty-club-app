// 应用日志单元测试：脱敏、分级历史与格式化
import 'package:club_app/core/app_log.dart';
import 'package:flutter_test/flutter_test.dart';

void main() {
  setUp(() {
    AppLog.talker.cleanHistory();
  });

  test('敏感信息脱敏：密码、令牌与 JWT 形态字符串', () {
    final masked = AppLog.sanitize(
        'login password=123456 token: abc.def Authorization: Bearer xyz eyJhbGciOiJIUzI1NiJ9.payload.sig');
    expect(masked, isNot(contains('123456')));
    expect(masked, isNot(contains('abc.def')));
    expect(masked, isNot(contains('Bearer xyz')));
    expect(masked, isNot(contains('eyJhbGciOiJIUzI1NiJ9')));
    expect(masked, contains('password=***'));
  });

  test('info/warning/error 写入 talker 历史并可按行读取', () async {
    AppLog.i('Api', 'GET /api/team/list 成功');
    AppLog.w('Auth', '登录失败：用户名或密码错误');
    AppLog.e('Repos', '探测后端失败', Exception('connection refused'));

    final lines = AppLog.recentLines(limit: 10);
    expect(lines.length, greaterThanOrEqualTo(3));
    final joined = lines.join('\n');
    expect(joined, contains('[Api] GET /api/team/list 成功'));
    expect(joined, contains('[Auth] 登录失败：用户名或密码错误'));
    expect(joined, contains('[Repos] 探测后端失败'));
    expect(joined, contains('connection refused'));
  });

  test('写入日志时自动脱敏，日志消息不残留明文密码', () {
    AppLog.i('Test', '提交 password=secret888 完成');
    final text = AppLog.recentLines(limit: 5).join('\n');
    expect(text, isNot(contains('secret888')));
    expect(text, contains('password=***'));
  });

  test('formatData 输出时间、级别与标题', () {
    AppLog.w('Diagnostic', '示例告警');
    final data = AppLog.talker.history.last;
    final line = AppLog.formatData(data);
    expect(line, contains('WARNING'));
    expect(line, contains('示例告警'));
    expect(RegExp(r'^\d{4}-\d{2}-\d{2} \d{2}:\d{2}:\d{2}').hasMatch(line), isTrue);
  });

  test('clear 清空内存历史', () async {
    AppLog.i('T', 'before clear');
    expect(AppLog.talker.history, isNotEmpty);
    await AppLog.clear();
    // clear 自身会记录一条「日志已清空」
    expect(AppLog.talker.history.length, 1);
  });
}
