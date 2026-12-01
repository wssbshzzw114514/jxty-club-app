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
