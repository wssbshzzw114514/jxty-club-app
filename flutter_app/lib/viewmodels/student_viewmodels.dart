// 学生域视图模型：首页聚合 / 社团浏览 / 活动公告 / 报名 / 通知 / 我的
import 'package:flutter/foundation.dart' hide Category;

import '../core/api_client.dart';
import '../data/models/models.dart';
import '../data/repositories/repositories.dart';

/// 首页聚合（§2.7）
class HomeViewModel extends ChangeNotifier {
  HomeBootstrap? data;
  bool loading = false;
  String? error;

  Future<void> load() async {
    loading = true;
    error = null;
    notifyListeners();
    try {
      data = await Repos.home.bootstrap();
    } catch (e) {
      error = e.toString();
    }
    loading = false;
    notifyListeners();
  }
}

/// 社团浏览：分类筛选 + 列表 + 详情 + 加入/退出
class ClubBrowseViewModel extends ChangeNotifier {
  List<Category> categories = [];
  List<Team> teams = [];
  int? selectedCategoryId;
  String keyword = '';
  bool loading = false;
  String? error;

  Future<void> init() async {
    loading = true;
    notifyListeners();
    try {
      categories = await Repos.club.categories();
      await loadTeams();
    } catch (e) {
      error = e.toString();
    }
    loading = false;
    notifyListeners();
  }

  Future<void> loadTeams() async {
    try {
      final page = await Repos.club
          .teamList(categoryId: selectedCategoryId, keyword: keyword);
      teams = page.records;
      error = null;
    } catch (e) {
      error = e.toString();
    }
    notifyListeners();
  }

  void selectCategory(int? id) {
    selectedCategoryId = id;
    loadTeams();
  }

  void search(String kw) {
    keyword = kw;
    loadTeams();
  }

  Future<String?> join(int teamId) async {
    try {
      await Repos.club.join(teamId);
      await loadTeams();
      return null;
    } catch (e) {
      return e.toString();
    }
  }

  Future<String?> quit(int teamId) async {
    try {
      await Repos.club.quit(teamId);
      await loadTeams();
      return null;
    } catch (e) {
      return e.toString();
    }
  }
}

/// 活动/公告浏览与报名
class ActivityViewModel extends ChangeNotifier {
  List<News> activities = [];
  News? detail;
  bool loading = false;
  String? error;
  Set<int> mySignupIds = {};

  Future<void> loadActivities() async {
    loading = true;
    notifyListeners();
    try {
      final page = await Repos.news.list(newsType: 'activity');
      activities = page.records;
      error = null;
    } catch (e) {
      error = e.toString();
    }
    loading = false;
    notifyListeners();
  }

  Future<void> loadDetail(int id) async {
    loading = true;
    notifyListeners();
    try {
      detail = await Repos.news.detail(id);
      final my = await Repos.signup.my();
      mySignupIds = my.map((s) => s.newsId).toSet();
      error = null;
    } catch (e) {
      error = e.toString();
    }
    loading = false;
    notifyListeners();
  }

  bool get isSignedUp => detail != null && mySignupIds.contains(detail!.id);

  Future<String?> toggleSignup() async {
    if (detail == null) return '活动不存在';
    try {
      if (isSignedUp) {
        await Repos.signup.cancel(detail!.id);
        mySignupIds.remove(detail!.id);
      } else {
        await Repos.signup.signup(detail!.id);
        mySignupIds.add(detail!.id);
      }
      notifyListeners();
      return null;
    } catch (e) {
      return e.toString();
    }
  }
}

/// 我的报名列表
class MySignupViewModel extends ChangeNotifier {
  List<MySignup> items = [];
  bool loading = false;

  Future<void> load() async {
    loading = true;
    notifyListeners();
    try {
      items = await Repos.signup.my();
    } on ApiException {
      items = [];
    }
    loading = false;
    notifyListeners();
  }
}

/// 站内通知
class NotificationViewModel extends ChangeNotifier {
  List<AppNotification> items = [];
  int unreadCount = 0;
  bool loading = false;

  Future<void> load() async {
    loading = true;
    notifyListeners();
    try {
      items = await Repos.notification.my();
      unreadCount = items.where((n) => !n.read).length;
    } on ApiException {
      items = [];
    }
    loading = false;
    notifyListeners();
  }

  Future<void> read(int id) async {
    await Repos.notification.read(id);
    await load();
  }

  Future<void> readAll() async {
    await Repos.notification.readAll();
    await load();
  }
}

/// 我的（资料/我的社团/我的考勤/请假）
class ProfileViewModel extends ChangeNotifier {
  List<Team> myTeams = [];
  List<AttendanceRecord> myAttendance = [];
  List<LeaveRequest> myLeaves = [];
  bool loading = false;

  Future<void> load() async {
    loading = true;
    notifyListeners();
    try {
      // BUG-23：学生「我的社团」必须用「我加入的」接口，不能用管理语义的 myTeams
      myTeams = await Repos.club.joinedTeams();
    } on ApiException {
      myTeams = [];
    }
    try {
      final page = await Repos.attendance.myRecords();
      myAttendance = page.records;
    } on ApiException {
      myAttendance = [];
    }
    try {
      myLeaves = await Repos.leave.my();
    } on ApiException {
      myLeaves = [];
    }
    loading = false;
    notifyListeners();
  }
}
