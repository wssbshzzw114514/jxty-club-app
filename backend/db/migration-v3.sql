-- v1.3 身份识别 + 申请审批 + 公告权限（方言中立版：MySQL 8 与 H2(MySQL 模式) 均可直接执行）
-- ---------------------------------------------------------------------------
-- 覆盖契约《v1.3-身份识别申请审批公告权限契约》：
--   §1.1 student_roster 新增 phone（必填，应用层校验同学期唯一，允许存量 NULL）
--   §1.3 attendance_report_item 新增 class_name / phone（报表快照身份识别）
--   §2.2 join_apply（申请加入社团，身份证只存 SHA-256 哈希 + 脱敏串）
--   §2.4 quit_apply（申请退出社团）
-- 约束：仅用 ALTER TABLE ADD COLUMN / CREATE TABLE IF NOT EXISTS / CREATE INDEX IF NOT EXISTS，
--   全部语句幂等或可重复执行（ALTER 重复执行会报错，由 spring.sql.init.continue-on-error 跳过）。
-- 本文件在 application.yml 的 schema-locations 中紧随 migration-v2.sql 执行。
-- ---------------------------------------------------------------------------

-- 学生花名册：手机号（身份识别与联系；不做唯一索引，避免存量 NULL 冲突，同学期唯一由应用层校验）
ALTER TABLE `student_roster` ADD COLUMN `phone` varchar(20) DEFAULT NULL;

-- 报表快照明细：班级 + 手机号（生成快照时由 sys_user.username=stu_{rosterId} 反查花名册回填）
ALTER TABLE `attendance_report_item` ADD COLUMN `class_name` varchar(50) DEFAULT NULL;
ALTER TABLE `attendance_report_item` ADD COLUMN `phone` varchar(20) DEFAULT NULL;

-- 申请加入社团。status: 0-待审 1-通过 2-驳回。
-- 身份证号只存 SHA-256 哈希（id_card_hash）与脱敏串（id_card_mask，前 3 后 4），
-- 任何接口/日志/导出不得出现完整身份证号。
CREATE TABLE IF NOT EXISTS `join_apply` (
  `id`             bigint       NOT NULL AUTO_INCREMENT,
  `team_id`        bigint       NOT NULL,
  `user_id`        bigint       NOT NULL,
  `class_name`     varchar(100) DEFAULT NULL,
  `real_name`      varchar(50)  DEFAULT NULL,
  `phone`          varchar(20)  DEFAULT NULL,
  `id_card_hash`   varchar(64)  DEFAULT NULL,
  `id_card_mask`   varchar(20)  DEFAULT NULL,
  `status`         int          NOT NULL DEFAULT 0,
  `apply_time`     datetime     DEFAULT NULL,
  `reviewer_id`    bigint       DEFAULT NULL,
  `review_time`    datetime     DEFAULT NULL,
  `review_comment` varchar(500) DEFAULT NULL,
  PRIMARY KEY (`id`)
);
CREATE INDEX IF NOT EXISTS `idx_join_apply_team` ON `join_apply` (`team_id`, `status`);
CREATE INDEX IF NOT EXISTS `idx_join_apply_user` ON `join_apply` (`user_id`);

-- 申请退出社团。status: 0-待审 1-通过 2-驳回。
-- 通过后把对应 member.status 置 0（逻辑退出）。
CREATE TABLE IF NOT EXISTS `quit_apply` (
  `id`          bigint       NOT NULL AUTO_INCREMENT,
  `member_id`   bigint       DEFAULT NULL,
  `team_id`     bigint       NOT NULL,
  `user_id`     bigint       NOT NULL,
  `reason`      varchar(500) DEFAULT NULL,
  `status`      int          NOT NULL DEFAULT 0,
  `apply_time`  datetime     DEFAULT NULL,
  `reviewer_id` bigint       DEFAULT NULL,
  `review_time` datetime     DEFAULT NULL,
  PRIMARY KEY (`id`)
);
CREATE INDEX IF NOT EXISTS `idx_quit_apply_team` ON `quit_apply` (`team_id`, `status`);
CREATE INDEX IF NOT EXISTS `idx_quit_apply_user` ON `quit_apply` (`user_id`);
