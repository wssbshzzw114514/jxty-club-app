// 诊断日志页：查看本机运行日志、一键导出分享，便于故障时反馈给维护人员
// Flutter 3.47 起弃用 material.dart 并建议改用独立包 material_ui；本项目未声明该依赖（非 SDK 内置），
// 保留 Flutter 内置 material.dart 以避免新增外部依赖与运行期/测试兼容风险。
// ignore: deprecated_member_use
import 'package:flutter/material.dart';
import 'package:share_plus/share_plus.dart';

import '../../core/app_log.dart';
import '../../core/config.dart';
import '../../core/session.dart';
import '../../data/repositories/repositories.dart';
import '../widgets/common.dart';

class DiagnosticLogsPage extends StatefulWidget {
  const DiagnosticLogsPage({super.key});

  @override
  State<DiagnosticLogsPage> createState() => _DiagnosticLogsPageState();
}

class _DiagnosticLogsPageState extends State<DiagnosticLogsPage> {
  final ScrollController _scroll = ScrollController();
  List<String> _lines = const [];
  int _total = 0;
  bool _busy = false;

  @override
  void initState() {
    super.initState();
    _reload(scrollToBottom: true);
  }

  @override
  void dispose() {
    _scroll.dispose();
    super.dispose();
  }

  void _reload({bool scrollToBottom = false}) {
    final lines = AppLog.recentLines(limit: 400);
    setState(() {
      _lines = lines;
      _total = AppLog.talker.history.length;
    });
    if (scrollToBottom) {
      WidgetsBinding.instance.addPostFrameCallback((_) {
        if (_scroll.hasClients) {
          _scroll.jumpTo(_scroll.position.maxScrollExtent);
        }
      });
    }
  }

  Future<void> _exportAndShare() async {
    if (_busy) return;
    setState(() => _busy = true);
    try {
      final file = await AppLog.exportBundle(info: {
        '客户端版本': AppConfig.appVersion,
        '服务器地址': Session.apiBase,
        '数据模式': Session.dataMode,
        '数据源': Repos.isOffline ? '离线演示' : '联网',
        '登录身份': Session.userKind == 2
            ? '管理员'
            : Session.userKind == 1
                ? '教师'
                : Session.userKind == 0
                    ? '学生'
                    : '未登录',
      });
      if (!mounted) return;
      if (file == null) {
        showTip(context, '导出失败，请稍后重试', error: true);
        return;
      }
      await Share.shareXFiles([XFile(file.path)], text: '校园社团管理客户端诊断日志');
    } catch (e) {
      AppLog.e('Diag', '导出诊断日志失败', e);
      if (mounted) showTip(context, '导出失败：$e', error: true);
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  Future<void> _clear() async {
    final ok = await showDialog<bool>(
      context: context,
      builder: (ctx) => AlertDialog(
        title: const Text('清空日志'),
        content: const Text('将清空本机保存的诊断日志（不影响账号与业务数据），确定继续吗？'),
        actions: [
          TextButton(onPressed: () => Navigator.pop(ctx, false), child: const Text('取消')),
          FilledButton(onPressed: () => Navigator.pop(ctx, true), child: const Text('清空')),
        ],
      ),
    );
    if (ok != true) return;
    await AppLog.clear();
    if (mounted) {
      _reload(scrollToBottom: true);
      showTip(context, '日志已清空');
    }
  }

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final logDir = AppLog.logDirPath ?? '（未初始化）';
    final textStyle = TextStyle(
      fontFamily: 'monospace',
      fontSize: 12,
      height: 1.4,
      color: scheme.onSurface,
    );
    return Scaffold(
      appBar: AppBar(
        title: const Text('诊断日志'),
        actions: [
          IconButton(
            tooltip: '刷新',
            icon: const Icon(Icons.refresh),
            onPressed: () => _reload(scrollToBottom: true),
          ),
        ],
      ),
      body: Column(
        children: [
          Container(
            width: double.infinity,
            padding: const EdgeInsets.fromLTRB(16, 12, 16, 12),
            color: scheme.surfaceContainerHighest.withValues(alpha: .45),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text('客户端 v${AppConfig.appVersion} · 内存记录 $_total 条（显示最近 ${_lines.length} 条）',
                    style: Theme.of(context).textTheme.bodySmall),
                const SizedBox(height: 2),
                Text('服务器：${Session.apiBase}（${Repos.isOffline ? '离线演示' : '联网'}）',
                    style: Theme.of(context).textTheme.bodySmall),
                const SizedBox(height: 2),
                Text('日志目录：$logDir${AppLog.fileEnabled ? '' : '（文件落盘不可用）'}',
                    style: Theme.of(context).textTheme.bodySmall),
                const SizedBox(height: 8),
                Row(children: [
                  FilledButton.icon(
                    onPressed: _busy ? null : _exportAndShare,
                    icon: const Icon(Icons.ios_share, size: 18),
                    label: Text(_busy ? '导出中...' : '导出并分享'),
                  ),
                  const SizedBox(width: 8),
                  OutlinedButton.icon(
                    onPressed: _busy ? null : _clear,
                    icon: const Icon(Icons.delete_sweep_outlined, size: 18),
                    label: const Text('清空日志'),
                  ),
                ]),
              ],
            ),
          ),
          Expanded(
            child: _lines.isEmpty
                ? const Center(child: Text('暂无运行日志'))
                : SingleChildScrollView(
                    controller: _scroll,
                    padding: const EdgeInsets.all(12),
                    child: SelectableText(
                      _lines.join('\n'),
                      style: textStyle,
                    ),
                  ),
          ),
        ],
      ),
    );
  }
}
