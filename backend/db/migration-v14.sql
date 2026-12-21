-- ============================================================
-- v2.1：操作日志增强（便于故障排查）
--
-- 在原有「谁在什么时候调了哪个写接口」基础上补充：
--   action        控制器.方法（如 UserController.login），定位具体操作
--   biz_code      业务返回码（ResultVo.code，200=成功；401/403/500 等为失败）
--   result_msg    返回给用户的提示（失败原因）
--   error_detail  未处理异常的类型与消息（堆栈在服务端日志文件中）
--   client_info   客户端版本/平台（请求头 X-Client-Info）
--   query_string  查询参数（密码/令牌/身份证等敏感键已脱敏）
--
-- 失败读请求（状态码>=400 或 biz_code<>200）也会落一条记录；
-- 成功读请求仍不记录，避免刷爆表。
-- 幂等：ADD COLUMN 依赖 schema.sql 新建时已含列 + spring.sql.init 忽略重复列错误。
-- ============================================================

ALTER TABLE `audit_log` ADD COLUMN `action` varchar(100) DEFAULT NULL;
ALTER TABLE `audit_log` ADD COLUMN `biz_code` int DEFAULT NULL;
ALTER TABLE `audit_log` ADD COLUMN `result_msg` varchar(255) DEFAULT NULL;
ALTER TABLE `audit_log` ADD COLUMN `error_detail` varchar(500) DEFAULT NULL;
ALTER TABLE `audit_log` ADD COLUMN `client_info` varchar(100) DEFAULT NULL;
ALTER TABLE `audit_log` ADD COLUMN `query_string` varchar(300) DEFAULT NULL;

CREATE INDEX IF NOT EXISTS `idx_audit_biz_code` ON `audit_log` (`biz_code`);
