-- ============================================================
-- v1.11.1：毕业学生归档（真实入库，可从归档页随时调取）
--
-- 毕业清除不是简单删行：管理人员 later 还要能查回「这个学生原来在哪个班、
-- 加入过哪些社团、什么时候被清的」。所以先把花名册整行 + 社团身份快照
-- 写入 graduated_archive，再走 RosterCascadeService 清花名册/账号/成员/签到。
--
-- 幂等：CREATE TABLE IF NOT EXISTS；唯一键防止同一花名册学生重复归档。
-- 方言中立：MySQL 8 与 H2(MySQL 模式) 均可直接执行。
-- ============================================================

CREATE TABLE IF NOT EXISTS `graduated_archive` (
  `id`              bigint       NOT NULL AUTO_INCREMENT,
  `roster_id`       bigint       NOT NULL,
  `semester`        varchar(20)  DEFAULT NULL,
  `class_name`      varchar(100) DEFAULT NULL,
  `student_no`      varchar(50)  DEFAULT NULL,
  `real_name`       varchar(50)  NOT NULL,
  `gender`          varchar(10)  DEFAULT NULL,
  `phone`           varchar(20)  DEFAULT NULL,
  `id_card_hash`    varchar(64)  NOT NULL,
  `original_status` int          DEFAULT 1,
  `team_ids`        varchar(500) DEFAULT NULL,
  `team_roles`      varchar(500) DEFAULT NULL,
  `team_names`      varchar(1000) DEFAULT NULL,
  `reason`          varchar(200) DEFAULT NULL,
  `archived_at`     datetime     DEFAULT NULL,
  `archived_by`     bigint       DEFAULT NULL,
  `archived_by_name` varchar(50) DEFAULT NULL,
  PRIMARY KEY (`id`),
  CONSTRAINT `uk_graduated_archive_roster` UNIQUE (`roster_id`)
);
CREATE INDEX IF NOT EXISTS `idx_graduated_archive_name` ON `graduated_archive` (`real_name`);
CREATE INDEX IF NOT EXISTS `idx_graduated_archive_class` ON `graduated_archive` (`class_name`);
CREATE INDEX IF NOT EXISTS `idx_graduated_archive_time` ON `graduated_archive` (`archived_at`);
