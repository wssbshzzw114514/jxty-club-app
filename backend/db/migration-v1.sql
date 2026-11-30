-- jxty-club-app 阶段2 数据模型迁移（方言中立版：MySQL 8 与 H2(MySQL 模式) 均可直接执行）
-- ---------------------------------------------------------------------------
-- 覆盖契约文档《接口对照表》§3：
--   sys_user.user_kind、student_roster、attendance_session、attendance_record、
--   leave_request、attendance_report、attendance_report_item、sys_config
-- 约束：仅用 AUTO_INCREMENT / CREATE INDEX IF NOT EXISTS / CONSTRAINT UNIQUE，
--   不使用 CREATE DATABASE/USE/ENGINE/COLLATE/表级 COMMENT。
-- 本文件在 application.yml 的 schema-locations 中紧随 schema.sql 执行，
--   全部语句幂等或可重复执行（ALTER 重复执行会报错，由 continue-on-error 跳过）。
-- ---------------------------------------------------------------------------

-- 用户类型：0-学生 1-教师 2-管理员（存量数据在登录返回时按 is_admin 兼容推断）
ALTER TABLE `sys_user` ADD COLUMN `user_kind` int DEFAULT 0;
-- 存量兼容：管理员统一标记为 2（幂等，可重复执行）
UPDATE `sys_user` SET `user_kind` = 2 WHERE `is_admin` = 1;

-- 学生花名册。身份证号只存 SHA-256 哈希，库里不出现明文。
-- 同学期同班级同姓名只允许一条（重复导入视为冲突行）。
CREATE TABLE IF NOT EXISTS `student_roster` (
  `id`            bigint       NOT NULL AUTO_INCREMENT,
  `semester`      varchar(20)  NOT NULL,
  `class_name`    varchar(100) NOT NULL,
  `real_name`     varchar(50)  NOT NULL,
  `id_card_hash`  varchar(64)  NOT NULL,
  `status`        int          NOT NULL DEFAULT 1,
  `create_time`   datetime     DEFAULT NULL,
  PRIMARY KEY (`id`),
  CONSTRAINT `uk_roster_semester_class_name` UNIQUE (`semester`, `class_name`, `real_name`)
);
CREATE INDEX IF NOT EXISTS `idx_roster_semester` ON `student_roster` (`semester`);
CREATE INDEX IF NOT EXISTS `idx_roster_class_name` ON `student_roster` (`class_name`);
CREATE INDEX IF NOT EXISTS `idx_roster_id_card_hash` ON `student_roster` (`id_card_hash`);

-- 考勤场次。code 为 6 位签到码；qr_token 为 HMAC(sessionId|expireEpoch) 的 hex。
-- status: 1-进行中 0-已结束。
CREATE TABLE IF NOT EXISTS `attendance_session` (
  `id`           bigint       NOT NULL AUTO_INCREMENT,
  `team_id`      bigint       NOT NULL,
  `title`        varchar(200) DEFAULT NULL,
  `creator_id`   bigint       DEFAULT NULL,
  `start_time`   datetime     DEFAULT NULL,
  `end_time`     datetime     DEFAULT NULL,
  `late_minutes` int          NOT NULL DEFAULT 0,
  `code`         varchar(10)  NOT NULL,
  `qr_token`     varchar(64)  DEFAULT NULL,
  `status`       int          NOT NULL DEFAULT 1,
  `create_time`  datetime     DEFAULT NULL,
  PRIMARY KEY (`id`),
  CONSTRAINT `uk_attendance_session_code` UNIQUE (`code`)
);
CREATE INDEX IF NOT EXISTS `idx_session_team` ON `attendance_session` (`team_id`, `start_time`);

-- 签到记录。status: 1-出勤 2-迟到；method: code/qr/manual。
-- (session_id, user_id) 唯一约束用于一人一签防重，重复签到会触发 DuplicateKeyException。
CREATE TABLE IF NOT EXISTS `attendance_record` (
  `id`           bigint      NOT NULL AUTO_INCREMENT,
  `session_id`   bigint      NOT NULL,
  `user_id`      bigint      NOT NULL,
  `status`       int         NOT NULL DEFAULT 1,
  `method`       varchar(10) DEFAULT NULL,
  `checkin_time` datetime    DEFAULT NULL,
  `create_time`  datetime    DEFAULT NULL,
  PRIMARY KEY (`id`),
  CONSTRAINT `uk_attendance_record_user` UNIQUE (`session_id`, `user_id`)
);
CREATE INDEX IF NOT EXISTS `idx_record_user` ON `attendance_record` (`user_id`);

-- 请假申请。status: 0-待审批 1-通过 2-驳回。
CREATE TABLE IF NOT EXISTS `leave_request` (
  `id`          bigint       NOT NULL AUTO_INCREMENT,
  `user_id`     bigint       NOT NULL,
  `team_id`     bigint       NOT NULL,
  `start_time`  datetime     DEFAULT NULL,
  `end_time`    datetime     DEFAULT NULL,
  `reason`      varchar(500) DEFAULT NULL,
  `status`      int          NOT NULL DEFAULT 0,
  `reviewer_id` bigint       DEFAULT NULL,
  `comment`     varchar(500) DEFAULT NULL,
  `create_time` datetime     DEFAULT NULL,
  PRIMARY KEY (`id`)
);
CREATE INDEX IF NOT EXISTS `idx_leave_team` ON `leave_request` (`team_id`, `status`);
CREATE INDEX IF NOT EXISTS `idx_leave_user` ON `leave_request` (`user_id`);

-- 考勤报表快照（同社团同周期重复生成时先删旧快照）
CREATE TABLE IF NOT EXISTS `attendance_report` (
  `id`           bigint       NOT NULL AUTO_INCREMENT,
  `team_id`      bigint       NOT NULL,
  `period_start` datetime     DEFAULT NULL,
  `period_end`   datetime     DEFAULT NULL,
  `period_type`  varchar(20)  DEFAULT NULL,
  `summary_json` text,
  `create_time`  datetime     DEFAULT NULL,
  PRIMARY KEY (`id`)
);
CREATE INDEX IF NOT EXISTS `idx_report_team_period` ON `attendance_report` (`team_id`, `period_start`, `period_end`);

-- 报表快照明细（每成员一行）
CREATE TABLE IF NOT EXISTS `attendance_report_item` (
  `id`            bigint       NOT NULL AUTO_INCREMENT,
  `report_id`     bigint       NOT NULL,
  `user_id`       bigint       NOT NULL,
  `nick_name`     varchar(50)  DEFAULT NULL,
  `should_attend` int          NOT NULL DEFAULT 0,
  `attended`      int          NOT NULL DEFAULT 0,
  `absent`        int          NOT NULL DEFAULT 0,
  `late`          int          NOT NULL DEFAULT 0,
  `leave`         int          NOT NULL DEFAULT 0,
  `rate`          double       NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`)
);
CREATE INDEX IF NOT EXISTS `idx_report_item_report` ON `attendance_report_item` (`report_id`);

-- 软件自定义配置（carousel.*、notice.marquee、home.welcome、report.* 等）
CREATE TABLE IF NOT EXISTS `sys_config` (
  `cfg_key`     varchar(100) NOT NULL,
  `cfg_value`   text,
  `remark`      varchar(200) DEFAULT NULL,
  `update_time` datetime     DEFAULT NULL,
  PRIMARY KEY (`cfg_key`)
);
