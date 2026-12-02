-- 清理演示数据（正式上线前执行；方言中立）
-- MySQL: mysql -u root -p club < db/clear-demo.sql
-- H2: 直接删 backend/data/club.mv.db 让应用重建，或执行本文件
DELETE FROM `sys_config` WHERE `cfg_key` IN ('home.welcome','notice.marquee','carousel.1.title');
DELETE FROM `news` WHERE `id` = 1 AND `title` = '欢迎使用校园社团管理软件';
DELETE FROM `attendance_record` WHERE `session_id` IN (SELECT `id` FROM `attendance_session` WHERE `title` LIKE '演示%');
DELETE FROM `attendance_session` WHERE `title` LIKE '演示%';
DELETE FROM `leave_request` WHERE `user_id` IN (SELECT `user_id` FROM `sys_user` WHERE `username` LIKE 'stu_%');
DELETE FROM `member` WHERE `team_id` IN (1, 2) AND `user_id` IN (SELECT `user_id` FROM `sys_user` WHERE `username` LIKE 'stu_%');
DELETE FROM `team` WHERE `id` IN (1, 2);
DELETE FROM `student_roster` WHERE `semester` = '2026-2027-1';
DELETE FROM `sys_user` WHERE `username` = 'smoke_t1';

-- v1.5 扩充演示数据清理（与 seed-demo.sql 新增段对应，可重复执行）
-- 先清成员关系，再清社团与账号
DELETE FROM `member` WHERE `user_id` IN (2101, 2102, 2103, 2104, 1101, 1102, 1103, 1104, 1105, 1106, 1107);
DELETE FROM `member` WHERE `team_id` IN (11, 12, 13, 14, 15);
DELETE FROM `team` WHERE `id` IN (11, 12, 13, 14, 15);
DELETE FROM `sys_user` WHERE `username` IN ('ops_all', 'reader', 'club_ops', 'disabled_admin', 'teacher_wang', 'teacher_zhao', 'teacher_li', 'teacher_unbound');
DELETE FROM `student_roster` WHERE `semester` = '2026-2027-1' AND `real_name` IN ('刘洋', '周敏', '吴磊', '郑爽', '孙浩', '何静');
