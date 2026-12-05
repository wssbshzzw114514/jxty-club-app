-- ============================================================
-- v1.10.2：账号命名空间 + 初始化标记
--
-- 1) 同名教师与管理员可共存
--    v1.10.1 及之前 sys_user.username 全局唯一，导致「教师 xiongruan」建好后
--    再建同名管理员直接报「用户名已存在」。教师与管理员本就不是同一套账号，
--    改为 (username, user_kind) 复合唯一：同名但身份不同互不影响。
--    user_kind：0-学生 1-教师 2-管理员（见 migration-v1.sql）
--
-- 2) 新增 db_meta 表
--    记录「种子数据是否已初始化」。seed-*.sql 只在首次建库执行一次，
--    之后管理员在「数据管理」里重置数据，重启服务端不会再被灌回来。
--    db_meta 不参与业务数据重置，保证标记不会丢。
--
-- 全部语句幂等，可重复执行。顺序：放在 migration-v9.sql 之后。
-- ============================================================

-- 1) 去掉旧的全局唯一约束，换成 (username, user_kind)
--    H2 支持 DROP CONSTRAINT IF EXISTS；MySQL 8 不支持 IF EXISTS，
--    失败会被 spring.sql.init.continue-on-error 忽略，需手工执行：
--    ALTER TABLE sys_user DROP INDEX uk_sys_user_username;
ALTER TABLE `sys_user` DROP CONSTRAINT IF EXISTS `uk_sys_user_username`;

CREATE UNIQUE INDEX IF NOT EXISTS `uk_sys_user_username_kind`
    ON `sys_user` (`username`, `user_kind`);

-- 2) 初始化标记表
CREATE TABLE IF NOT EXISTS `db_meta` (
  `meta_key`    varchar(64)  NOT NULL,
  `meta_value`  varchar(255) DEFAULT NULL,
  `update_time` datetime     DEFAULT NULL,
  PRIMARY KEY (`meta_key`)
);
