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
