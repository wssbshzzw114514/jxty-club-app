// 浏览类数据源：登录 / 首页 / 社团 / 活动公告 / 报名 / 通知 / 总览 / 成立审批
import '../../core/api_client.dart';
import '../../core/local_store.dart';
import '../../core/session.dart';
import '../models/models.dart';
import 'base.dart';

/// 当前登录用户 id（Session.userId getter 由双模式改造提供，这里做兼容读取）
int _currentUserId() {
  final v = Session.profile['userId'];
  return v is int ? v : 0;
}

String _nowText() => DateTime.now().toLocal().toString().substring(0, 19);

/// 登录与身份（§1.1、§2.1）
///
/// v1.8：学生身份识别改为「身份证核验一次性绑定 + 手机号独立密码登录」。
/// 核验（班级+姓名+身份证号）只用于首次绑定，绑定后日常用手机号+密码登录，
/// 避免「知道身份证号就能登进别人账号」。
abstract class AuthDataSource {
  Future<AuthProviders> providers();
  /// 首次绑定：核验花名册并写入手机号与自设密码
  Future<LoginResult> studentBind(
      String className, String realName, String idCard, String phone, String password);
  /// 手机号 + 密码登录（学生日常入口）
  Future<LoginResult> studentLogin(String phone, String password);
  /// 仅核对身份不登录（忘记密码时确认身份）
  Future<bool> studentVerify(String className, String realName, String idCard);
  Future<LoginResult> teacherLogin(String username, String password);
}

class AuthApiDataSource extends ApiDataSource implements AuthDataSource {
  AuthApiDataSource(super.api);

  @override
  Future<AuthProviders> providers() async =>
      AuthProviders.fromJson(await api.get('/api/auth/providers'));

  @override
  Future<LoginResult> studentBind(String className, String realName, String idCard,
      String phone, String password) async =>
      LoginResult.fromJson(await api.post('/api/auth/student-bind', data: {
        'className': className,
        'realName': realName,
        'idCard': idCard,
        'phone': phone,
        'password': password,
      }));

  @override
  Future<LoginResult> studentLogin(String phone, String password) async =>
      LoginResult.fromJson(await api.post('/api/auth/student-login', data: {
        'phone': phone,
        'password': password,
      }));

  @override
  Future<bool> studentVerify(String className, String realName, String idCard) async {
    final data = await api.post('/api/auth/student-verify', data: {
      'className': className,
      'realName': realName,
      'idCard': idCard,
    });
    return data is Map && data['matched'] == true;
  }

  @override
  Future<LoginResult> teacherLogin(String username, String password) async =>
      LoginResult.fromJson(await api.post('/api/user/login', data: {
        'username': username,
        'password': password,
      }));
}

class AuthMockDataSource implements AuthDataSource {
  final LocalStore _store = LocalStore.instance;

  @override
  Future<AuthProviders> providers() async =>
      AuthProviders(wechat: false);

  /// 离线模式：按演示花名册校验（身份证明文存在演示数据里）
  Map<String, dynamic>? _matchRoster(
      String className, String realName, String idCard) {
    return _store.roster.cast<Map<String, dynamic>?>().firstWhere(
          (s) =>
              s != null &&
              s['className'] == className.trim() &&
              s['realName'] == realName.trim() &&
              s['idCard'] == idCard.trim() &&
              s['status'] == 1,
          orElse: () => null,
        );
  }

  @override
  Future<LoginResult> studentBind(String className, String realName, String idCard,
      String phone, String password) async {
    final matched = _matchRoster(className, realName, idCard);
    if (matched == null) {
      throw ApiException(400, '信息不匹配，请联系管理员核对花名册');
    }
    if (!RegExp(r'^1[3-9]\d{9}$').hasMatch(phone.trim())) {
      throw ApiException(400, '手机号格式不正确');
    }
    if (password.length < 8 ||
        RegExp(r'^\d+$').hasMatch(password) ||
        RegExp(r'^[A-Za-z]+$').hasMatch(password)) {
      throw ApiException(400, '密码需至少 8 位且同时包含字母和数字');
    }
    final uid = matched['userId'] as int? ?? 0;
    // 演示数据里记录绑定关系，方便离线重复登录
    matched['phone'] = phone.trim();
    matched['password'] = password;
    matched['bindStatus'] = 1;
    await _store.persist();
    return LoginResult(
      token: 'offline-stu-$uid',
      userId: uid,
      username: matched['realName'].toString(),
      nickname: matched['realName'].toString(),
      isAdmin: false,
      userKind: 0,
      bound: true,
    );
  }

  @override
  Future<LoginResult> studentLogin(String phone, String password) async {
    final matched = _store.roster.cast<Map<String, dynamic>?>().firstWhere(
          (s) => s != null && s['phone'] == phone.trim() && s['status'] == 1,
          orElse: () => null,
        );
    if (matched == null) {
      throw ApiException(400, '手机号或密码错误');
    }
    final bound = matched['bindStatus'] == 1 && matched['password'] != null;
    if (!bound || matched['password'] != password) {
      throw ApiException(400, '手机号或密码错误');
    }
    final uid = matched['userId'] as int? ?? 0;
    return LoginResult(
      token: 'offline-stu-$uid',
      userId: uid,
      username: matched['realName'].toString(),
      nickname: matched['realName'].toString(),
      isAdmin: false,
      userKind: 0,
      bound: true,
    );
  }

  @override
  Future<bool> studentVerify(String className, String realName, String idCard) async =>
      _matchRoster(className, realName, idCard) != null;

  @override
  Future<LoginResult> teacherLogin(String username, String password) async {
    if (password.isEmpty) throw ApiException(400, '请输入密码');
    final name = username.trim();
    // v1.2：先查管理员集合（含超管），命中即按管理员身份登录
    final Map<String, dynamic>? adminRow =
        _store.admins.cast<Map<String, dynamic>?>().firstWhere(
              (a) => a != null && a['username'] == name && a['password'] == password,
              orElse: () => null,
            );
    if (adminRow != null) {
      if ((adminRow['status'] as int? ?? 1) != 1) {
        throw ApiException(403, '账号已被禁用');
      }
      final isSuper = adminRow['isSuper'] == 1 || adminRow['isSuper'] == true;
      final id = adminRow['id'] as int? ?? 0;
      return LoginResult(
        token: isSuper ? 'offline-admin-token' : 'offline-admin-token-$id',
        userId: id,
        username: adminRow['username'].toString(),
        nickname: (adminRow['realName'] ?? adminRow['username']).toString(),
        isAdmin: true,
        userKind: 2,
        isSuper: isSuper,
        permissions: parsePermissions(adminRow['permissions']),
      );
    }
    final Map<String, dynamic>? matched = _store.accounts.cast<Map<String, dynamic>?>().firstWhere(
      (a) =>
          a != null &&
          a['username'] == name &&
          a['password'] == password,
      orElse: () => null,
    );
    if (matched == null) throw ApiException(400, '账号或密码错误');
    if ((matched['disabled'] as int? ?? 0) == 1) {
      throw ApiException(403, '账号已被禁用');
    }
    final kind = matched['userKind'] as int? ?? 1;
    return LoginResult(
      token: kind == 2 ? 'offline-admin-token' : 'offline-teacher-token',
      userId: matched['userId'] as int? ?? 0,
      username: matched['username'].toString(),
      nickname: matched['nickname'].toString(),
      isAdmin: kind == 2,
      userKind: kind,
    );
  }
}

/// 首页聚合（§2.7）
abstract class HomeDataSource {
  Future<HomeBootstrap> bootstrap();
}

class HomeApiDataSource extends ApiDataSource implements HomeDataSource {
  HomeApiDataSource(super.api);

  @override
  Future<HomeBootstrap> bootstrap() async =>
      HomeBootstrap.fromJson(await api.get('/api/home/bootstrap'));
}

class HomeMockDataSource implements HomeDataSource {
  final LocalStore _store = LocalStore.instance;

  @override
  Future<HomeBootstrap> bootstrap() async {
    final cfg = _store.configs;
    final news = _store.news;
    final notices = news.where((n) => n['newsType'] == 'notice').toList();
    final activities = news.where((n) => n['newsType'] == 'activity').toList()
      ..sort((a, b) => (b['startTime'] ?? '').toString().compareTo((a['startTime'] ?? '').toString()));
    return HomeBootstrap(
      carousels: List.generate(3, (i) => (
            imageUrl: (cfg['carousel.$i'] ?? '').toString(),
            linkUrl: (cfg['carousel.$i.link'] ?? '').toString(),
          )),
      notices: notices.map((e) => News.fromJson(e)).toList(),
      recommendTeams: _store.teams.map((e) => Team.fromJson(e)).toList(),
      latestActivities: activities.take(3).map((e) => News.fromJson(e)).toList(),
      welcome: (cfg['home.welcome'] ?? '欢迎回来，愿社团生活丰富多彩！').toString(),
    );
  }
}

/// 社团浏览与我的社团（§1.2）
abstract class ClubDataSource {
  Future<List<Team>> myTeams();
  /// v1.12 BUG-23：我加入的所有社团（含 role=0 普通成员）。
  /// `/api/club/my` 只返回 role>=2 的「我管理的」，学生查看我的社团/退社必须用本方法。
  Future<List<Team>> joinedTeams();
  Future<PageData<Team>> teamList({int currentPage = 1, int? categoryId, String? keyword});
  Future<Team> teamDetail(int id);
  Future<List<Category>> categories();
  Future<void> join(int teamId);
  Future<void> quit(int teamId);
  Future<List<Member>> members(int teamId);
  Future<void> addMember(int teamId, int userId, {int role = 2});
  /// 移出成员（按 member 主键）
  Future<void> removeMember(int teamId, int memberId);
  /// v1.4：批量移出成员（按 member 主键）
  Future<void> batchRemoveMembers(int teamId, List<int> memberIds);
  /// v1.4：设置成员角色（0 普通 / 1 管理员 / 2 社长）
  Future<void> setMemberRole(int teamId, int memberId, int role);
  /// v1.4：批量删除社团
  Future<void> batchDeleteTeams(List<int> ids);
  /// v1.4：批量创建社团（按名称，重名自动跳过）
  Future<void> batchCreateTeams(List<String> names);
  /// v1.4：重命名社团
  Future<void> updateTeam(int id, String name);
  Future<PageData<Member>> memberPage(int teamId, {int currentPage = 1});
  Future<void> publishActivity(
      int teamId, String title, String content, String? location, String? startTime);
  /// v1.3 联系社长（§2.1）：返回社长姓名+手机号
  Future<List<PresidentContact>> president(int teamId);
  /// v1.3 我管理的社团（§4.1）：role∈{2,3} 且 status=1
  Future<List<ManagedTeam>> myManaged();
  /// v1.8：批量添加花名册学生到社团（rosterIds 为花名册 ID）
  Future<int> batchAddMembers(int teamId, List<int> rosterIds, {int role = 0});
  /// v1.8：已删除社团列表（可找回）
  Future<List<ArchivedTeam>> archivedTeams();
  /// v1.8：恢复已删除社团
  Future<void> restoreTeam(int archiveId);
  /// v1.8：彻底删除归档记录（不再找回）
  Future<void> purgeArchive(int archiveId);
}

class ClubApiDataSource extends ApiDataSource implements ClubDataSource {
  ClubApiDataSource(super.api);

  @override
  Future<List<Team>> myTeams() async {
    final data = await api.get('/api/club/my');
    return (data as List<dynamic>)
        .map((e) => Team.fromJson((e as Map).cast<String, dynamic>()))
        .toList();
  }

  @override
  Future<List<Team>> joinedTeams() async {
    // MemberController.list 强制 userId=当前用户、无 role 过滤；分页默认 10，显式放大。
    final data = await api.get('/api/member/list', query: {
      'currentPage': 1,
      'pageSize': 100,
    });
    final page = PageData<Map<String, dynamic>>.fromJson(
      (data as Map).cast<String, dynamic>(),
      (json) => (json as Map).cast<String, dynamic>(),
    );
    return page.records
        .where((m) => m['status'] == null || m['status'] == 1)
        .map((m) => Team(
              id: m['teamId'] as int? ?? 0,
              teamName: (m['teamName'] ?? '').toString(),
            ))
        .toList();
  }

  @override
  Future<PageData<Team>> teamList(
          {int currentPage = 1, int? categoryId, String? keyword}) async =>
      PageData.fromJson(
        (await api.get('/api/team/list', query: {
          'currentPage': currentPage,
          // 社团总数不设上限（真实库 22 个、可继续增），默认 10 会截断列表与下拉
          'pageSize': 100,
          if (categoryId != null) 'categoryId': categoryId,
          // 服务端 TeamPage 只认 name / keyword，原 teamName 参数被忽略
          if (keyword != null && keyword.isNotEmpty) 'keyword': keyword,
        }) as Map)
            .cast<String, dynamic>(),
        Team.fromJson,
      );

  @override
  Future<Team> teamDetail(int id) async =>
      Team.fromJson((await api.get('/api/team/$id') as Map).cast<String, dynamic>());

  @override
  Future<List<Category>> categories() async {
    final data = await api.get('/api/category/list');
    final list = data is Map ? (data['records'] as List? ?? []) : data as List;
    return list
        .map((e) => Category.fromJson((e as Map).cast<String, dynamic>()))
        .toList();
  }

  @override
  Future<void> join(int teamId) => api.post('/api/team-apply', data: {'teamId': teamId});

  @override
  Future<void> quit(int teamId) => api.delete('/api/club/$teamId/members/me');

  @override
  Future<List<Member>> members(int teamId) async =>
      memberPage(teamId).then((p) => p.records);

  @override
  Future<PageData<Member>> memberPage(int teamId, {int currentPage = 1}) async =>
      PageData.fromJson(
        (await api.get('/api/club/$teamId/members',
                query: {'currentPage': currentPage, 'pageSize': 50}) as Map)
            .cast<String, dynamic>(),
        Member.fromJson,
      );

  @override
  Future<void> addMember(int teamId, int userId, {int role = 2}) =>
      api.post('/api/club/$teamId/members', data: {'userId': userId, 'role': role});

  @override
  Future<void> removeMember(int teamId, int memberId) =>
      api.delete('/api/club/$teamId/member/$memberId');

  @override
  Future<void> batchRemoveMembers(int teamId, List<int> memberIds) =>
      api.post('/api/club/$teamId/members/batch-remove', data: {'ids': memberIds});

  @override
  Future<void> setMemberRole(int teamId, int memberId, int role) =>
      api.put('/api/club/$teamId/member/$memberId', data: {'role': role});

  @override
  Future<void> batchDeleteTeams(List<int> ids) =>
      api.post('/api/team/batch-delete', data: {'ids': ids});

  @override
  Future<void> batchCreateTeams(List<String> names) =>
      api.post('/api/team/batch-create', data: {'names': names});

  @override
  Future<void> updateTeam(int id, String name) =>
      api.put('/api/team', data: {'id': id, 'name': name});

  @override
  Future<void> publishActivity(int teamId, String title, String content,
          String? location, String? startTime) =>
      api.post('/api/club/$teamId/news', data: {
        'title': title,
        'content': content,
        'newsType': 'activity',
        if (location != null) 'location': location,
        if (startTime != null) 'startTime': startTime,
      });

  @override
  Future<List<PresidentContact>> president(int teamId) async =>
      (await api.get('/api/team/$teamId/president') as List)
          .map((e) =>
              PresidentContact.fromJson((e as Map).cast<String, dynamic>()))
          .toList();

  @override
  Future<int> batchAddMembers(int teamId, List<int> rosterIds, {int role = 0}) async {
    if (rosterIds.isEmpty) return 0;
    final data = await api.post('/api/team/$teamId/members/batch-add', data: {
      'rosterIds': rosterIds,
      'role': role,
    });
    final map = (data as Map).cast<String, dynamic>();
    return (map['added'] as num?)?.toInt() ?? 0;
  }

  @override
  Future<List<ArchivedTeam>> archivedTeams() async {
    final data = await api.get('/api/team/archived');
    return (data as List<dynamic>)
        .map((e) => ArchivedTeam.fromJson((e as Map).cast<String, dynamic>()))
        .toList();
  }

  @override
  Future<void> restoreTeam(int archiveId) async =>
      api.post('/api/team/archive/$archiveId/restore');

  @override
  Future<void> purgeArchive(int archiveId) async =>
      api.delete('/api/team/archive/$archiveId');

  @override
  Future<List<ManagedTeam>> myManaged() async =>
      (await api.get('/api/member/my-managed') as List)
          .map((e) => ManagedTeam.fromJson((e as Map).cast<String, dynamic>()))
          .toList();
}

class ClubMockDataSource implements ClubDataSource {
  final LocalStore _store = LocalStore.instance;

  /// 成员关系变动后 memberCount 实时由 members 计算，供列表/首页复用
  Map<String, dynamic> _teamJson(Map<String, dynamic> team) => {
        ...team,
        'memberCount': _store.members
            .where((m) => m['teamId'] == team['id'] && m['status'] == 1)
            .length,
      };

  @override
  Future<List<Team>> myTeams() async {
    final uid = _currentUserId();
    final ids = _store.members
        .where((m) => m['userId'] == uid && m['status'] == 1)
        .map((m) => m['teamId'])
        .toSet();
    return _store.teams
        .where((t) => ids.contains(t['id']))
        .map((t) => Team.fromJson(_teamJson(t)))
        .toList();
  }

  @override
  Future<List<Team>> joinedTeams() async {
    // 离线数据源语义与线上保持一致：返回全部在册社团（含 role=0）
    return myTeams();
  }

  @override
  Future<PageData<Team>> teamList(
      {int currentPage = 1, int? categoryId, String? keyword}) async {
    var list = _store.teams.map(_teamJson).toList();
    if (categoryId != null) {
      list = list.where((t) => t['categoryId'] == categoryId).toList();
    }
    if (keyword != null && keyword.isNotEmpty) {
      list = list.where((t) => (t['teamName'] ?? '').toString().contains(keyword)).toList();
    }
    final teams = list.map((e) => Team.fromJson(e)).toList();
    return PageData(
        records: teams, total: teams.length, size: teams.length, current: 1, pages: 1);
  }

  @override
  Future<Team> teamDetail(int id) async {
    final team = _store.teams.firstWhere((t) => t['id'] == id,
        orElse: () => _store.teams.isNotEmpty ? _store.teams.first : <String, dynamic>{'id': 0, 'teamName': ''});
    return Team.fromJson(_teamJson(team));
  }

  @override
  Future<List<Category>> categories() async =>
      _store.categories.map((e) => Category.fromJson(e)).toList();

  @override
  Future<void> join(int teamId) async {
    final uid = _currentUserId();
    if (uid == 0) throw ApiException(401, '请先登录');
    final exists = _store.members.any(
        (m) => m['teamId'] == teamId && m['userId'] == uid && m['status'] == 1);
    if (exists) return;
    _store.members.add({
      'id': _store.nextId('members'),
      'teamId': teamId,
      'userId': uid,
      'nickName': Session.nickname,
      'role': 0,
      'status': 1,
      'joinTime': _nowText(),
    });
    await _store.persist();
  }

  @override
  Future<void> quit(int teamId) async {
    final uid = _currentUserId();
    _store.members.removeWhere(
        (m) => m['teamId'] == teamId && m['userId'] == uid);
    await _store.persist();
  }

  @override
  Future<List<Member>> members(int teamId) async => _store.members
      .where((m) => m['teamId'] == teamId && m['status'] == 1)
      .map((e) => Member.fromJson(e))
      .toList();

  @override
  Future<PageData<Member>> memberPage(int teamId, {int currentPage = 1}) async {
    final list = await members(teamId);
    return PageData(
        records: list, total: list.length, size: list.length,
        current: currentPage, pages: 1);
  }

  @override
  Future<void> addMember(int teamId, int userId, {int role = 0}) async {
    if (userId <= 0) throw ApiException(400, '请输入有效用户 ID');
    final exists = _store.members.any(
        (m) => m['teamId'] == teamId && m['userId'] == userId && m['status'] == 1);
    if (exists) return;
    final stu = _store.roster.firstWhere((s) => s['userId'] == userId,
        orElse: () => <String, dynamic>{});
    _store.members.add({
      'id': _store.nextId('members'),
      'teamId': teamId,
      'userId': userId,
      'nickName': (stu['realName'] ?? '用户$userId').toString(),
      'role': role,
      'status': 1,
      'joinTime': _nowText(),
    });
    await _store.persist();
  }

  @override
  Future<void> removeMember(int teamId, int memberId) async {
    _store.members.removeWhere(
        (m) => m['teamId'] == teamId && m['id'] == memberId);
    await _store.persist();
  }

  @override
  Future<void> batchRemoveMembers(int teamId, List<int> memberIds) async {
    final ids = memberIds.toSet();
    _store.members.removeWhere((m) => m['teamId'] == teamId && ids.contains(m['id']));
    await _store.persist();
  }

  @override
  Future<void> setMemberRole(int teamId, int memberId, int role) async {
    final m = _store.members.firstWhere(
        (x) => x['teamId'] == teamId && x['id'] == memberId,
        orElse: () => <String, dynamic>{});
    if (m.isNotEmpty) {
      m['role'] = role;
      await _store.persist();
    }
  }

  @override
  Future<void> batchDeleteTeams(List<int> ids) async {
    final set = ids.toSet();
    _store.teams.removeWhere((t) => set.contains(t['id']));
    _store.members.removeWhere((m) => set.contains(m['teamId']));
    await _store.persist();
  }

  @override
  Future<void> batchCreateTeams(List<String> names) async {
    for (final raw in names) {
      final name = raw.trim();
      if (name.isEmpty) continue;
      if (_store.teams.any((t) => t['teamName'] == name)) continue;
      _store.teams.add({
        'id': _store.nextId('teams'),
        'teamName': name,
        'categoryName': '未分类',
        'memberCount': 0,
        'createTime': _nowText(),
        'hasTop': '0',
      });
    }
    await _store.persist();
  }

  @override
  Future<void> updateTeam(int id, String name) async {
    final t = _store.teams.firstWhere((x) => x['id'] == id,
        orElse: () => <String, dynamic>{});
    if (t.isNotEmpty) {
      t['teamName'] = name.trim();
      await _store.persist();
    }
  }

  @override
  Future<void> publishActivity(int teamId, String title, String content,
      String? location, String? startTime) async {
    final team = _store.teams.firstWhere((t) => t['id'] == teamId,
        orElse: () => <String, dynamic>{'teamName': ''});
    _store.news.add({
      'id': _store.nextId('news'),
      'teamId': teamId,
      'teamName': team['teamName'],
      'title': title,
      'newsType': 'activity',
      'location': location,
      'startTime': startTime,
      'content': content,
      'createTime': _nowText(),
    });
    await _store.persist();
  }

  @override
  Future<List<PresidentContact>> president(int teamId) async {
    final rows = _store.members
        .where((m) =>
            m['teamId'] == teamId && m['role'] == 2 && m['status'] == 1)
        .toList();
    return rows.map((m) {
      final uid = m['userId'] as int? ?? 0;
      final stu = _store.roster.cast<Map<String, dynamic>?>().firstWhere(
            (r) => r != null && r['userId'] == uid,
            orElse: () => null,
          );
      return PresidentContact(
        realName: (m['nickName'] ?? '').toString(),
        phone: stu?['phone']?.toString(),
      );
    }).toList();
  }

  @override
  Future<List<ManagedTeam>> myManaged() async {
    final uid = _currentUserId();
    final rows = _store.members
        .where((m) =>
            m['userId'] == uid &&
            m['status'] == 1 &&
            [2, 3].contains(m['role']))
        .toList();
    return rows.map((m) {
      final team = _store.teams.firstWhere((t) => t['id'] == m['teamId'],
          orElse: () => <String, dynamic>{'teamName': ''});
      return ManagedTeam(
        teamId: m['teamId'] as int? ?? 0,
        teamName: (team['teamName'] ?? '').toString(),
        role: m['role'] as int? ?? 0,
      );
    }).toList();
  }

  /// v1.8 离线批量加成员：rosterId 是花名册 ID，账号 ID 取花名册里的 userId 字段
  @override
  Future<int> batchAddMembers(int teamId, List<int> rosterIds, {int role = 0}) async {
    if (rosterIds.isEmpty) return 0;
    var added = 0;
    for (final rosterId in rosterIds) {
      final roster = _store.roster
          .where((r) => r['id'] == rosterId)
          .cast<Map<String, dynamic>?>()
          .firstWhere((r) => r != null, orElse: () => null);
      if (roster == null) continue;
      final userId = roster['userId'] as int? ?? 0;
      if (userId == 0) continue;
      final exists = _store.members.any((m) =>
          m['teamId'] == teamId && m['userId'] == userId && m['status'] == 1);
      if (exists) continue;
      _store.members.add({
        'id': _store.nextId('members'),
        'teamId': teamId,
        'userId': userId,
        'role': role,
        'status': 1,
        'joinTime': _nowText(),
      });
      added++;
    }
    if (added > 0) await _store.persist();
    return added;
  }

  /// v1.8 离线归档：删除的社团先挪到 archives 集合，可恢复
  @override
  Future<List<ArchivedTeam>> archivedTeams() async {
    return _store.archives
        .map((e) => ArchivedTeam.fromJson(e.cast<String, dynamic>()))
        .toList();
  }

  @override
  Future<void> restoreTeam(int archiveId) async {
    final idx = _store.archives.indexWhere((a) => a['id'] == archiveId);
    if (idx < 0) throw ApiException(404, '归档记录不存在');
    final archive = _store.archives.removeAt(idx);
    final teamId = _store.nextId('teams');
    _store.teams.add({
      'id': teamId,
      'teamName': archive['teamName'],
      'categoryId': archive['categoryId'],
      'hasTop': archive['hasTop'] ?? '0',
      'createTime': archive['createTime'] ?? _nowText(),
    });
    // 恢复被归档的成员关系
    final members = archive['members'];
    if (members is List) {
      for (final m in members) {
        final row = (m as Map).cast<String, dynamic>();
        _store.members.add({
          'id': _store.nextId('members'),
          'teamId': teamId,
          'userId': row['userId'],
          'role': row['role'] ?? 0,
          'status': row['status'] ?? 1,
          'joinTime': row['joinTime'] ?? _nowText(),
        });
      }
    }
    await _store.persist();
  }

  @override
  Future<void> purgeArchive(int archiveId) async {
    _store.archives.removeWhere((a) => a['id'] == archiveId);
    await _store.persist();
  }
}

/// 活动/公告浏览（§1.2 news）
abstract class NewsDataSource {
  Future<PageData<News>> list({String? newsType, int currentPage = 1});
  Future<News> detail(int id);
}

class NewsApiDataSource extends ApiDataSource implements NewsDataSource {
  NewsApiDataSource(super.api);

  @override
  Future<PageData<News>> list({String? newsType, int currentPage = 1}) async =>
      PageData.fromJson(
        (await api.get('/api/news/list', query: {
          'currentPage': currentPage,
          'pageSize': 10,
          if (newsType != null) 'newsType': newsType,
        }) as Map)
            .cast<String, dynamic>(),
        News.fromJson,
      );

  @override
  Future<News> detail(int id) async =>
      News.fromJson((await api.get('/api/news/detail/$id') as Map).cast<String, dynamic>());
}

class NewsMockDataSource implements NewsDataSource {
  final LocalStore _store = LocalStore.instance;

  @override
  Future<PageData<News>> list({String? newsType, int currentPage = 1}) async {
    var list = _store.news;
    if (newsType != null) {
      list = list.where((n) => n['newsType'] == newsType).toList();
    }
    final sorted = list.toList()
      ..sort((a, b) => (b['createTime'] ?? '').toString().compareTo((a['createTime'] ?? '').toString()));
    final records = sorted.map((e) => News.fromJson(e)).toList();
    return PageData(
        records: records, total: records.length, size: records.length,
        current: currentPage, pages: 1);
  }

  @override
  Future<News> detail(int id) async {
    final records = (await list()).records;
    return records.firstWhere((n) => n.id == id,
        orElse: () => records.isNotEmpty ? records.first : News(id: 0, title: ''));
  }
}

/// 活动报名（§1.2 signup）
abstract class SignupDataSource {
  Future<List<MySignup>> my();
  Future<void> signup(int newsId);
  Future<void> cancel(int newsId);
  Future<List<Member>> signupList(int newsId);
}

class SignupApiDataSource extends ApiDataSource implements SignupDataSource {
  SignupApiDataSource(super.api);

  @override
  Future<List<MySignup>> my() async => (await api.post('/api/signup/my') as List)
      .map((e) => MySignup.fromJson((e as Map).cast<String, dynamic>()))
      .toList();

  @override
  Future<void> signup(int newsId) => api.post('/api/signup/$newsId');

  @override
  Future<void> cancel(int newsId) => api.delete('/api/signup/$newsId');

  @override
  Future<List<Member>> signupList(int newsId) async =>
      (await api.get('/api/signup/list', query: {'newsId': newsId}) as List)
          .map((e) => Member.fromJson((e as Map).cast<String, dynamic>()))
          .toList();
}

class SignupMockDataSource implements SignupDataSource {
  final LocalStore _store = LocalStore.instance;

  String _nick(int uid) {
    final s = _store.roster.firstWhere((r) => r['userId'] == uid,
        orElse: () => <String, dynamic>{});
    return (s['realName'] ?? '用户$uid').toString();
  }

  @override
  Future<List<MySignup>> my() async {
    final uid = _currentUserId();
    return _store.signups
        .where((s) => s['userId'] == uid)
        .map((e) => MySignup.fromJson(e))
        .toList();
  }

  @override
  Future<void> signup(int newsId) async {
    final uid = _currentUserId();
    if (uid == 0) throw ApiException(401, '请先登录');
    if (_store.signups.any((s) => s['newsId'] == newsId && s['userId'] == uid)) return;
    final n = _store.news.firstWhere((x) => x['id'] == newsId,
        orElse: () => <String, dynamic>{'title': '活动 $newsId'});
    _store.signups.add({
      'id': _store.nextId('signups'),
      'newsId': newsId,
      'userId': uid,
      'nickName': Session.nickname,
      'title': n['title'],
      'status': '1',
      'createTime': _nowText(),
    });
    await _store.persist();
  }

  @override
  Future<void> cancel(int newsId) async {
    final uid = _currentUserId();
    _store.signups.removeWhere(
        (s) => s['newsId'] == newsId && s['userId'] == uid);
    await _store.persist();
  }

  @override
  Future<List<Member>> signupList(int newsId) async => _store.signups
      .where((s) => s['newsId'] == newsId)
      .map((s) => Member.fromJson({
            'userId': s['userId'],
            'nickName': s['nickName'] ?? _nick(s['userId'] as int? ?? 0),
            'role': 2,
            'joinTime': s['createTime'],
          }))
      .toList();
}

/// 站内通知（§1.2 notification）
abstract class NotificationDataSource {
  Future<List<AppNotification>> my();
  Future<int> unread();
  Future<void> read(int id);
  Future<void> readAll();
}

class NotificationApiDataSource extends ApiDataSource
    implements NotificationDataSource {
  NotificationApiDataSource(super.api);

  @override
  Future<List<AppNotification>> my() async =>
      (await api.get('/api/notification/my') as List)
          .map((e) => AppNotification.fromJson((e as Map).cast<String, dynamic>()))
          .toList();

  @override
  Future<int> unread() async => api.get('/api/notification/unread') as int;

  @override
  Future<void> read(int id) => api.put('/api/notification/$id/read');

  @override
  Future<void> readAll() => api.put('/api/notification/read-all');
}

class NotificationMockDataSource implements NotificationDataSource {
  final LocalStore _store = LocalStore.instance;

  @override
  Future<List<AppNotification>> my() async =>
      _store.notifications.map((e) => AppNotification.fromJson(e)).toList();

  @override
  Future<int> unread() async =>
      _store.notifications.where((n) => n['readFlag'] != 1 && n['read'] != true).length;

  @override
  Future<void> read(int id) async {
    final n = _store.notifications.firstWhere((x) => x['id'] == id,
        orElse: () => <String, dynamic>{});
    if (n.isNotEmpty) {
      n['readFlag'] = 1;
      await _store.persist();
    }
  }

  @override
  Future<void> readAll() async {
    for (final n in _store.notifications) {
      n['readFlag'] = 1;
    }
    await _store.persist();
  }
}

/// 工作台总览（§1.2）
abstract class StatsDataSource {
  Future<StatsOverview> overview();
}

class StatsApiDataSource extends ApiDataSource implements StatsDataSource {
  StatsApiDataSource(super.api);

  @override
  Future<StatsOverview> overview() async =>
      StatsOverview.fromJson((await api.get('/api/stats/overview') as Map)
          .cast<String, dynamic>());
}

class StatsMockDataSource implements StatsDataSource {
  final LocalStore _store = LocalStore.instance;

  @override
  Future<StatsOverview> overview() async => StatsOverview(
        teamCount: _store.teams.length,
        memberCount: _store.members.where((m) => m['status'] == 1).length,
        activityCount: _store.news.where((n) => n['newsType'] == 'activity').length,
        noticeCount: _store.news.where((n) => n['newsType'] == 'notice').length,
        pendingApplyCount: _store.teamApplies.where((a) => a['status'] == 0).length,
        teacherCount: _store.teachers.length,
        studentCount: _store.roster.where((s) => s['status'] == 1).length,
      );
}

/// 社团成立审批（§1.2 team-apply）
abstract class TeamApplyDataSource {
  Future<List<TeamApply>> list();
  Future<void> approve(int id);
  Future<void> reject(int id);
}

class TeamApplyApiDataSource extends ApiDataSource implements TeamApplyDataSource {
  TeamApplyApiDataSource(super.api);

  @override
  Future<List<TeamApply>> list() async {
    // 服务端 v2 起 /api/team-apply/list 返回分页对象 {records:[...]}；
    // 兼容旧版直接返回数组。此前硬转 List 抛 TypeError 逃逸 VM 的 ApiException
    // 捕获，导致 AdminHomeViewModel.load 卡在 loading=true。
    final data = await api.get('/api/team-apply/list');
    final list = data is Map ? (data['records'] as List? ?? []) : (data as List? ?? []);
    return list.map((e) => TeamApply.fromJson((e as Map).cast<String, dynamic>())).toList();
  }

  @override
  Future<void> approve(int id) => api.put('/api/team-apply/$id/approve');

  @override
  Future<void> reject(int id) => api.put('/api/team-apply/$id/reject');
}

class TeamApplyMockDataSource implements TeamApplyDataSource {
  final LocalStore _store = LocalStore.instance;

  @override
  Future<List<TeamApply>> list() async =>
      _store.teamApplies.map((e) => TeamApply.fromJson(e)).toList();

  Future<void> _setStatus(int id, int status) async {
    final a = _store.teamApplies.firstWhere((x) => x['id'] == id,
        orElse: () => <String, dynamic>{});
    if (a.isNotEmpty) {
      a['status'] = status;
      await _store.persist();
    }
  }

  @override
  Future<void> approve(int id) async {
    final a = _store.teamApplies.firstWhere((x) => x['id'] == id,
        orElse: () => <String, dynamic>{});
    if (a.isEmpty) return;
    a['status'] = 1;
    // v1.4 修复：通过时真正创建社团，并把申请人设为社长（否则"通过了但社团里没有"）
    final name = (a['teamName'] ?? a['name'] ?? '').toString().trim();
    if (name.isNotEmpty &&
        !_store.teams.any((t) => t['teamName'] == name)) {
      final teamId = _store.nextId('teams');
      _store.teams.add({
        'id': teamId,
        'teamName': name,
        'categoryId': a['categoryId'],
        'categoryName': a['categoryName'] ?? '未分类',
        'memberCount': 1,
        'createTime': _nowText(),
        'hasTop': '0',
      });
      final applicantId =
          a['applicantId'] ?? a['userId'] ?? a['applyUserId'];
      // 离线种子没有申请人 id 时，合成一个 userId，保证社团里能看到社长
      final presidentUserId =
          (applicantId is int && applicantId > 0) ? applicantId : (90000 + teamId);
      _store.members.add({
        'id': _store.nextId('members'),
        'teamId': teamId,
        'userId': presidentUserId,
        'nickName': (a['applyName'] ?? a['applicantName'] ?? '社长').toString(),
        'role': 2,
        'status': 1,
        'joinTime': _nowText(),
      });
    }
    await _store.persist();
  }

  @override
  Future<void> reject(int id) async => _setStatus(id, 2);
}
