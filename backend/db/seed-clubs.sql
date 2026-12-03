-- 社团档案种子数据（江西铜产业高级技工学校）
-- ---------------------------------------------------------------------------
-- 幂等：按社团名称判重，可反复执行；分类沿用 schema.sql 的初始 5 个分类
--   1 体育竞技 / 2 文艺爱好 / 3 学术科技 / 4 公益实践 / 5 语言文化
-- 置顶（has_top='1'）的社团会出现在门户首页「推荐社团」。
-- ---------------------------------------------------------------------------

INSERT INTO `team` (`name`, `category_id`, `has_top`, `location`, `details`, `create_time`)
SELECT '吉他社', 2, '1', '综合楼 302',
       '吉他弹唱、乐队排练与校园演出，零基础可入，社团提供练习琴。', '2025-09-10 09:00:00'
WHERE NOT EXISTS (SELECT 1 FROM `team` WHERE `name` = '吉他社');

INSERT INTO `team` (`name`, `category_id`, `has_top`, `location`, `details`, `create_time`)
SELECT '羽毛球社', 1, '1', '体育馆 2 号馆',
       '每周三次集中训练，组织校内联赛与校际友谊赛。', '2025-09-10 09:05:00'
WHERE NOT EXISTS (SELECT 1 FROM `team` WHERE `name` = '羽毛球社');

INSERT INTO `team` (`name`, `category_id`, `has_top`, `location`, `details`, `create_time`)
SELECT '摄影社', 2, '0', '实训楼 201',
       '校园活动跟拍、短视频创作与后期剪辑，配备相机与灯光设备。', '2025-09-10 09:10:00'
WHERE NOT EXISTS (SELECT 1 FROM `team` WHERE `name` = '摄影社');

INSERT INTO `team` (`name`, `category_id`, `has_top`, `location`, `details`, `create_time`)
SELECT '青年志愿者协会', 4, '0', '团委办公室',
       '社区服务、敬老助残、文明城市创建等志愿活动，累计志愿服务时长可认定。', '2025-09-10 09:15:00'
WHERE NOT EXISTS (SELECT 1 FROM `team` WHERE `name` = '青年志愿者协会');

INSERT INTO `team` (`name`, `category_id`, `has_top`, `location`, `details`, `create_time`)
SELECT '辩论社', 5, '0', '教学楼 405',
       '校辩论队选拔与训练，参加市级中职学生辩论赛。', '2025-09-10 09:20:00'
WHERE NOT EXISTS (SELECT 1 FROM `team` WHERE `name` = '辩论社');

INSERT INTO `team` (`name`, `category_id`, `has_top`, `location`, `details`, `create_time`)
SELECT '街舞社', 2, '0', '体育馆 1 号馆',
       'Breaking / Hiphop / Jazz 三个方向，晚自习后集中排练。', '2025-09-10 09:25:00'
WHERE NOT EXISTS (SELECT 1 FROM `team` WHERE `name` = '街舞社');

INSERT INTO `team` (`name`, `category_id`, `has_top`, `location`, `details`, `create_time`)
SELECT '航模创新社', 3, '0', '实训楼 305',
       '无人机与固定翼航模制作、飞行训练，对接省青少年科技创新大赛。', '2025-09-10 09:30:00'
WHERE NOT EXISTS (SELECT 1 FROM `team` WHERE `name` = '航模创新社');

INSERT INTO `team` (`name`, `category_id`, `has_top`, `location`, `details`, `create_time`)
SELECT '篮球社', 1, '0', '室外篮球场',
       '日常训练、班级联赛组织与校队选拔。', '2025-09-11 09:00:00'
WHERE NOT EXISTS (SELECT 1 FROM `team` WHERE `name` = '篮球社');

INSERT INTO `team` (`name`, `category_id`, `has_top`, `location`, `details`, `create_time`)
SELECT '乒乓球社', 1, '0', '体育馆 3 号馆',
       '每周二、四训练，校内排名赛每月一次。', '2025-09-11 09:05:00'
WHERE NOT EXISTS (SELECT 1 FROM `team` WHERE `name` = '乒乓球社');

INSERT INTO `team` (`name`, `category_id`, `has_top`, `location`, `details`, `create_time`)
SELECT '足球社', 1, '0', '田径场',
       '十一人制与五人制训练，代表学校参加市中职足球联赛。', '2025-09-11 09:10:00'
WHERE NOT EXISTS (SELECT 1 FROM `team` WHERE `name` = '足球社');

INSERT INTO `team` (`name`, `category_id`, `has_top`, `location`, `details`, `create_time`)
SELECT '书法社', 2, '0', '教学楼 208',
       '硬笔与毛笔书法练习，春节义写春联是社团传统活动。', '2025-09-11 09:15:00'
WHERE NOT EXISTS (SELECT 1 FROM `team` WHERE `name` = '书法社');

INSERT INTO `team` (`name`, `category_id`, `has_top`, `location`, `details`, `create_time`)
SELECT '美术社', 2, '0', '实训楼 402',
       '素描、色彩与海报设计，承担校内宣传物料创作。', '2025-09-11 09:20:00'
WHERE NOT EXISTS (SELECT 1 FROM `team` WHERE `name` = '美术社');

INSERT INTO `team` (`name`, `category_id`, `has_top`, `location`, `details`, `create_time`)
SELECT '合唱团', 2, '0', '音乐教室',
       '混声合唱训练，参加校园文化艺术节与市级合唱比赛。', '2025-09-11 09:25:00'
WHERE NOT EXISTS (SELECT 1 FROM `team` WHERE `name` = '合唱团');

INSERT INTO `team` (`name`, `category_id`, `has_top`, `location`, `details`, `create_time`)
SELECT '动漫社', 2, '0', '教学楼 302',
       '动漫绘画、Cosplay 与配音，校园漫展主办社团。', '2025-09-11 09:30:00'
WHERE NOT EXISTS (SELECT 1 FROM `team` WHERE `name` = '动漫社');

INSERT INTO `team` (`name`, `category_id`, `has_top`, `location`, `details`, `create_time`)
SELECT '计算机兴趣社', 3, '0', '机房 2',
       '办公软件、图形图像处理与编程入门，辅导计算机等级考试。', '2025-09-12 09:00:00'
WHERE NOT EXISTS (SELECT 1 FROM `team` WHERE `name` = '计算机兴趣社');

INSERT INTO `team` (`name`, `category_id`, `has_top`, `location`, `details`, `create_time`)
SELECT '电子竞技社', 3, '0', '机房 3',
       '校园电竞联赛组织与战术训练，倡导健康游戏、限时训练。', '2025-09-12 09:05:00'
WHERE NOT EXISTS (SELECT 1 FROM `team` WHERE `name` = '电子竞技社');

INSERT INTO `team` (`name`, `category_id`, `has_top`, `location`, `details`, `create_time`)
SELECT '心理协会', 4, '0', '心理健康中心',
       '朋辈心理互助、心理健康月活动与心理剧排演。', '2025-09-12 09:10:00'
WHERE NOT EXISTS (SELECT 1 FROM `team` WHERE `name` = '心理协会');

INSERT INTO `team` (`name`, `category_id`, `has_top`, `location`, `details`, `create_time`)
SELECT '播音主持社', 5, '0', '校园广播站',
       '校园广播、活动主持与朗诵比赛，普通话考级辅导。', '2025-09-12 09:15:00'
WHERE NOT EXISTS (SELECT 1 FROM `team` WHERE `name` = '播音主持社');

INSERT INTO `team` (`name`, `category_id`, `has_top`, `location`, `details`, `create_time`)
SELECT '礼仪社', 4, '0', '形体训练室',
       '礼仪形体训练，承担学校重大活动的接待与颁奖服务。', '2025-09-12 09:20:00'
WHERE NOT EXISTS (SELECT 1 FROM `team` WHERE `name` = '礼仪社');

INSERT INTO `team` (`name`, `category_id`, `has_top`, `location`, `details`, `create_time`)
SELECT '铜艺手工社', 2, '0', '实训楼 106',
       '依托本地铜产业特色，开展铜艺錾刻、金属饰品制作与文创设计。', '2025-09-12 09:25:00'
WHERE NOT EXISTS (SELECT 1 FROM `team` WHERE `name` = '铜艺手工社');

INSERT INTO `team` (`name`, `category_id`, `has_top`, `location`, `details`, `create_time`)
SELECT '数控技术社', 3, '0', '数控实训车间',
       '数控加工编程与实操比武，选拔技能大赛选手。', '2025-09-12 09:30:00'
WHERE NOT EXISTS (SELECT 1 FROM `team` WHERE `name` = '数控技术社');

INSERT INTO `team` (`name`, `category_id`, `has_top`, `location`, `details`, `create_time`)
SELECT '电子商务社', 3, '0', '机房 1',
       '网店运营、直播助农与短视频带货实训。', '2025-09-12 09:35:00'
WHERE NOT EXISTS (SELECT 1 FROM `team` WHERE `name` = '电子商务社');
