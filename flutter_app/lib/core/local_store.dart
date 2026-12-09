// v1.1 离线数据仓库：单例 + SharedPreferences JSON 持久化 + 内置演示种子数据
// 契约 §1：所有 Mock 数据源读写这里的集合，写后调用 persist()。
import 'dart:convert';

import 'package:shared_preferences/shared_preferences.dart';

class LocalStore {
  LocalStore._();

  static final LocalStore instance = LocalStore._();

  static const _key = 'v1.1_offline_state';

  /// v1.10 新增集合（追平服务端 v1.9~v1.12.2）
  static const v110ListKeys = <String>[
    'gradeList', 'classList', 'graduateArchives', 'graduateBatches',
    'contacts', 'adminContacts', 'presidents', 'teacherTeams',
    'configSchema', 'sessionDetailRows', 'personProfiles', 'absenceWarnings',
  ];

  SharedPreferences? _sp;
  // 构造时即有种子数据：即使调用方尚未 init()，各数据源也不会读到空集合
  Map<String, dynamic> _state = _seed();

  /// 轮播占位：离线包不依赖网络图片。Image.network 加载 data URI 会走
  /// 页面已有的 errorBuilder，显示主题色渐变底 + 图片图标，不会出现网络空白。
  static const _carouselPlaceholder =
      'data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+ip1sAAAAASUVORK5CYII=';

  Future<void> init() async {
    _sp ??= await SharedPreferences.getInstance();
    final raw = _sp!.getString(_key);
    if (raw != null && raw.isNotEmpty) {
      try {
        final decoded = jsonDecode(raw);
        if (decoded is Map<String, dynamic>) {
          _state = decoded;
          _ensureShape();
          return;
        }
      } catch (_) {
        // 持久化数据损坏时回退到种子数据
      }
    }
    await reset();
  }

  Future<void> persist() async {
    _sp ??= await SharedPreferences.getInstance();
    await _sp!.setString(_key, jsonEncode(_state));
  }

  Future<void> reset() async {
    _state = _seed();
    await persist();
  }

  /// 集合内自增 ID（同时参考已有 id，避免恢复/升级后冲突）
  int nextId(String collection) {
    final ids = (_state['ids'] as Map?)?.cast<String, dynamic>() ?? <String, dynamic>{};
    var next = ids[collection] as int? ?? 0;
    final list = _state[collection];
    if (list is List) {
      for (final e in list) {
        if (e is Map && e['id'] is int && (e['id'] as int) >= next) {
          next = e['id'] as int;
        }
      }
    }
    next += 1;
    ids[collection] = next;
    _state['ids'] = ids;
    return next;
  }

  // ---- 契约 §1 集合 ----
  List<Map<String, dynamic>> get roster => _list('roster');
  List<Map<String, dynamic>> get teams => _list('teams');
  List<Map<String, dynamic>> get members => _list('members');
  List<Map<String, dynamic>> get news => _list('news');
  List<Map<String, dynamic>> get signups => _list('signups');
  List<Map<String, dynamic>> get notifications => _list('notifications');
  List<Map<String, dynamic>> get sessions => _list('sessions');
  List<Map<String, dynamic>> get records => _list('records');
  List<Map<String, dynamic>> get leaves => _list('leaves');
  List<Map<String, dynamic>> get reports => _list('reports');
  /// v1.3 加入/退出社团申请集合（离线审批持久化）
  List<Map<String, dynamic>> get joinApplies => _list('joinApplies');
  List<Map<String, dynamic>> get quitApplies => _list('quitApplies');
  /// v1.8 已删除社团归档集合（删除后可找回）
  List<Map<String, dynamic>> get archives => _list('archives');
  /// v1.10 年级 / 班级名单
  List<Map<String, dynamic>> get gradeList => _list('gradeList');
  List<Map<String, dynamic>> get classList => _list('classList');
  /// v1.10 毕业归档与批次
  List<Map<String, dynamic>> get graduateArchives => _list('graduateArchives');
  List<Map<String, dynamic>> get graduateBatches => _list('graduateBatches');
  /// v1.10 联系方式 / 社长 / 教师多社团
  List<Map<String, dynamic>> get contacts => _list('contacts');
  List<Map<String, dynamic>> get adminContacts => _list('adminContacts');
  List<Map<String, dynamic>> get presidents => _list('presidents');
  List<Map<String, dynamic>> get teacherTeams => _list('teacherTeams');
  /// v1.10 配置目录 / 报表明细
  List<Map<String, dynamic>> get configSchema => _list('configSchema');
  List<Map<String, dynamic>> get sessionDetailRows => _list('sessionDetailRows');
  List<Map<String, dynamic>> get personProfiles => _list('personProfiles');
  List<Map<String, dynamic>> get absences => _list('absenceWarnings');
  Map<String, dynamic> get configs =>
      (_state['configs'] as Map?)?.cast<String, dynamic>() ?? <String, dynamic>{};

  // ---- 辅助集合（各 Mock 数据源同样需要读写） ----
  List<Map<String, dynamic>> get categories => _list('categories');
  List<Map<String, dynamic>> get teachers => _list('teachers');
  List<Map<String, dynamic>> get teamApplies => _list('teamApplies');
  List<Map<String, dynamic>> get accounts => _list('accounts');
  /// v1.2 管理员账号集合（含超管 admin）
  List<Map<String, dynamic>> get admins => _list('admins');
  List<String> get classes =>
      ((_state['classes'] as List?) ?? <dynamic>[]).map((e) => e.toString()).toList();

  List<Map<String, dynamic>> _list(String key) =>
      ((_state[key] as List?) ?? <dynamic>[]).cast<Map<String, dynamic>>();

  /// 兼容旧版本持久化：补齐缺失集合，避免崩溃。
  void _ensureShape() {
    const listKeys = <String>[
      'roster', 'teams', 'members', 'news', 'signups', 'notifications',
      'sessions', 'records', 'leaves', 'reports', 'categories', 'teachers',
      'teamApplies', 'accounts', 'classes', 'admins',
      'joinApplies', 'quitApplies', 'archives',
      ...v110ListKeys,
    ];
    for (final k in listKeys) {
      _state.putIfAbsent(k, () => <dynamic>[]);
    }
    _state.putIfAbsent('configs', () => <String, dynamic>{});
    _state.putIfAbsent('ids', () => <String, dynamic>{});
    final seedConfigs = _seed()['configs'] as Map<String, dynamic>;
    final configs = this.configs;
    seedConfigs.forEach((k, v) => configs.putIfAbsent(k, () => v));
    // v1.1 升级到 v1.2：旧持久化没有管理员集合，补入内置超管与演示普通管理员
    final adminRows = admins;
    if (adminRows.isEmpty) {
      adminRows.addAll((_seed()['admins'] as List).cast<Map<String, dynamic>>());
    }
  }

  static Map<String, dynamic> _seed() {
    const t = '2026-09-01 08:00:00';
    return <String, dynamic>{
      'accounts': <Map<String, dynamic>>[
        {'id': 1, 'username': 'admin', 'password': '123456', 'userId': 9001,
         'nickname': '系统管理员', 'userKind': 2},
        {'id': 2, 'username': 'teacher', 'password': '123456', 'userId': 2001,
         'nickname': '李老师', 'userKind': 1, 'teamId': 1},
        {'id': 3, 'username': 'teacher_wang', 'password': '123456', 'userId': 2101,
         'nickname': '王老师', 'userKind': 1, 'teamId': 3},
        {'id': 4, 'username': 'teacher_zhao', 'password': '123456', 'userId': 2102,
         'nickname': '赵老师', 'userKind': 1, 'teamId': 5},
        {'id': 5, 'username': 'teacher_li', 'password': '123456', 'userId': 2103,
         'nickname': '李老师', 'userKind': 1, 'teamId': 2},
        {'id': 6, 'username': 'teacher_unbound', 'password': '123456', 'userId': 2104,
         'nickname': '未绑定教师', 'userKind': 1},
      ],
      // v1.2 管理员账号（登录优先查此集合，见 AuthMockDataSource.teacherLogin）
      'admins': <Map<String, dynamic>>[
        {'id': 9001, 'username': 'admin', 'password': '123456',
         'realName': '系统管理员', 'phone': '13800000000', 'isSuper': 1,
         'isAdmin': 1, 'userKind': 2, 'status': 1, 'permissions': '*',
         'createTime': '2025-09-01 08:00:00'},
        {'id': 9002, 'username': 'manager', 'password': '123456',
         'realName': '教务管理员', 'phone': '13800000002', 'isSuper': 0,
         'isAdmin': 1, 'userKind': 2, 'status': 1, 'permissions': 'roster,teacher',
         'createTime': '2025-09-01 08:00:00'},
        {'id': 9003, 'username': 'ops_all', 'password': '123456',
         'realName': '运营管理员', 'phone': '13800000003', 'isSuper': 0,
         'isAdmin': 1, 'userKind': 2, 'status': 1,
         'permissions': 'roster,roster.import,teacher,team,attendance,report,report.export,config,news',
         'createTime': '2025-09-01 08:00:00'},
        {'id': 9004, 'username': 'reader', 'password': '123456',
         'realName': '报表观察员', 'phone': '13800000004', 'isSuper': 0,
         'isAdmin': 1, 'userKind': 2, 'status': 1, 'permissions': 'report',
         'createTime': '2025-09-01 08:00:00'},
        {'id': 9005, 'username': 'club_ops', 'password': '123456',
         'realName': '社团管理员', 'phone': '13800000005', 'isSuper': 0,
         'isAdmin': 1, 'userKind': 2, 'status': 1,
         'permissions': 'team,news,attendance',
         'createTime': '2025-09-01 08:00:00'},
        {'id': 9006, 'username': 'disabled_admin', 'password': '123456',
         'realName': '停用管理员', 'phone': '13800000006', 'isSuper': 0,
         'isAdmin': 1, 'userKind': 2, 'status': 0, 'permissions': 'roster',
         'createTime': '2025-09-01 08:00:00'},
      ],
      'roster': <Map<String, dynamic>>[
        {'id': 1, 'className': '计算机2401', 'realName': '张明', 'studentNo': 'S0001',
         'idCard': '360101200901010011', 'phone': '13800000101', 'userId': 1001,
         'status': 1, 'createTime': t},
        {'id': 2, 'className': '计算机2401', 'realName': '李欣', 'studentNo': 'S0002',
         'idCard': '360101200901010012', 'phone': '13800000102', 'userId': 1002,
         'status': 1, 'createTime': t},
        {'id': 3, 'className': '数控2302', 'realName': '王浩', 'studentNo': 'S0003',
         'idCard': '360101200901010013', 'phone': '13800000103', 'userId': 1003,
         'status': 1, 'createTime': t},
        {'id': 1101, 'className': '数控2302', 'realName': '陈雨', 'studentNo': 'S0004',
         'idCard': '360101200901011015', 'phone': '13800001101', 'userId': 1101,
         'status': 1, 'createTime': t},
        {'id': 1102, 'className': '计算机2402', 'realName': '刘洋', 'studentNo': 'S0005',
         'idCard': '360101200802022026', 'phone': '13800001102', 'userId': 1102,
         'status': 1, 'createTime': t},
        {'id': 1103, 'className': '计算机2402', 'realName': '周敏', 'studentNo': 'S0006',
         'idCard': '360101200903033031', 'phone': '13800001103', 'userId': 1103,
         'status': 1, 'createTime': t},
        {'id': 1104, 'className': '会计2401', 'realName': '吴磊', 'studentNo': 'S0007',
         'idCard': '360101200704044045', 'phone': '13800001104', 'userId': 1104,
         'status': 1, 'createTime': t},
        {'id': 1105, 'className': '会计2401', 'realName': '郑爽', 'studentNo': 'S0008',
         'idCard': '360101200805055050', 'phone': '13800001105', 'userId': 1105,
         'status': 1, 'createTime': t},
        {'id': 1106, 'className': '计算机2401', 'realName': '孙浩', 'studentNo': 'S0009',
         'idCard': '360101200906066066', 'phone': '13800001106', 'userId': 1106,
         'status': 0, 'createTime': t},
        {'id': 1107, 'className': '数控2302', 'realName': '何静', 'studentNo': 'S0010',
         'idCard': '360101201007077073', 'phone': '13800001107', 'userId': 1107,
         'status': 1, 'createTime': t},
      ],
      'classes': <String>['计算机2401', '计算机2402', '数控2302', '会计2401'],
      'categories': <Map<String, dynamic>>[
        {'id': 1, 'categoryName': '学术科技'},
        {'id': 2, 'categoryName': '文化艺术'},
        {'id': 3, 'categoryName': '公益实践'},
        {'id': 4, 'categoryName': '体育竞技'},
      ],
      'teams': <Map<String, dynamic>>[
        {'id': 1, 'teamName': '程序设计社团', 'categoryId': 1, 'categoryName': '学术科技',
         'intro': '面向全校同学的程序设计兴趣社团，定期举办算法训练与项目实战。',
         'memberCount': 3, 'studentLeader': '张明', 'advisor': '李老师', 'createTime': '2025-09-10 10:00:00'},
        {'id': 2, 'teamName': '篮球协会', 'categoryId': 4, 'categoryName': '体育竞技',
         'intro': '校内篮球爱好者聚集地，每周三、五下午集训。',
         'memberCount': 1, 'studentLeader': '王浩', 'advisor': '李老师', 'createTime': '2025-09-12 15:00:00'},
        {'id': 3, 'teamName': '吉他社', 'categoryId': 2, 'categoryName': '文化艺术',
         'intro': '弹唱与交流，零基础也能加入。',
         'memberCount': 1, 'studentLeader': '', 'advisor': '王老师', 'createTime': '2025-09-15 09:30:00'},
        {'id': 11, 'teamName': '摄影社', 'categoryId': 1, 'categoryName': '学术科技',
         'intro': '光影记录校园生活，定期组织外拍与作品交流会。',
         'memberCount': 1, 'studentLeader': '周敏', 'advisor': '', 'createTime': '2025-09-18 10:00:00'},
        {'id': 12, 'teamName': '青年志愿者协会', 'categoryId': 3, 'categoryName': '公益实践',
         'intro': '参与校园与社区志愿服务，传递青春正能量。',
         'memberCount': 1, 'studentLeader': '郑爽', 'advisor': '', 'createTime': '2025-09-19 10:00:00'},
        {'id': 13, 'teamName': '辩论社', 'categoryId': 2, 'categoryName': '文化艺术',
         'intro': '以辩会友，锻炼逻辑表达与临场思辨能力。',
         'memberCount': 0, 'createTime': '2025-09-20 10:00:00'},
        {'id': 14, 'teamName': '街舞社', 'categoryId': 4, 'categoryName': '体育竞技',
         'intro': '街舞爱好者聚集地，每周安排基础与进阶训练。',
         'memberCount': 0, 'createTime': '2025-09-21 10:00:00'},
        {'id': 15, 'teamName': '航模创新社', 'categoryId': 1, 'categoryName': '学术科技',
         'intro': '无人机与航模设计、装配与飞行实践。',
         'memberCount': 0, 'createTime': '2025-09-22 10:00:00'},
      ],
      'members': <Map<String, dynamic>>[
        {'id': 1, 'teamId': 1, 'userId': 2001, 'nickName': '李老师', 'role': 3,
         'status': 1, 'joinTime': '2025-09-10 10:00:00'},
        {'id': 2, 'teamId': 1, 'userId': 1001, 'nickName': '张明', 'role': 2,
         'status': 1, 'joinTime': '2025-09-11 12:00:00'},
        {'id': 3, 'teamId': 1, 'userId': 1002, 'nickName': '李欣', 'role': 0,
         'status': 1, 'joinTime': '2025-09-15 16:00:00'},
        {'id': 4, 'teamId': 2, 'userId': 1003, 'nickName': '王浩', 'role': 2,
         'status': 1, 'joinTime': '2025-09-20 09:00:00'},
        {'id': 5, 'teamId': 3, 'userId': 1001, 'nickName': '张明', 'role': 0,
         'status': 1, 'joinTime': '2025-10-08 14:00:00'},
        // 以下新增成员 role 仅用 0/2/3（role=1 已彻底删除）
        {'id': 6, 'teamId': 3, 'userId': 2101, 'nickName': '王老师', 'role': 3,
         'status': 1, 'joinTime': t},
        {'id': 7, 'teamId': 4, 'userId': 2101, 'nickName': '王老师', 'role': 3,
         'status': 1, 'joinTime': t},
        {'id': 8, 'teamId': 5, 'userId': 2102, 'nickName': '赵老师', 'role': 3,
         'status': 1, 'joinTime': t},
        {'id': 9, 'teamId': 2, 'userId': 2103, 'nickName': '李老师', 'role': 3,
         'status': 1, 'joinTime': t},
        {'id': 10, 'teamId': 5, 'userId': 1102, 'nickName': '刘洋', 'role': 2,
         'status': 1, 'joinTime': t},
        {'id': 11, 'teamId': 11, 'userId': 1103, 'nickName': '周敏', 'role': 2,
         'status': 1, 'joinTime': t},
        {'id': 12, 'teamId': 12, 'userId': 1105, 'nickName': '郑爽', 'role': 2,
         'status': 1, 'joinTime': t},
        {'id': 13, 'teamId': 2, 'userId': 1101, 'nickName': '陈雨', 'role': 0,
         'status': 1, 'joinTime': t},
        {'id': 14, 'teamId': 2, 'userId': 1104, 'nickName': '吴磊', 'role': 0,
         'status': 1, 'joinTime': t},
        {'id': 15, 'teamId': 3, 'userId': 1105, 'nickName': '郑爽', 'role': 0,
         'status': 1, 'joinTime': t},
        {'id': 16, 'teamId': 4, 'userId': 1105, 'nickName': '郑爽', 'role': 0,
         'status': 1, 'joinTime': t},
        {'id': 17, 'teamId': 2, 'userId': 1107, 'nickName': '何静', 'role': 0,
         'status': 1, 'joinTime': t},
        {'id': 18, 'teamId': 1, 'userId': 1106, 'nickName': '孙浩', 'role': 0,
         'status': 0, 'joinTime': t},
      ],
      'news': <Map<String, dynamic>>[
        {'id': 11, 'teamId': 1, 'teamName': '程序设计社团', 'title': '2026 秋季算法训练营',
         'newsType': 'activity', 'location': '实训楼 302',
         'startTime': '2026-12-05 19:00:00', 'endTime': '2026-12-05 21:00:00',
         'content': '面向全校的算法入门训练营，请携带笔记本电脑。',
         'createTime': '2026-11-20 10:00:00'},
        {'id': 12, 'teamId': 2, 'teamName': '篮球协会', 'title': '校际篮球友谊赛',
         'newsType': 'activity', 'location': '体育馆',
         'startTime': '2026-12-10 15:00:00', 'endTime': '2026-12-10 17:00:00',
         'content': '与市技师学院篮球队友谊赛，欢迎观战。',
         'createTime': '2026-11-25 09:00:00'},
        {'id': 21, 'teamId': 1, 'teamName': '程序设计社团', 'title': '关于 12 月考勤安排的通知',
         'newsType': 'notice', 'content': '本月考勤改为每周二晚 7 点，请相互转告。',
         'createTime': '2026-11-30 09:00:00'},
      ],
      'signups': <Map<String, dynamic>>[
        {'id': 1, 'newsId': 11, 'userId': 1002, 'title': '2026 秋季算法训练营',
         'status': '1', 'createTime': '2026-11-21 10:00:00'},
      ],
      'notifications': <Map<String, dynamic>>[
        {'id': 501, 'title': '你报名的「2026 秋季算法训练营」即将开始',
         'content': '活动将于 12 月 5 日 19:00 在实训楼 302 开始，请准时参加。',
         'readFlag': 0, 'createTime': '2026-12-01 08:00:00'},
        {'id': 502, 'title': '程序设计社团本周考勤提醒',
         'content': '本周二 19:00 例行考勤，请提前到场扫码签到。',
         'readFlag': 1, 'createTime': '2026-11-24 09:00:00'},
      ],
      'teamApplies': <Map<String, dynamic>>[
        {'id': 71, 'teamName': '无人机航模社', 'applyName': '陈晨',
         'reason': '已有 15 名爱好者，申请正式成立社团并配备指导教师。',
         'status': 0, 'createTime': '2026-11-28 10:00:00'},
      ],
      'teachers': <Map<String, dynamic>>[
        {'id': 301, 'username': 'teacher', 'realName': '李老师', 'phone': '13800000001',
         'password': '123456', 'teamId': 1, 'createTime': '2026-08-20 09:00:00'},
        {'id': 2101, 'username': 'teacher_wang', 'realName': '王老师', 'phone': '13800002101',
         'password': '123456', 'teamId': 3, 'createTime': '2026-08-21 09:00:00'},
        {'id': 2102, 'username': 'teacher_zhao', 'realName': '赵老师', 'phone': '13800002102',
         'password': '123456', 'teamId': 5, 'createTime': '2026-08-22 09:00:00'},
        {'id': 2103, 'username': 'teacher_li', 'realName': '李老师', 'phone': '13800002103',
         'password': '123456', 'teamId': 2, 'createTime': '2026-08-23 09:00:00'},
        {'id': 2104, 'username': 'teacher_unbound', 'realName': '未绑定教师', 'phone': '13800002104',
         'password': '123456', 'createTime': '2026-08-24 09:00:00'},
      ],
      'sessions': <Map<String, dynamic>>[
        {'id': 101, 'teamId': 1, 'teamName': '程序设计社团', 'title': '第 7 周例行考勤',
         'code': '483920', 'qrToken': 'offline-101-2026-11-25T19:15:00',
         'serverTime': '2026-11-25 19:00:00', 'startTime': '2026-11-25 19:00:00',
         'expireTime': '2026-11-25 19:15:00', 'lateMinutes': 5, 'status': 1},
        {'id': 102, 'teamId': 1, 'teamName': '程序设计社团', 'title': '第 8 周例行考勤',
         'code': '112233', 'qrToken': 'offline-102-2026-11-27T19:30:00',
         'serverTime': '2026-11-27 19:00:00', 'startTime': '2026-11-27 19:00:00',
         'expireTime': '2026-11-27 19:30:00', 'lateMinutes': 5, 'status': 0},
      ],
      'records': <Map<String, dynamic>>[
        {'id': 901, 'sessionId': 101, 'userId': 1001, 'teamName': '程序设计社团',
         'title': '第 7 周例行考勤', 'status': 1, 'method': 'qr',
         'checkinTime': '2026-11-25 19:02:11'},
        {'id': 902, 'sessionId': 101, 'userId': 1002, 'teamName': '程序设计社团',
         'title': '第 7 周例行考勤', 'status': 2, 'method': 'code',
         'checkinTime': '2026-11-25 19:08:40'},
        {'id': 903, 'sessionId': 101, 'userId': 1003, 'teamName': '程序设计社团',
         'title': '第 7 周例行考勤', 'status': 0, 'method': null, 'checkinTime': null},
        {'id': 904, 'sessionId': 102, 'userId': 1001, 'teamName': '程序设计社团',
         'title': '第 8 周例行考勤', 'status': 1, 'method': 'qr',
         'checkinTime': '2026-11-27 19:01:30'},
        {'id': 905, 'sessionId': 102, 'userId': 1002, 'teamName': '程序设计社团',
         'title': '第 8 周例行考勤', 'status': 0, 'method': null, 'checkinTime': null},
        {'id': 906, 'sessionId': 102, 'userId': 1003, 'teamName': '程序设计社团',
         'title': '第 8 周例行考勤', 'status': 1, 'method': 'code',
         'checkinTime': '2026-11-27 19:04:05'},
      ],
      'leaves': <Map<String, dynamic>>[
        {'id': 81, 'teamId': 1, 'teamName': '程序设计社团', 'userId': 1003,
         'nickName': '王浩', 'startTime': '2026-11-25 18:00:00',
         'endTime': '2026-11-25 20:00:00', 'reason': '参加技能竞赛集训。',
         'status': 1, 'comment': '同意。', 'createTime': '2026-11-24 09:30:00'},
        {'id': 82, 'teamId': 1, 'teamName': '程序设计社团', 'userId': 1002,
         'nickName': '李欣', 'startTime': '2026-12-02 19:00:00',
         'endTime': '2026-12-02 20:00:00', 'reason': '家中有事。',
         'status': 0, 'comment': null, 'createTime': '2026-12-01 20:10:00'},
      ],
      // v1.3 加入/退出申请演示种子（待审数据，供社长端审批演示）
      'archives': <Map<String, dynamic>>[],
      'joinApplies': <Map<String, dynamic>>[
        {'id': 91, 'teamId': 1, 'teamName': '程序设计社团', 'userId': 1003,
         'className': '数控2302', 'realName': '王浩', 'phone': '13800000103',
         'idCardHash': 'sha256-demo-1', 'idCardMask': '360***********0013',
         'status': 0, 'applyTime': '2026-12-01 10:00:00',
         'reviewComment': null},
        {'id': 92, 'teamId': 2, 'teamName': '篮球协会', 'userId': 1002,
         'className': '计算机2401', 'realName': '李欣', 'phone': '13800000102',
         'idCardHash': 'sha256-demo-2', 'idCardMask': '360***********0012',
         'status': 0, 'applyTime': '2026-12-01 11:00:00',
         'reviewComment': null},
      ],
      'quitApplies': <Map<String, dynamic>>[
        {'id': 95, 'teamId': 1, 'teamName': '程序设计社团', 'userId': 1002,
         'realName': '李欣', 'reason': '课程冲突，时间排不开。', 'status': 0,
         'applyTime': '2026-12-01 09:30:00'},
      ],
      'reports': <Map<String, dynamic>>[
        {'id': 501, 'teamId': 1, 'teamName': '程序设计社团',
         'periodStart': '2026-11-01', 'periodEnd': '2026-11-30', 'periodType': 'monthly',
         'createTime': '2026-12-01 02:00:00',
         'items': <Map<String, dynamic>>[
           {'userId': 1001, 'nickName': '张明', 'shouldAttend': 2, 'attended': 2,
            'absent': 0, 'late': 0, 'leave': 0, 'rate': 100.0},
           {'userId': 1002, 'nickName': '李欣', 'shouldAttend': 2, 'attended': 0,
            'absent': 1, 'late': 1, 'leave': 0, 'rate': 50.0},
           {'userId': 1003, 'nickName': '王浩', 'shouldAttend': 2, 'attended': 1,
            'absent': 1, 'late': 0, 'leave': 1, 'rate': 50.0},
         ]},
      ],
      // ---- v1.10 种子：追平服务端 v1.9~v1.12.2 ----
      'gradeList': <Map<String, dynamic>>[
        {'grade': '25级', 'classCount': 2, 'studentCount': 4, 'source': 'roster'},
        {'grade': '24级', 'classCount': 2, 'studentCount': 4, 'source': 'roster'},
        {'grade': '23级', 'classCount': 1, 'studentCount': 3, 'source': 'roster'},
      ],
      'classList': <Map<String, dynamic>>[
        {'id': 1, 'grade': '24级', 'name': '计算机2401', 'studentCount': 3},
        {'id': 2, 'grade': '24级', 'name': '计算机2402', 'studentCount': 2},
        {'id': 3, 'grade': '23级', 'name': '数控2302', 'studentCount': 3},
        {'id': 4, 'grade': '24级', 'name': '会计2401', 'studentCount': 2},
      ],
      'graduateArchives': <Map<String, dynamic>>[],
      'graduateBatches': <Map<String, dynamic>>[],
      'contacts': <Map<String, dynamic>>[
        {'teamId': 1, 'realName': '李老师', 'phone': '13800000001',
         'role': '指导教师', 'teamName': '程序设计社团',
         'tip': '如有考勤或社团问题，请联系指导教师。'},
      ],
      'adminContacts': <Map<String, dynamic>>[
        {'realName': '系统管理员', 'phone': '13800000000', 'role': '管理员'},
      ],
      'presidents': <Map<String, dynamic>>[
        {'memberId': 2, 'userId': 1001, 'realName': '张明', 'username': 'stu_1',
         'phone': '13800000101', 'className': '计算机2401',
         'teamNames': '程序设计社团、吉他社', 'createTime': t},
        {'memberId': 4, 'userId': 1003, 'realName': '王浩', 'username': 'stu_3',
         'phone': '13800000103', 'className': '数控2302',
         'teamNames': '篮球协会', 'createTime': t},
      ],
      'teacherTeams': <Map<String, dynamic>>[
        {'memberId': 1, 'teacherId': 301, 'username': 'teacher', 'teamId': 1, 'teamName': '程序设计社团'},
        {'memberId': 6, 'teacherId': 2101, 'username': 'teacher_wang', 'teamId': 3, 'teamName': '吉他社'},
        {'memberId': 7, 'teacherId': 2101, 'username': 'teacher_wang', 'teamId': 4, 'teamName': '摄影社'},
        {'memberId': 8, 'teacherId': 2102, 'username': 'teacher_zhao', 'teamId': 5, 'teamName': '青年志愿者协会'},
        {'memberId': 9, 'teacherId': 2103, 'username': 'teacher_li', 'teamId': 2, 'teamName': '篮球协会'},
      ],
      'configSchema': <Map<String, dynamic>>[
        {'key': 'home.welcome', 'name': '首页欢迎语', 'group': '首页与公告',
         'type': 'textarea', 'value': '欢迎回来，愿社团生活丰富多彩！'},
        {'key': 'notice.marquee', 'name': '公告跑马灯', 'group': '首页与公告',
         'type': 'text', 'value': '12 月社团文化节即将开幕，欢迎踊跃报名。'},
        {'key': 'report.enabled', 'name': '启用自动报表', 'group': '业务开关',
         'type': 'switch', 'value': true},
        {'key': 'report.periodType', 'name': '生成周期', 'group': '业务开关',
         'type': 'select', 'value': 'daily',
         'options': [
           {'value': 'daily', 'label': '每天'},
           {'value': 'weekly', 'label': '每周'},
           {'value': 'monthly', 'label': '每月'},
         ]},
      ],
      'sessionDetailRows': <Map<String, dynamic>>[
        {'sessionId': 101, 'sessionNo': 'S101', 'teamName': '程序设计社团',
         'sessionName': '第 7 周例行考勤', 'startTime': '2026-11-25 19:00:00',
         'className': '计算机2401', 'realName': '张明', 'phone': '13800000101',
         'role': '社长', 'status': 1, 'checkinTime': '2026-11-25 19:02:11', 'method': 'qr'},
        {'sessionId': 101, 'sessionNo': 'S101', 'teamName': '程序设计社团',
         'sessionName': '第 7 周例行考勤', 'startTime': '2026-11-25 19:00:00',
         'className': '计算机2401', 'realName': '李欣', 'phone': '13800000102',
         'role': '成员', 'status': 2, 'checkinTime': '2026-11-25 19:08:40', 'method': 'code'},
        {'sessionId': 101, 'sessionNo': 'S101', 'teamName': '程序设计社团',
         'sessionName': '第 7 周例行考勤', 'startTime': '2026-11-25 19:00:00',
         'className': '数控2302', 'realName': '王浩', 'phone': '13800000103',
         'role': '成员', 'status': 4},
      ],
      'personProfiles': <Map<String, dynamic>>[],
      'absenceWarnings': <Map<String, dynamic>>[
        {'realName': '王浩', 'className': '数控2302', 'phone': '13800000103',
         'role': '成员', 'streak': 3, 'lastAttend': '2026-11-18 19:01:00',
         'totalSessions': 4},
      ],
      'configs': <String, dynamic>{
        'carousel.0': _carouselPlaceholder,
        'carousel.1': _carouselPlaceholder,
        'carousel.2': _carouselPlaceholder,
        'notice.marquee': '12 月社团文化节即将开幕，欢迎踊跃报名；冬季训练时间调整请注意查看社团公告。',
        'home.welcome': '欢迎回来，愿社团生活丰富多彩！',
        'report.cron': '0 0 2 * * *',
        'report.periodType': 'daily',
        'report.enabled': true,
        'cron': '0 0 2 * * *',
        'periodType': 'daily',
        'enabled': true,
      },
      'ids': <String, dynamic>{
        'accounts': 2104, 'roster': 1107, 'teams': 15, 'members': 18, 'news': 21,
        'signups': 1, 'notifications': 502, 'teamApplies': 71, 'teachers': 2104,
        'sessions': 102, 'records': 906, 'leaves': 82, 'reports': 501,
        'admins': 9006, 'joinApplies': 92, 'quitApplies': 95,
      },
    };
  }
}
