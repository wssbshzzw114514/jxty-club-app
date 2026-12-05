-- ============================================================
-- v1.10.1：修复历史遗留数据造成的「同一学生两行 / 搜不到人」
--
-- 背景：
--   1) v1.10 之前种子学期是 2025-2026-1，v8 每次启动把存量学期改成年级；
--      但 seed-roster.sql 判重仍按 2025-2026-1，于是每次启动又插回一份旧学期行，
--      同班同名在「24级」和「2025-2026-1」各存一份，管理员搜到两条。
--   2) v1.10.0 的分段解析 Bug 把整份多年级表读成「26级 + 第一个班」，
--      产生 2566 行班级错配的垃圾（如 23多媒体制作1班 1171 人）。
--
-- v1.10.1 起种子直接写年级并按年级判重、解析器按表头分段，不再新增；
-- 本脚本清理存量。全部语句幂等，可重复执行。
-- 顺序：放在 migration-v8.sql 之后。
-- ============================================================

-- 1) 删除 v1.10.0 误导入的错配行：学期是年级标签，但与班级名前两位不一致。
--    这类行只可能由「整份文件按第一个表头解析」产生；保留会继续污染搜索。
DELETE FROM `student_roster`
WHERE `semester` LIKE '%级'
  AND `class_name` IS NOT NULL
  AND LENGTH(`class_name`) >= 4
  AND SUBSTRING(`class_name`, 1, 2) BETWEEN '15' AND '35'
  AND `semester` <> CONCAT(SUBSTRING(`class_name`, 1, 2), '级');

-- 2) 旧学期行（2025-2026-1 等）：若同班同名在年级下已存在，删旧行（保留年级行）。
DELETE FROM `student_roster`
WHERE `semester` LIKE '%-%-%'
  AND `id` IN (
    SELECT l.`id`
    FROM `student_roster` l
    JOIN `student_roster` g
      ON g.`semester` = CONCAT(SUBSTRING(l.`class_name`, 1, 2), '级')
     AND g.`class_name` = l.`class_name`
     AND g.`real_name` = l.`real_name`
    WHERE l.`semester` LIKE '%-%-%'
  );

-- 3) 剩余旧学期行按班级名前两位改成对应年级。
UPDATE `student_roster`
SET `semester` = CONCAT(SUBSTRING(`class_name`, 1, 2), '级')
WHERE `semester` LIKE '%-%-%'
  AND `class_name` IS NOT NULL
  AND LENGTH(`class_name`) >= 4
  AND SUBSTRING(`class_name`, 1, 2) BETWEEN '15' AND '35';

-- 4) 班级名单按最终花名册补齐
INSERT INTO `school_class` (`grade`, `name`, `sort`, `status`, `create_time`)
SELECT r.grade, r.name, 0, 1, CURRENT_TIMESTAMP
FROM (SELECT DISTINCT `semester` AS grade, `class_name` AS name
      FROM `student_roster`
      WHERE `class_name` IS NOT NULL AND `class_name` <> '') r
WHERE NOT EXISTS (SELECT 1 FROM `school_class` c
                  WHERE c.`grade` = r.grade AND c.`name` = r.name);
