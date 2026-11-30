-- 初始管理员账号（方言中立：不存在才插入，可重复执行）
-- 默认密码 123456（明文），首次登录成功后后端会自动改写为 BCrypt 哈希。
-- 生产部署务必修改密码（或删除本行改由手工创建）。
INSERT INTO `sys_user` (`user_id`, `username`, `password`, `nick_name`, `sex`, `phone`, `status`, `is_admin`)
SELECT 1, 'admin', '123456', '系统管理员', '0', '', 1, 1
WHERE NOT EXISTS (SELECT 1 FROM `sys_user` WHERE `user_id` = 1);
