-- v6：社团归档找回 + 学生手机号密码绑定 + 一次性危险操作令牌
-- ---------------------------------------------------------------------------
-- 背景（v1.8.0）：
--   1) 删社团要能「找回」：物理删除会连成员/考勤/报表一起清掉，删错了就没了。
--      这里新增 team_archive 归档表，删除时把整棵依赖数据打包成快照存起来，
--      管理员可从「已删除社团」列表原样恢复。
--   2) 学生身份识别改为「身份证核验一次性绑定 + 手机号独立密码登录」：
--      sys_user 增��� bind_status / must_change_pwd / roster_id 三个字段，
--      roster_id 关联 student_roster.id，bind_status=1 表示已完成绑定。
--   3) sys_user.phone 加索引，供手机号登录反查账号。
-- 约束：仅新增表与可空列，全部语句幂等；重复执行由 spring.sql.init.continue-on-error 跳过。
-- 方言中立：H2(MySQL 模式) 与 MySQL 8 通用。
-- ---------------------------------------------------------------------------

-- 社团归档快照：删除社团时把依赖数据打包进 snapshot_json，管理员可原样恢复
CREATE TABLE IF NOT EXISTS `team_archive` (
  `id`              bigint       NOT NULL AUTO_INCREMENT,
  `team_id`         bigint       DEFAULT NULL,
  `team_name`       varchar(100) DEFAULT NULL,
  `category_id`     bigint       DEFAULT NULL,
  `image`           varchar(500) DEFAULT NULL,
  `details`         text,
  `create_time`     datetime     DEFAULT NULL,
  `has_top`         varchar(10)  DEFAULT '0',
  `leader`          varchar(50)  DEFAULT NULL,
  `location`        varchar(100) DEFAULT NULL,
  `found_date`      datetime     DEFAULT NULL,
  `snapshot_json`   text,
  `deleted_at`      datetime     DEFAULT NULL,
  `deleted_by`      bigint       DEFAULT NULL,
  `deleted_by_name` varchar(50)  DEFAULT NULL,
  `restored_at`     datetime     DEFAULT NULL,
  `status`          int          NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`)
);
CREATE INDEX IF NOT EXISTS `idx_team_archive_status` ON `team_archive` (`status`, `deleted_at`);
CREATE INDEX IF NOT EXISTS `idx_team_archive_team` ON `team_archive` (`team_id`);

-- 学生账号：绑定状态 / 首次登录强制改密 / 关联花名册
ALTER TABLE `sys_user` ADD COLUMN `bind_status` int DEFAULT 0;
ALTER TABLE `sys_user` ADD COLUMN `must_change_pwd` int DEFAULT 0;
ALTER TABLE `sys_user` ADD COLUMN `roster_id` bigint DEFAULT NULL;

-- 手机号登录反查账号（不建唯一约束：历史数据可能重复，绑定时在应用层查重）
CREATE INDEX IF NOT EXISTS `idx_sys_user_phone` ON `sys_user` (`phone`);
CREATE INDEX IF NOT EXISTS `idx_sys_user_roster` ON `sys_user` (`roster_id`);
