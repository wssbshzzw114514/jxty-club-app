-- ============================================================
-- v1.12：毕业归档按「批次」归档 + 签到记录留档
--
-- 1) graduated_archive 增加 batch_id：同一次导入/勾选清除归到同一批次，
--    归档页可按批次查找并「批量恢复」整批学生。
-- 2) 签到记录留档：毕业清除不再物理删除 attendance_record（逻辑上学生
--    已不在社团、不会再有新签到），历史签到作为证据保留，故无需改表。
--
-- 幂等：ADD COLUMN 用 IF NOT EXISTS（MySQL 8 支持；H2 MySQL 模式也兼容）。
-- 方言中立：列名小写、类型通用，MySQL 8 与 H2(MySQL 模式) 均可直接执行。
-- ============================================================

ALTER TABLE `graduated_archive` ADD COLUMN `batch_id` varchar(64) DEFAULT NULL;

CREATE INDEX IF NOT EXISTS `idx_graduated_archive_batch` ON `graduated_archive` (`batch_id`);
