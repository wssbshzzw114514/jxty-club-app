-- ============================================================
-- v1.10：花名册「学期」改为「年级」标签 + 班级名单（school_class）
--
-- 背景：学校实际按 23级 / 24级 / 25级 管理学生，不再区分上/下学期；
-- 班级由学校统一提供，管理员补录学生时只能从班级名单里选，不允许手输。
--
-- 幂等设计：全部 IF NOT EXISTS / WHERE NOT EXISTS，可重复执行。
-- ============================================================

CREATE TABLE IF NOT EXISTS `school_class` (
  `id`          bigint       NOT NULL AUTO_INCREMENT,
  `grade`       varchar(20)  NOT NULL,
  `name`        varchar(100) NOT NULL,
  `sort`        int          DEFAULT 0,
  `status`      int          DEFAULT 1,
  `create_time` datetime     DEFAULT NULL,
  PRIMARY KEY (`id`)
);

CREATE UNIQUE INDEX IF NOT EXISTS `uk_school_class` ON `school_class` (`grade`, `name`);

-- 存量学期 2025-2026-1 → 23级（按班级名前两位推断入学年份）
UPDATE `student_roster`
SET `semester` = CONCAT(SUBSTRING(`class_name`, 1, 2), '级')
WHERE `semester` LIKE '%-%-%'
  AND `class_name` IS NOT NULL
  AND LENGTH(`class_name`) >= 4
  AND SUBSTRING(`class_name`, 1, 2) BETWEEN '15' AND '35';

-- 用现有花名册补齐班级名单（每个年级下的班级各登记一条）
INSERT INTO `school_class` (`grade`, `name`, `sort`, `status`, `create_time`)
SELECT r.grade, r.name, 0, 1, CURRENT_TIMESTAMP
FROM (SELECT DISTINCT `semester` AS grade, `class_name` AS name
      FROM `student_roster`
      WHERE `class_name` IS NOT NULL AND `class_name` <> '') r
WHERE NOT EXISTS (SELECT 1 FROM `school_class` c
                  WHERE c.`grade` = r.grade AND c.`name` = r.name);

-- 社长联系方式：沿用 sys_user.phone；补充 member.role 索引便于社长板块查询
CREATE INDEX IF NOT EXISTS `idx_member_role` ON `member` (`role`, `status`);

-- v1.10：取消「系统配置 → 联系方式」整块（不再让学生直接联系超级管理员）
-- 学生联系指导教师 / 教师联系管理员由「教师管理」的手机号与社长板块里的联系方式承载。
DELETE FROM `sys_config` WHERE `cfg_key` IN ('admin.contact', 'admin.contactName');
