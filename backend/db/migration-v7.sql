-- v7：花名册支持「学号」，提升不同格式花名册的导入匹配能力
-- ---------------------------------------------------------------------------
-- 背景（v1.9.0）：
--   老师们手上的花名册格式五花八门（学号/学籍号/考号、行政班、联系电话…），
--   其中「学号」往往是最可靠的唯一标识：同名同班的学生、手机号缺失的学生，
--   只有靠学号才能稳定识别。这里给 student_roster 增加可空的 student_no 列：
--     * 导入时优先按「学期 + 学号」判重/更新，其次手机号，最后班级 + 姓名；
--     * 为空表示该生没有学号信息，判重自动回落到手机号 / 班级 + 姓名。
-- 约束：仅新增可空列与索引，语句幂等；重复执行由 continue-on-error 跳过。
-- 方言中立：H2(MySQL 模式) 与 MySQL 8 通用。
-- ---------------------------------------------------------------------------

ALTER TABLE `student_roster` ADD COLUMN `student_no` varchar(50) DEFAULT NULL;

CREATE INDEX IF NOT EXISTS `idx_roster_student_no` ON `student_roster` (`student_no`);
CREATE INDEX IF NOT EXISTS `idx_roster_semester_student_no` ON `student_roster` (`semester`, `student_no`);
