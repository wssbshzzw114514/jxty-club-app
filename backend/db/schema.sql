-- 高校社团管理系统 数据库结构（方言中立版：MySQL 8 与 H2(MySQL 模式) 均可直接执行）
-- ---------------------------------------------------------------------------
-- 演进说明（2026-11-30，jxty-club-app 项目）：
--   原文件为 mysqldump 导出，含 CREATE DATABASE/USE/ENGINE/COLLATE/表级 COMMENT 等
--   MySQL 专有语法。本地开发使用 H2 文件库（MODE=MySQL），故改写为中立语法：
--   - 索引统一用独立的 CREATE INDEX IF NOT EXISTS 语句（两方言均支持）
--   - 唯一约束用 CONSTRAINT ... UNIQUE（两方言均支持）
--   - 列注释改为表上方注释块，避免方言差异
--   - MySQL 使用方式：先建库（CREATE DATABASE club DEFAULT CHARACTER SET utf8mb4;），
--     再执行本文件（mysql -u root -p club < db/schema.sql）
--
-- 表关系（逻辑外键，库里没有建外键约束）：
--   team.category_id      -> team_category.id
--   news.create_id        -> sys_user.user_id
--   member.team_id        -> team.id
--   member.user_id        -> sys_user.user_id
-- ---------------------------------------------------------------------------

-- 用户表：后台用户 / 前台用户同一张表，is_admin = 1 表示管理员。
--   password 存 BCrypt 哈希；历史明文密码会在登录成功时自动升级。
--   user_kind 为本项目新增：0-学生 1-教师 2-管理员（见 migration-v1.sql）
CREATE TABLE IF NOT EXISTS `sys_user` (
  `user_id`   bigint       NOT NULL AUTO_INCREMENT,
  `username`  varchar(50)  NOT NULL,
  `password`  varchar(100) NOT NULL,
  `nick_name` varchar(50)  DEFAULT NULL,
  `sex`       varchar(10)  DEFAULT NULL,
  `phone`     varchar(20)  DEFAULT NULL,
  `status`    int          DEFAULT 1,
  `is_admin`  int          DEFAULT 0,
  `avatar`              varchar(255) DEFAULT NULL,
  `security_question`   varchar(100) DEFAULT NULL,
  `security_answer_hash` varchar(100) DEFAULT NULL,
  PRIMARY KEY (`user_id`),
  -- 注意：新库这里先按 username 唯一建约束，migration-v10.sql 会把它换成
  -- (username, user_kind) 复合唯一。不能直接在这里写复合键——建表时 user_kind
  -- 列还不存在（由 migration-v1.sql 添加）。
  CONSTRAINT `uk_sys_user_username` UNIQUE (`username`)
);

-- 社团分类，order_num 控制下拉框/列表顺序
CREATE TABLE IF NOT EXISTS `team_category` (
  `id`        bigint      NOT NULL AUTO_INCREMENT,
  `name`      varchar(100) DEFAULT NULL,
  `order_num` int          DEFAULT 0,
  PRIMARY KEY (`id`)
);

-- 社团，has_top = '1' 时出现在门户首页"推荐社团"
CREATE TABLE IF NOT EXISTS `team` (
  `id`          bigint       NOT NULL AUTO_INCREMENT,
  `category_id` bigint       DEFAULT NULL,
  `name`        varchar(100) DEFAULT NULL,
  `image`       varchar(500) DEFAULT NULL,
  `details`     text,
  `create_time` datetime     DEFAULT NULL,
  `has_top`     varchar(10)  DEFAULT '0',
  PRIMARY KEY (`id`)
);
CREATE INDEX IF NOT EXISTS `idx_team_category` ON `team` (`category_id`);

-- 活动 / 新闻 / 公告共用一张表，用 type 区分：'0' 活动  '1' 新闻  '2' 公告
CREATE TABLE IF NOT EXISTS `news` (
  `id`          bigint       NOT NULL AUTO_INCREMENT,
  `type`        varchar(10)  DEFAULT NULL,
  `create_id`   bigint       DEFAULT NULL,
  `team_id`     bigint       DEFAULT NULL,
  `image`       varchar(500) DEFAULT NULL,
  `title`       varchar(200) DEFAULT NULL,
  `details`     text,
  `has_top`     varchar(10)  DEFAULT '0',
  `create_time` datetime     DEFAULT NULL,
  `status`      tinyint      NOT NULL DEFAULT 1,
  `view_count`  int          NOT NULL DEFAULT 0,
  `max_participants` int     NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`)
);
CREATE INDEX IF NOT EXISTS `idx_news_type_top` ON `news` (`type`, `has_top`);
CREATE INDEX IF NOT EXISTS `idx_news_team` ON `news` (`team_id`);
CREATE INDEX IF NOT EXISTS `idx_news_create_time` ON `news` (`create_time`);

-- 社团成员。退出社团是逻辑删除：status 置 0，记录保留；
-- 同一个 (team_id, user_id) 允许多行（退出再加入会新增一行），不要建唯一索引。
-- role：0-普通成员 1-管理员 2-社长 3-指导教师（3 为本项目新增，与社长同权）
CREATE TABLE IF NOT EXISTS `member` (
  `id`        bigint   NOT NULL AUTO_INCREMENT,
  `team_id`   bigint   DEFAULT NULL,
  `user_id`   bigint   DEFAULT NULL,
  `role`      int      DEFAULT 0,
  `status`    int      DEFAULT 1,
  `join_time` datetime DEFAULT NULL,
  PRIMARY KEY (`id`)
);
CREATE INDEX IF NOT EXISTS `idx_member_team` ON `member` (`team_id`, `status`);
CREATE INDEX IF NOT EXISTS `idx_member_user` ON `member` (`user_id`, `status`);

-- 社团成立申请：通过后自动建社团并把申请人设为社长
CREATE TABLE IF NOT EXISTS `team_apply` (
  `id`            bigint       NOT NULL AUTO_INCREMENT,
  `name`          varchar(100) NOT NULL,
  `category_id`   bigint       DEFAULT NULL,
  `reason`        varchar(500) DEFAULT NULL,
  `applicant_id`  bigint       NOT NULL,
  `status`        tinyint      NOT NULL DEFAULT 0,
  `review_id`     bigint       DEFAULT NULL,
  `review_time`   datetime     DEFAULT NULL,
  `reject_reason` varchar(200) DEFAULT NULL,
  `team_id`       bigint       DEFAULT NULL,
  `create_time`   datetime     DEFAULT NULL,
  PRIMARY KEY (`id`)
);
CREATE INDEX IF NOT EXISTS `idx_team_apply_status` ON `team_apply` (`status`);
CREATE INDEX IF NOT EXISTS `idx_team_apply_applicant` ON `team_apply` (`applicant_id`);

-- 操作审计日志：记录写操作与失败的读操作，不记请求体（查询串脱敏后保存）
CREATE TABLE IF NOT EXISTS `audit_log` (
  `id`           bigint       NOT NULL AUTO_INCREMENT,
  `user_id`      bigint       DEFAULT NULL,
  `username`     varchar(50)  DEFAULT NULL,
  `method`       varchar(10)  NOT NULL,
  `path`         varchar(200) NOT NULL,
  `ip`           varchar(64)  DEFAULT NULL,
  `status`       int          DEFAULT NULL,
  `duration_ms`  int          DEFAULT NULL,
  `action`       varchar(100) DEFAULT NULL,
  `biz_code`     int          DEFAULT NULL,
  `result_msg`   varchar(255) DEFAULT NULL,
  `error_detail` varchar(500) DEFAULT NULL,
  `client_info`  varchar(100) DEFAULT NULL,
  `query_string` varchar(300) DEFAULT NULL,
  `create_time`  datetime     DEFAULT NULL,
  PRIMARY KEY (`id`)
);
CREATE INDEX IF NOT EXISTS `idx_audit_time` ON `audit_log` (`create_time`);
CREATE INDEX IF NOT EXISTS `idx_audit_user` ON `audit_log` (`user_id`);
CREATE INDEX IF NOT EXISTS `idx_audit_biz_code` ON `audit_log` (`biz_code`);

-- 站内通知：报名、审核结果、新成员等事件
CREATE TABLE IF NOT EXISTS `notification` (
  `id`          bigint      NOT NULL AUTO_INCREMENT,
  `user_id`     bigint      NOT NULL,
  `type`        varchar(20) NOT NULL DEFAULT 'system',
  `title`       varchar(100) NOT NULL,
  `content`     varchar(500) DEFAULT NULL,
  `link`        varchar(200) DEFAULT NULL,
  `is_read`     tinyint     NOT NULL DEFAULT 0,
  `create_time` datetime    DEFAULT NULL,
  PRIMARY KEY (`id`)
);
CREATE INDEX IF NOT EXISTS `idx_notification_user` ON `notification` (`user_id`, `is_read`);

-- 活动报名：同一用户对同一活动只留一行，取消报名把 status 置 0
CREATE TABLE IF NOT EXISTS `activity_signup` (
  `id`          bigint  NOT NULL AUTO_INCREMENT,
  `news_id`     bigint  NOT NULL,
  `user_id`     bigint  NOT NULL,
  `status`      tinyint NOT NULL DEFAULT 1,
  `checked_in`  tinyint NOT NULL DEFAULT 0,
  `checkin_time` datetime DEFAULT NULL,
  `create_time` datetime DEFAULT NULL,
  PRIMARY KEY (`id`),
  CONSTRAINT `uk_activity_signup` UNIQUE (`news_id`, `user_id`)
);
CREATE INDEX IF NOT EXISTS `idx_activity_signup_user` ON `activity_signup` (`user_id`, `status`);

-- 初始分类（可删）
INSERT INTO `team_category` (`name`, `order_num`)
SELECT * FROM (SELECT '体育竞技' AS n, 1 AS o
               UNION ALL SELECT '文艺爱好', 2
               UNION ALL SELECT '学术科技', 3
               UNION ALL SELECT '公益实践', 4
               UNION ALL SELECT '语言文化', 5) AS seed
WHERE NOT EXISTS (SELECT 1 FROM `team_category`);
