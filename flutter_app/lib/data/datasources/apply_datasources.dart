// v1.3 加入/退出社团申请数据源（契约 §2.2、§2.4）
import '../../core/api_client.dart';
import '../../core/local_store.dart';
import '../../core/session.dart';
import '../models/models.dart';
import 'base.dart';

String _nowText() => DateTime.now().toLocal().toString().substring(0, 19);

int _currentUserId() {
  final v = Session.profile['userId'];
  return v is int ? v : 0;
}

/// 加入社团申请
abstract class JoinApplyDataSource {
  Future<void> submit(int teamId, String className, String realName,
      String phone, String idCard);
  Future<List<JoinApply>> my();
  Future<List<JoinApply>> list({int? teamId, int? status});
  Future<void> approve(int id);
  Future<void> reject(int id, {String? comment});
}

class JoinApplyApiDataSource extends ApiDataSource implements JoinApplyDataSource {
  JoinApplyApiDataSource(super.api);

  @override
  Future<void> submit(int teamId, String className, String realName,
          String phone, String idCard) async =>
      api.post('/api/join-apply', data: {
        'teamId': teamId,
        'className': className,
        'realName': realName,
        'phone': phone,
        'idCard': idCard,
      });

  @override
  Future<List<JoinApply>> my() async =>
      ((await api.get('/api/join-apply/my')) as List)
          .map((e) => JoinApply.fromJson((e as Map).cast<String, dynamic>()))
          .toList();

  @override
  Future<List<JoinApply>> list({int? teamId, int? status}) async =>
      ((await api.get('/api/join-apply/list', query: {
        if (teamId != null) 'teamId': teamId,
        if (status != null) 'status': status,
      })) as List)
          .map((e) => JoinApply.fromJson((e as Map).cast<String, dynamic>()))
          .toList();

  @override
  Future<void> approve(int id) async =>
      api.put('/api/join-apply/$id/approve', data: {});

  @override
  Future<void> reject(int id, {String? comment}) async =>
      api.put('/api/join-apply/$id/reject', data: {'comment': comment});
}

class JoinApplyMockDataSource implements JoinApplyDataSource {
  final LocalStore _store = LocalStore.instance;

  @override
  Future<void> submit(int teamId, String className, String realName,
      String phone, String idCard) async {
    final uid = _currentUserId();
    if (uid == 0) throw ApiException(401, '请先登录');
    if (className.trim().isEmpty ||
        realName.trim().isEmpty ||
        phone.trim().isEmpty ||
        idCard.trim().isEmpty) {
      throw ApiException(400, '请完整填写班级、姓名、联系方式、身份证号');
    }
    if (!RegExp(r'^\d{17}[\dXx]$').hasMatch(idCard.trim())) {
      throw ApiException(400, '身份证号格式不正确');
    }
    if (!RegExp(r'^1\d{10}$').hasMatch(phone.trim())) {
      throw ApiException(400, '联系方式格式不正确');
    }
    final existsMember = _store.members.any((m) =>
        m['teamId'] == teamId && m['userId'] == uid && m['status'] == 1);
    if (existsMember) throw ApiException(400, '你已是该社团成员');
    final pending = _store.joinApplies.any((a) =>
        a['teamId'] == teamId && a['userId'] == uid && a['status'] == 0);
    if (pending) throw ApiException(400, '你已提交过该社团的申请，请等待审核');

    final team = _store.teams.firstWhere((t) => t['id'] == teamId,
        orElse: () => <String, dynamic>{'teamName': ''});
    final mask = _maskIdCard(idCard.trim());
    _store.joinApplies.add({
      'id': _store.nextId('joinApplies'),
      'teamId': teamId,
      'teamName': team['teamName'],
      'userId': uid,
      'className': className.trim(),
      'realName': realName.trim(),
      'phone': phone.trim(),
      'idCardHash': 'sha256-mock',
      'idCardMask': mask,
      'status': 0,
      'applyTime': _nowText(),
      'reviewComment': null,
    });
    await _store.persist();
  }

  @override
  Future<List<JoinApply>> my() async {
    final uid = _currentUserId();
    return _store.joinApplies
        .where((a) => a['userId'] == uid)
        .map((e) => JoinApply.fromJson(e))
        .toList();
  }

  @override
  Future<List<JoinApply>> list({int? teamId, int? status}) async {
    return _store.joinApplies.where((a) {
      if (teamId != null && a['teamId'] != teamId) return false;
      if (status != null && a['status'] != status) return false;
      return true;
    }).map((e) => JoinApply.fromJson(e)).toList();
  }

  @override
  Future<void> approve(int id) async {
    final apply = _store.joinApplies.firstWhere((a) => a['id'] == id,
        orElse: () => throw ApiException(404, '申请不存在'));
    apply['status'] = 1;
    // 成为普通成员
    final uid = apply['userId'] as int? ?? 0;
    final teamId = apply['teamId'] as int? ?? 0;
    final exists = _store.members.any((m) =>
        m['teamId'] == teamId && m['userId'] == uid && m['status'] == 1);
    if (!exists) {
      _store.members.add({
        'id': _store.nextId('members'),
        'teamId': teamId,
        'userId': uid,
        'nickName': (apply['realName'] ?? '').toString(),
        'role': 0,
        'status': 1,
        'joinTime': _nowText(),
      });
    }
    await _store.persist();
  }

  @override
  Future<void> reject(int id, {String? comment}) async {
    final apply = _store.joinApplies.firstWhere((a) => a['id'] == id,
        orElse: () => throw ApiException(404, '申请不存在'));
    apply['status'] = 2;
    apply['reviewComment'] = comment;
    await _store.persist();
  }

  String _maskIdCard(String idCard) {
    if (idCard.length < 7) return idCard;
    final head = idCard.substring(0, 3);
    final tail = idCard.substring(idCard.length - 4);
    final mid = idCard.length - 7;
    return head + '*' * mid + tail;
  }
}

/// 退出社团申请
abstract class QuitApplyDataSource {
  Future<void> submit(int teamId, {String? reason});
  Future<List<QuitApply>> list({int? teamId, int? status});
  Future<void> approve(int id);
  Future<void> reject(int id);
}

class QuitApplyApiDataSource extends ApiDataSource implements QuitApplyDataSource {
  QuitApplyApiDataSource(super.api);

  @override
  Future<void> submit(int teamId, {String? reason}) async =>
      api.post('/api/quit-apply', data: {'teamId': teamId, 'reason': reason});

  @override
  Future<List<QuitApply>> list({int? teamId, int? status}) async =>
      ((await api.get('/api/quit-apply/list', query: {
        if (teamId != null) 'teamId': teamId,
        if (status != null) 'status': status,
      })) as List)
          .map((e) => QuitApply.fromJson((e as Map).cast<String, dynamic>()))
          .toList();

  @override
  Future<void> approve(int id) async => api.put('/api/quit-apply/$id/approve', data: {});

  @override
  Future<void> reject(int id) async => api.put('/api/quit-apply/$id/reject', data: {});
}

class QuitApplyMockDataSource implements QuitApplyDataSource {
  final LocalStore _store = LocalStore.instance;

  @override
  Future<void> submit(int teamId, {String? reason}) async {
    final uid = _currentUserId();
    if (uid == 0) throw ApiException(401, '请先登录');
    final member = _store.members.where((m) =>
        m['teamId'] == teamId && m['userId'] == uid && m['status'] == 1);
    if (member.isEmpty) throw ApiException(400, '你不在该社团中');
    final pending = _store.quitApplies.any((a) =>
        a['teamId'] == teamId && a['userId'] == uid && a['status'] == 0);
    if (pending) throw ApiException(400, '你已提交过退出申请，请等待审核');

    final team = _store.teams.firstWhere((t) => t['id'] == teamId,
        orElse: () => <String, dynamic>{'teamName': ''});
    final nick = Session.nickname;
    _store.quitApplies.add({
      'id': _store.nextId('quitApplies'),
      'teamId': teamId,
      'teamName': team['teamName'],
      'userId': uid,
      'realName': nick,
      'reason': reason,
      'status': 0,
      'applyTime': _nowText(),
    });
    await _store.persist();
  }

  @override
  Future<List<QuitApply>> list({int? teamId, int? status}) async {
    return _store.quitApplies.where((a) {
      if (teamId != null && a['teamId'] != teamId) return false;
      if (status != null && a['status'] != status) return false;
      return true;
    }).map((e) => QuitApply.fromJson(e)).toList();
  }

  @override
  Future<void> approve(int id) async {
    final apply = _store.quitApplies.firstWhere((a) => a['id'] == id,
        orElse: () => throw ApiException(404, '申请不存在'));
    apply['status'] = 1;
    // 成员逻辑退出
    final uid = apply['userId'] as int? ?? 0;
    final teamId = apply['teamId'] as int? ?? 0;
    for (final m in _store.members) {
      if (m['teamId'] == teamId && m['userId'] == uid && m['status'] == 1) {
        m['status'] = 0;
      }
    }
    await _store.persist();
  }

  @override
  Future<void> reject(int id) async {
    final apply = _store.quitApplies.firstWhere((a) => a['id'] == id,
        orElse: () => throw ApiException(404, '申请不存在'));
    apply['status'] = 2;
    await _store.persist();
  }
}
