-- v1.2 管理员子账号与细粒度权限（方言中立版：MySQL 8 与 H2(MySQL 模式) 均可直接执行）
-- ---------------------------------------------------------------------------
-- 覆盖契约《v1.2-管理员权限契约》§1：
--   sys_user.is_super      1-超级管理员（默认 admin，不可删除/禁用/降权）
--   sys_user.permissions   逗号分隔的权限 key，超管可为 *（或按 is_super 判定）
--   sys_user.create_time   建号时间，供管理端列表展示（存量行保持 NULL）
-- 约束：仅用 ALTER TABLE ADD COLUMN / UPDATE，全部语句幂等或可重复执行
--   （ALTER 重复执行会报错，由 spring.sql.init.continue-on-error 跳过）。
-- 本文件在 application.yml 的 schema-locations 中紧随 migration-v1.sql 执行。
-- ---------------------------------------------------------------------------

-- 超级管理员标记
ALTER TABLE `sys_user` ADD COLUMN `is_super` int DEFAULT 0;
-- 模块权限集合（逗号分隔）
ALTER TABLE `sys_user` ADD COLUMN `permissions` varchar(500) DEFAULT NULL;
-- 建号时间（管理端列表展示用）
ALTER TABLE `sys_user` ADD COLUMN `create_time` datetime DEFAULT NULL;

-- 存量兼容 1：admin 账号固定为超级管理员（幂等，可重复执行）
UPDATE `sys_user` SET `is_super` = 1 WHERE `username` = 'admin';

-- 存量兼容 2：v1 的普通管理员没有权限概念，按全模块授权回填，避免升级后立刻被拦。
-- 只在 permissions 仍为 NULL（从未分配过）时回填，超管改过的权限不会被覆盖。
UPDATE `sys_user`
SET `permissions` = 'roster,roster.import,teacher,team,attendance,report,report.export,config'
WHERE `is_admin` = 1
  AND `is_super` = 0
  AND `permissions` IS NULL;
