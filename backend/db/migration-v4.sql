-- v4：废除独立的“社团管理员”角色（role=1）
-- 存量 role=1 统一升级为社长（role=2）；此后社团管理员仅指社长(2)与指导教师(3)。
-- 幂等：首次执行后已无 role=1 记录，重复执行只更新 0 行。
-- 方言中立：H2(MySQL 模式) 与 MySQL 8 通用。
UPDATE member SET role = 2 WHERE role = 1;
