-- 开箱演示数据（可选，方言中立、幂等）。
-- ---------------------------------------------------------------------------
-- 启用方式：启动后端时设置环境变量
--   DATA_LOCATIONS=file:./db/seed-admin.sql,file:./db/seed-demo.sql
-- ⚠️ 正式上线前请勿启用本文件；已启用时执行 db/clear-demo.sql 清理（见 README）。
-- 演示身份证号均为虚构号码，服务端只存 SHA-256 哈希，数据库不含明文。
-- ---------------------------------------------------------------------------

-- 花名册：两个班 4 名学生（学期 2026-2027-1）
INSERT INTO `student_roster` (`semester`, `class_name`, `real_name`, `id_card_hash`, `status`, `create_time`)
SELECT '2026-2027-1', '计算机2401', '张明', '0bbcf2b6940a1258e63b0c40a7b5c8c67882c97465161979166d44ed7dfba243', 1, CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM `student_roster` WHERE `semester`='2026-2027-1' AND `class_name`='计算机2401' AND `real_name`='张明');
INSERT INTO `student_roster` (`semester`, `class_name`, `real_name`, `id_card_hash`, `status`, `create_time`)
SELECT '2026-2027-1', '计算机2401', '李欣', 'a98bc3edd56d35285154f7601d1314279479f54873e30b2c9d91d0f91cf16f51', 1, CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM `student_roster` WHERE `semester`='2026-2027-1' AND `class_name`='计算机2401' AND `real_name`='李欣');
INSERT INTO `student_roster` (`semester`, `class_name`, `real_name`, `id_card_hash`, `status`, `create_time`)
SELECT '2026-2027-1', '数控2302', '王浩', '4616a7640d7691ed900d8ed6c003ece5b810e00586e636439e2635830ed831e1', 1, CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM `student_roster` WHERE `semester`='2026-2027-1' AND `class_name`='数控2302' AND `real_name`='王浩');
INSERT INTO `student_roster` (`semester`, `class_name`, `real_name`, `id_card_hash`, `status`, `create_time`)
SELECT '2026-2027-1', '数控2302', '陈雨', '3a0520a85870a1b6a2307fcd2f1ec035d834259b610bf3df3ed442d92e0adc39', 1, CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM `student_roster` WHERE `semester`='2026-2027-1' AND `class_name`='数控2302' AND `real_name`='陈雨');

-- 演示社团（基座 team 表）
INSERT INTO `team` (`id`, `category_id`, `name`, `image`, `details`, `create_time`, `has_top`)
SELECT 1, 2, '吉他社', '', '以琴会友，用音乐点亮校园生活。每周三晚在艺术楼排练，欢迎零基础加入。', CURRENT_TIMESTAMP, '1'
WHERE NOT EXISTS (SELECT 1 FROM `team` WHERE `id` = 1);
INSERT INTO `team` (`id`, `category_id`, `name`, `image`, `details`, `create_time`, `has_top`)
SELECT 2, 1, '羽毛球社', '', '挥洒汗水，切磋球技。校队选拔与日常约球同步进行。', CURRENT_TIMESTAMP, '1'
WHERE NOT EXISTS (SELECT 1 FROM `team` WHERE `id` = 2);

-- 演示公告（基座 news 表：type=2 公告）
INSERT INTO `news` (`id`, `type`, `create_id`, `team_id`, `title`, `details`, `has_top`, `create_time`, `status`)
SELECT 1, '2', 1, NULL, '欢迎使用校园社团管理软件', '第一版已上线：浏览社团、申请加入、扫码签到、请假与考勤报表。', '1', CURRENT_TIMESTAMP, 1
WHERE NOT EXISTS (SELECT 1 FROM `news` WHERE `id` = 1);

-- 软件自定义配置（首页轮播图/公告/欢迎语/报表周期）
INSERT INTO `sys_config` (`cfg_key`, `cfg_value`, `remark`, `update_time`)
SELECT 'home.welcome', '欢迎来到校园社团管理平台', '首页欢迎语', CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM `sys_config` WHERE `cfg_key` = 'home.welcome');
INSERT INTO `sys_config` (`cfg_key`, `cfg_value`, `remark`, `update_time`)
SELECT 'notice.marquee', '本学期社团招新进行中，欢迎同学们踊跃报名！', '公告跑马灯', CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM `sys_config` WHERE `cfg_key` = 'notice.marquee');
INSERT INTO `sys_config` (`cfg_key`, `cfg_value`, `remark`, `update_time`)
SELECT 'carousel.1.title', '社团，让校园更精彩', '轮播图1标题', CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM `sys_config` WHERE `cfg_key` = 'carousel.1.title');
INSERT INTO `sys_config` (`cfg_key`, `cfg_value`, `remark`, `update_time`)
SELECT 'report.cron', '0 0 2 * * *', '报表生成 cron（每天 02:00）', CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM `sys_config` WHERE `cfg_key` = 'report.cron');
INSERT INTO `sys_config` (`cfg_key`, `cfg_value`, `remark`, `update_time`)
SELECT 'report.periodType', 'daily', '报表周期语义 daily/weekly/monthly', CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM `sys_config` WHERE `cfg_key` = 'report.periodType');
INSERT INTO `sys_config` (`cfg_key`, `cfg_value`, `remark`, `update_time`)
SELECT 'report.enabled', 'true', '是否启用定时生成', CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM `sys_config` WHERE `cfg_key` = 'report.enabled');

-- v1.2 演示：普通管理员 manager/123456，仅“花名册 + 教师管理”权限（幂等）
-- 姓名与 APP 离线 LocalStore 种子保持一致（教务管理员），保证在线/离线演示观感相同
INSERT INTO `sys_user` (`username`, `password`, `nick_name`, `sex`, `phone`, `status`, `is_admin`, `is_super`, `permissions`, `user_kind`, `create_time`)
SELECT 'manager', '123456', '教务管理员', '0', '', 1, 1, 0, 'roster,teacher', 2, CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM `sys_user` WHERE `username` = 'manager');
-- 存量演示库兼容：早期插入的 manager 姓名是「社团管理员」，这里幂等纠正（只改演示账号）
UPDATE `sys_user` SET `nick_name` = '教务管理员' WHERE `username` = 'manager' AND `nick_name` = '社团管理员';

-- ===========================================================================
-- v1.5 扩充演示人员（与 APP 离线 flutter_app/lib/core/local_store.dart 的 _seed() 同步）
-- 超管 admin 已由 seed-admin.sql 提供；这里补充 4 个普通管理员 + 4 个教师 + 7 个学生 + 5 个社团。
-- 全部 INSERT 幂等；身份证号均虚构，库里只存 SHA-256 哈希。
-- ===========================================================================

-- 普通管理员：权限组合错开，便于逐项验证；disabled_admin 为停用账号（status=0）
INSERT INTO `sys_user` (`user_id`, `username`, `password`, `nick_name`, `sex`, `phone`, `status`, `is_admin`, `is_super`, `permissions`, `user_kind`, `create_time`)
SELECT 9003, 'ops_all', '123456', '运营管理员', '0', '13800000003', 1, 1, 0, 'roster,roster.import,teacher,team,attendance,report,report.export,config,news', 2, CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM `sys_user` WHERE `username` = 'ops_all');
INSERT INTO `sys_user` (`user_id`, `username`, `password`, `nick_name`, `sex`, `phone`, `status`, `is_admin`, `is_super`, `permissions`, `user_kind`, `create_time`)
SELECT 9004, 'reader', '123456', '报表观察员', '0', '13800000004', 1, 1, 0, 'report', 2, CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM `sys_user` WHERE `username` = 'reader');
INSERT INTO `sys_user` (`user_id`, `username`, `password`, `nick_name`, `sex`, `phone`, `status`, `is_admin`, `is_super`, `permissions`, `user_kind`, `create_time`)
SELECT 9005, 'club_ops', '123456', '社团管理员', '0', '13800000005', 1, 1, 0, 'team,news,attendance', 2, CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM `sys_user` WHERE `username` = 'club_ops');
INSERT INTO `sys_user` (`user_id`, `username`, `password`, `nick_name`, `sex`, `phone`, `status`, `is_admin`, `is_super`, `permissions`, `user_kind`, `create_time`)
SELECT 9006, 'disabled_admin', '123456', '停用管理员', '0', '13800000006', 0, 1, 0, 'roster', 2, CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM `sys_user` WHERE `username` = 'disabled_admin');

-- 教师账号（user_kind=1、非管理员），手机号唯一；teacher_unbound 故意不绑定社团
INSERT INTO `sys_user` (`user_id`, `username`, `password`, `nick_name`, `sex`, `phone`, `status`, `is_admin`, `is_super`, `user_kind`, `create_time`)
SELECT 2101, 'teacher_wang', '123456', '王老师', '0', '13800002101', 1, 0, 0, 1, CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM `sys_user` WHERE `username` = 'teacher_wang');
INSERT INTO `sys_user` (`user_id`, `username`, `password`, `nick_name`, `sex`, `phone`, `status`, `is_admin`, `is_super`, `user_kind`, `create_time`)
SELECT 2102, 'teacher_zhao', '123456', '赵老师', '0', '13800002102', 1, 0, 0, 1, CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM `sys_user` WHERE `username` = 'teacher_zhao');
INSERT INTO `sys_user` (`user_id`, `username`, `password`, `nick_name`, `sex`, `phone`, `status`, `is_admin`, `is_super`, `user_kind`, `create_time`)
SELECT 2103, 'teacher_li', '123456', '李老师', '0', '13800002103', 1, 0, 0, 1, CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM `sys_user` WHERE `username` = 'teacher_li');
INSERT INTO `sys_user` (`user_id`, `username`, `password`, `nick_name`, `sex`, `phone`, `status`, `is_admin`, `is_super`, `user_kind`, `create_time`)
SELECT 2104, 'teacher_unbound', '123456', '未绑定教师', '0', '13800002104', 1, 0, 0, 1, CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM `sys_user` WHERE `username` = 'teacher_unbound');

-- 花名册 7 名学生（phone 为 v1.3 必填列，11 位手机号）。
-- 陈雨在老种子里已存在（数控2302），此处按同学期+班级+姓名幂等跳过，不重复插入。
INSERT INTO `student_roster` (`semester`, `class_name`, `real_name`, `id_card_hash`, `phone`, `status`, `create_time`)
SELECT '2026-2027-1', '数控2302', '陈雨', 'f2416beb0f41e18c8c99a4f278a9d15610fb49bcfdc33d3e43757dad2ad4268d', '13800001101', 1, CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM `student_roster` WHERE `semester` = '2026-2027-1' AND `class_name` = '数控2302' AND `real_name` = '陈雨');
INSERT INTO `student_roster` (`semester`, `class_name`, `real_name`, `id_card_hash`, `phone`, `status`, `create_time`)
SELECT '2026-2027-1', '计算机2402', '刘洋', '1be8405e30673f0e1133904b61ff812993fbf983d8aca5f5a7a7d1d92aec0a27', '13800001102', 1, CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM `student_roster` WHERE `semester` = '2026-2027-1' AND `class_name` = '计算机2402' AND `real_name` = '刘洋');
INSERT INTO `student_roster` (`semester`, `class_name`, `real_name`, `id_card_hash`, `phone`, `status`, `create_time`)
SELECT '2026-2027-1', '计算机2402', '周敏', '5e35be0deda5dde7f2f15ad7423b550617dd1d0009fc15562ba3a6e7a2a1e25c', '13800001103', 1, CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM `student_roster` WHERE `semester` = '2026-2027-1' AND `class_name` = '计算机2402' AND `real_name` = '周敏');
INSERT INTO `student_roster` (`semester`, `class_name`, `real_name`, `id_card_hash`, `phone`, `status`, `create_time`)
SELECT '2026-2027-1', '会计2401', '吴磊', '9d5b518f249189298dc48cc5fac5b4f05b5d54c11b62d644037934e84b21da40', '13800001104', 1, CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM `student_roster` WHERE `semester` = '2026-2027-1' AND `class_name` = '会计2401' AND `real_name` = '吴磊');
INSERT INTO `student_roster` (`semester`, `class_name`, `real_name`, `id_card_hash`, `phone`, `status`, `create_time`)
SELECT '2026-2027-1', '会计2401', '郑爽', '1e46d5f1ed698b3799118e693520fb5b550a8522e150a120cc2d4d9972d88f33', '13800001105', 1, CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM `student_roster` WHERE `semester` = '2026-2027-1' AND `class_name` = '会计2401' AND `real_name` = '郑爽');
INSERT INTO `student_roster` (`semester`, `class_name`, `real_name`, `id_card_hash`, `phone`, `status`, `create_time`)
SELECT '2026-2027-1', '计算机2401', '孙浩', '0546c64813d580086c465ce71b460726a075809994e3df558c6fc447c8a2a9c7', '13800001106', 0, CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM `student_roster` WHERE `semester` = '2026-2027-1' AND `class_name` = '计算机2401' AND `real_name` = '孙浩');
INSERT INTO `student_roster` (`semester`, `class_name`, `real_name`, `id_card_hash`, `phone`, `status`, `create_time`)
SELECT '2026-2027-1', '数控2302', '何静', 'adb1db38ded96b1e4953a33b4fcb4dd5669e018cedf5aea994c8d56d446052c6', '13800001107', 1, CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM `student_roster` WHERE `semester` = '2026-2027-1' AND `class_name` = '数控2302' AND `real_name` = '何静');

-- 演示社团：id 11~15（与 APP 离线种子同名同分类）
INSERT INTO `team` (`id`, `category_id`, `name`, `image`, `details`, `create_time`, `has_top`)
SELECT 11, 1, '摄影社', '', '光影记录校园生活，定期组织外拍与作品交流会。', CURRENT_TIMESTAMP, '0'
WHERE NOT EXISTS (SELECT 1 FROM `team` WHERE `id` = 11);
INSERT INTO `team` (`id`, `category_id`, `name`, `image`, `details`, `create_time`, `has_top`)
SELECT 12, 3, '青年志愿者协会', '', '参与校园与社区志愿服务，传递青春正能量。', CURRENT_TIMESTAMP, '0'
WHERE NOT EXISTS (SELECT 1 FROM `team` WHERE `id` = 12);
INSERT INTO `team` (`id`, `category_id`, `name`, `image`, `details`, `create_time`, `has_top`)
SELECT 13, 2, '辩论社', '', '以辩会友，锻炼逻辑表达与临场思辨能力。', CURRENT_TIMESTAMP, '0'
WHERE NOT EXISTS (SELECT 1 FROM `team` WHERE `id` = 13);
INSERT INTO `team` (`id`, `category_id`, `name`, `image`, `details`, `create_time`, `has_top`)
SELECT 14, 4, '街舞社', '', '街舞爱好者聚集地，每周安排基础与进阶训练。', CURRENT_TIMESTAMP, '0'
WHERE NOT EXISTS (SELECT 1 FROM `team` WHERE `id` = 14);
INSERT INTO `team` (`id`, `category_id`, `name`, `image`, `details`, `create_time`, `has_top`)
SELECT 15, 1, '航模创新社', '', '无人机与航模设计、装配与飞行实践。', CURRENT_TIMESTAMP, '0'
WHERE NOT EXISTS (SELECT 1 FROM `team` WHERE `id` = 15);

-- 成员关系：role 只用 0（普通成员）/ 2（社长）/ 3（指导教师），role=1 已彻底删除。
-- 后端社团 id 从 1/2 与 11~15 起，故把离线种子里的 team3/4/5 映射到后端真实存在的 11/12/13。
-- 教师 role=3：王老师带摄影社 + 青年志愿者协会；赵老师带辩论社；李老师带羽毛球社（id=2）
INSERT INTO `member` (`team_id`, `user_id`, `role`, `status`, `join_time`)
SELECT 11, 2101, 3, 1, CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM `member` WHERE `team_id` = 11 AND `user_id` = 2101 AND `role` = 3);
INSERT INTO `member` (`team_id`, `user_id`, `role`, `status`, `join_time`)
SELECT 12, 2101, 3, 1, CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM `member` WHERE `team_id` = 12 AND `user_id` = 2101 AND `role` = 3);
INSERT INTO `member` (`team_id`, `user_id`, `role`, `status`, `join_time`)
SELECT 13, 2102, 3, 1, CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM `member` WHERE `team_id` = 13 AND `user_id` = 2102 AND `role` = 3);
INSERT INTO `member` (`team_id`, `user_id`, `role`, `status`, `join_time`)
SELECT 2, 2103, 3, 1, CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM `member` WHERE `team_id` = 2 AND `user_id` = 2103 AND `role` = 3);
-- 学生社长 role=2：刘洋→摄影社、周敏→青年志愿者协会、郑爽→辩论社
INSERT INTO `member` (`team_id`, `user_id`, `role`, `status`, `join_time`)
SELECT 11, 1102, 2, 1, CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM `member` WHERE `team_id` = 11 AND `user_id` = 1102 AND `role` = 2);
INSERT INTO `member` (`team_id`, `user_id`, `role`, `status`, `join_time`)
SELECT 12, 1103, 2, 1, CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM `member` WHERE `team_id` = 12 AND `user_id` = 1103 AND `role` = 2);
INSERT INTO `member` (`team_id`, `user_id`, `role`, `status`, `join_time`)
SELECT 13, 1105, 2, 1, CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM `member` WHERE `team_id` = 13 AND `user_id` = 1105 AND `role` = 2);
-- 普通成员 role=0
INSERT INTO `member` (`team_id`, `user_id`, `role`, `status`, `join_time`)
SELECT 2, 1101, 0, 1, CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM `member` WHERE `team_id` = 2 AND `user_id` = 1101 AND `role` = 0);
INSERT INTO `member` (`team_id`, `user_id`, `role`, `status`, `join_time`)
SELECT 2, 1104, 0, 1, CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM `member` WHERE `team_id` = 2 AND `user_id` = 1104 AND `role` = 0);
INSERT INTO `member` (`team_id`, `user_id`, `role`, `status`, `join_time`)
SELECT 11, 1105, 0, 1, CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM `member` WHERE `team_id` = 11 AND `user_id` = 1105 AND `role` = 0);
INSERT INTO `member` (`team_id`, `user_id`, `role`, `status`, `join_time`)
SELECT 12, 1105, 0, 1, CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM `member` WHERE `team_id` = 12 AND `user_id` = 1105 AND `role` = 0);
INSERT INTO `member` (`team_id`, `user_id`, `role`, `status`, `join_time`)
SELECT 2, 1107, 0, 1, CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM `member` WHERE `team_id` = 2 AND `user_id` = 1107 AND `role` = 0);
-- 孙浩为停用成员（status=0）
INSERT INTO `member` (`team_id`, `user_id`, `role`, `status`, `join_time`)
SELECT 1, 1106, 0, 0, CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM `member` WHERE `team_id` = 1 AND `user_id` = 1106 AND `role` = 0);
