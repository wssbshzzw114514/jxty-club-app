-- v5：学生花名册支持完整信息维护（性别 / 更新时间）
-- ---------------------------------------------------------------------------
-- 背景（v1.6.0）：服务端内置工作台需要像客户端一样对花名册做增删改查，
--   并在列表中展示性别、区分“资料最后修改时间”。
-- 约束：仅新增可空列，全部语句幂等；重复执行由 spring.sql.init.continue-on-error 跳过。
-- 方言中立：H2(MySQL 模式) 与 MySQL 8 通用。
-- ---------------------------------------------------------------------------

-- 性别：男 / 女（允许为空，兼容存量与只有姓名的历史名单）
ALTER TABLE `student_roster` ADD COLUMN `gender` varchar(10) DEFAULT NULL;

-- 最后修改时间（后台编辑、启停、导入都会写入；存量行保持 NULL）
ALTER TABLE `student_roster` ADD COLUMN `update_time` datetime DEFAULT NULL;

CREATE INDEX IF NOT EXISTS `idx_roster_status` ON `student_roster` (`status`);

-- 建社申请补充“申请人姓名/联系电话/所属班级”，后台审批时可直接看到是谁申请的
ALTER TABLE `team_apply` ADD COLUMN `applicant_name` varchar(50) DEFAULT NULL;
ALTER TABLE `team_apply` ADD COLUMN `applicant_phone` varchar(20) DEFAULT NULL;
ALTER TABLE `team_apply` ADD COLUMN `applicant_class` varchar(100) DEFAULT NULL;

-- 社团补充“负责人/活动地点/成立时间”，后台社团档案更完整
ALTER TABLE `team` ADD COLUMN `leader` varchar(50) DEFAULT NULL;
ALTER TABLE `team` ADD COLUMN `location` varchar(100) DEFAULT NULL;
ALTER TABLE `team` ADD COLUMN `found_date` datetime DEFAULT NULL;
