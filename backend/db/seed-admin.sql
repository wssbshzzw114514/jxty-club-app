-- 初始管理员账号（方言中立：不存在才插入，可重复执行）
-- 默认密码 123456（明文），首次登录成功后后端会自动改写为 BCrypt 哈希。
-- 生产部署务必修改密码（或删除本行改由手工创建）。
INSERT INTO `sys_user` (`user_id`, `username`, `password`, `nick_name`, `sex`, `phone`, `status`, `is_admin`)
SELECT 1, 'admin', '123456', '系统管理员', '0', '', 1, 1
WHERE NOT EXISTS (SELECT 1 FROM `sys_user` WHERE `user_id` = 1);

-- v1.2：默认 admin 账号固定为超级管理员（幂等，可重复执行；本文件在 migration-v2.sql 之后执行）
UPDATE `sys_user` SET `is_super` = 1, `permissions` = '*' WHERE `username` = 'admin';
-- v1.2：admin 的 user_kind 归一为 2（管理员）。migration-v1 的回填在 seed 插入之前执行，
-- 新建库时 admin 会落在默认值 0，这里幂等补齐，保证 /api/user/info 等直接读库的接口返回一致。
UPDATE `sys_user` SET `user_kind` = 2 WHERE `username` = 'admin' AND (`user_kind` IS NULL OR `user_kind` <> 2);
