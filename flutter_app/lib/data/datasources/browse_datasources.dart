// 浏览类数据源：登录 / 首页 / 社团 / 活动公告 / 报名 / 通知 / 总览 / 成立审批
import '../../core/api_client.dart';
import '../models/models.dart';
import 'base.dart';

/// 登录与身份（§1.1、§2.1）
abstract class AuthDataSource {
  Future<AuthProviders> providers();
  Future<LoginResult> studentLogin(String className, String realName, String idCard);
  Future<LoginResult> teacherLogin(String username, String password);
}

class AuthApiDataSource extends ApiDataSource implements AuthDataSource {
  AuthApiDataSource(super.api);

  @override
  Future<AuthProviders> providers() async =>
      AuthProviders.fromJson(await api.get('/api/auth/providers'));

  @override
  Future<LoginResult> studentLogin(
          String className, String realName, String idCard) async =>
      LoginResult.fromJson(await api.post('/api/auth/student-login', data: {
        'className': className,
        'realName': realName,
        'idCard': idCard,
      }));

  @override
  Future<LoginResult> teacherLogin(String username, String password) async =>
      LoginResult.fromJson(await api.post('/api/user/login', data: {
        'username': username,
        'password': password,
      }));
}

class AuthMockDataSource implements AuthDataSource {
  @override
  Future<AuthProviders> providers() async =>
      AuthProviders.fromJson(await MockLoader.loadMap('auth_providers.json'));

  @override
  Future<LoginResult> studentLogin(
      String className, String realName, String idCard) async {
    // mock 环境仅校验非空，模拟契约失败提示
    if (className.isEmpty || realName.isEmpty || idCard.length < 6) {
      throw ApiException(400, '信息不匹配，请联系管理员核对花名册');
    }
    return LoginResult.fromJson(
        await MockLoader.loadMap('auth_student_login.json'));
  }

  @override
  Future<LoginResult> teacherLogin(String username, String password) async {
    if (password.isEmpty) throw ApiException(400, '请输入密码');
    if (username == 'admin') {
      return LoginResult.fromJson(await MockLoader.loadMap('auth_admin_login.json'));
    }
    return LoginResult.fromJson(await MockLoader.loadMap('auth_teacher_login.json'));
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
  @override
  Future<HomeBootstrap> bootstrap() async =>
      HomeBootstrap.fromJson(await MockLoader.loadMap('home_bootstrap.json'));
}

/// 社团浏览与我的社团（§1.2）
abstract class ClubDataSource {
  Future<List<Team>> myTeams();
  Future<PageData<Team>> teamList({int currentPage = 1, int? categoryId, String? keyword});
  Future<Team> teamDetail(int id);
  Future<List<Category>> categories();
  Future<void> join(int teamId);
  Future<void> quit(int teamId);
  Future<List<Member>> members(int teamId);
  Future<void> addMember(int teamId, int userId, {int role = 2});
  Future<void> removeMember(int teamId, int userId);
  Future<PageData<Member>> memberPage(int teamId, {int currentPage = 1});
  Future<void> publishActivity(
      int teamId, String title, String content, String? location, String? startTime);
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
  Future<PageData<Team>> teamList(
          {int currentPage = 1, int? categoryId, String? keyword}) async =>
      PageData.fromJson(
        (await api.get('/api/team/list', query: {
          'currentPage': currentPage,
          'pageSize': 10,
          if (categoryId != null) 'categoryId': categoryId,
          if (keyword != null && keyword.isNotEmpty) 'teamName': keyword,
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
  Future<void> removeMember(int teamId, int userId) =>
      api.delete('/api/club/$teamId/members/$userId');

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
}

class ClubMockDataSource implements ClubDataSource {
  @override
  Future<List<Team>> myTeams() async => (await MockLoader.loadList('club_my.json'))
      .map((e) => Team.fromJson((e as Map).cast<String, dynamic>()))
      .toList();

  @override
  Future<PageData<Team>> teamList(
      {int currentPage = 1, int? categoryId, String? keyword}) async {
    var list = (await MockLoader.loadList('team_list.json'))
        .map((e) => Team.fromJson((e as Map).cast<String, dynamic>()))
        .toList();
    if (categoryId != null) {
      list = list.where((t) => t.categoryId == categoryId).toList();
    }
    if (keyword != null && keyword.isNotEmpty) {
      list = list.where((t) => t.teamName.contains(keyword)).toList();
    }
    return PageData(
        records: list, total: list.length, size: list.length, current: 1, pages: 1);
  }

  @override
  Future<Team> teamDetail(int id) async {
    final list = (await teamList()).records;
    return list.firstWhere((t) => t.id == id, orElse: () => list.first);
  }

  @override
  Future<List<Category>> categories() async =>
      (await MockLoader.loadList('category_list.json'))
          .map((e) => Category.fromJson((e as Map).cast<String, dynamic>()))
          .toList();

  @override
  Future<void> join(int teamId) async {}

  @override
  Future<void> quit(int teamId) async {}

  @override
  Future<List<Member>> members(int teamId) async =>
      (await MockLoader.loadList('club_members.json'))
          .map((e) => Member.fromJson((e as Map).cast<String, dynamic>()))
          .toList();

  @override
  Future<PageData<Member>> memberPage(int teamId, {int currentPage = 1}) async {
    final list = await members(teamId);
    return PageData(
        records: list, total: list.length, size: list.length, current: 1, pages: 1);
  }

  @override
  Future<void> addMember(int teamId, int userId, {int role = 2}) async {}

  @override
  Future<void> removeMember(int teamId, int userId) async {}

  @override
  Future<void> publishActivity(int teamId, String title, String content,
      String? location, String? startTime) async {}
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
  @override
  Future<PageData<News>> list({String? newsType, int currentPage = 1}) async {
    var list = (await MockLoader.loadList('news_list.json'))
        .map((e) => News.fromJson((e as Map).cast<String, dynamic>()))
        .toList();
    if (newsType != null) {
      list = list.where((n) => n.newsType == newsType).toList();
    }
    return PageData(
        records: list, total: list.length, size: list.length, current: 1, pages: 1);
  }

  @override
  Future<News> detail(int id) async {
    final records = (await list()).records;
    return records.firstWhere((n) => n.id == id, orElse: () => records.first);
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
  final _my = <MySignup>[];

  @override
  Future<List<MySignup>> my() async => List.of(_my);

  @override
  Future<void> signup(int newsId) async {
    if (!_my.any((s) => s.newsId == newsId)) {
      _my.add(MySignup(
          id: DateTime.now().millisecondsSinceEpoch,
          newsId: newsId,
          title: '活动 $newsId'));
    }
  }

  @override
  Future<void> cancel(int newsId) async => _my.removeWhere((s) => s.newsId == newsId);

  @override
  Future<List<Member>> signupList(int newsId) async =>
      (await MockLoader.loadList('signup_list.json'))
          .map((e) => Member.fromJson((e as Map).cast<String, dynamic>()))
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
  final List<AppNotification> _list = [];

  @override
  Future<List<AppNotification>> my() async {
    if (_list.isEmpty) {
      _list.addAll((await MockLoader.loadList('notification_my.json'))
          .map((e) => AppNotification.fromJson((e as Map).cast<String, dynamic>())));
    }
    return List.of(_list);
  }

  @override
  Future<int> unread() async => (await my()).where((n) => !n.read).length;

  @override
  Future<void> read(int id) async {
    final i = _list.indexWhere((n) => n.id == id);
    if (i >= 0) _list[i] = AppNotification(id: id, title: _list[i].title, read: true);
  }

  @override
  Future<void> readAll() async {
    for (var i = 0; i < _list.length; i++) {
      _list[i] = AppNotification(id: _list[i].id, title: _list[i].title, read: true);
    }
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
  @override
  Future<StatsOverview> overview() async =>
      StatsOverview.fromJson(await MockLoader.loadMap('stats_overview.json'));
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
  Future<List<TeamApply>> list() async => (await api.get('/api/team-apply/list') as List)
      .map((e) => TeamApply.fromJson((e as Map).cast<String, dynamic>()))
      .toList();

  @override
  Future<void> approve(int id) => api.put('/api/team-apply/$id/approve');

  @override
  Future<void> reject(int id) => api.put('/api/team-apply/$id/reject');
}

class TeamApplyMockDataSource implements TeamApplyDataSource {
  final Map<int, int> _statusOverride = {};

  @override
  Future<List<TeamApply>> list() async =>
      (await MockLoader.loadList('team_apply_list.json'))
          .map((e) => TeamApply.fromJson((e as Map).cast<String, dynamic>()))
          .map((a) => _statusOverride.containsKey(a.id)
              ? TeamApply(
                  id: a.id,
                  teamName: a.teamName,
                  applyName: a.applyName,
                  reason: a.reason,
                  status: _statusOverride[a.id]!,
                  createTime: a.createTime)
              : a)
          .toList();

  @override
  Future<void> approve(int id) async => _statusOverride[id] = 1;

  @override
  Future<void> reject(int id) async => _statusOverride[id] = 2;
}
