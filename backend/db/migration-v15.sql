-- ============================================================
-- v2.1.1：学生详情显示当前身份证（脱敏，前 3 后 4）
--
-- 身份证号仍只存 SHA-256 哈希；id_card_mask 仅保存脱敏串（如 360***********1234），
-- 供管理员在学生详情查看当前证件号，不涉及明文存储。
-- 幂等：ADD COLUMN 重复执行由 spring.sql.init continue-on-error 忽略；
-- UPDATE 只补 id_card_mask 为空的老数据，不覆盖导入/补录/编辑时写入的新值。
-- ============================================================

ALTER TABLE `student_roster` ADD COLUMN `id_card_mask` varchar(32) DEFAULT NULL;

UPDATE `student_roster` SET `id_card_mask` = '360***********6112'
WHERE `semester` = '24级' AND `class_name` = '24化工工艺1班' AND `real_name` = '付骏珏' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********5328'
WHERE `semester` = '24级' AND `class_name` = '24化工工艺1班' AND `real_name` = '侯天悦' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********6855'
WHERE `semester` = '24级' AND `class_name` = '24化工工艺1班' AND `real_name` = '刘成龙' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********3636'
WHERE `semester` = '24级' AND `class_name` = '24化工工艺1班' AND `real_name` = '夏晨宇' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********682X'
WHERE `semester` = '24级' AND `class_name` = '24化工工艺1班' AND `real_name` = '张依依' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '361***********1727'
WHERE `semester` = '24级' AND `class_name` = '24化工工艺1班' AND `real_name` = '张子怡' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********6822'
WHERE `semester` = '24级' AND `class_name` = '24化工工艺1班' AND `real_name` = '张笑盈' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********7715'
WHERE `semester` = '24级' AND `class_name` = '24化工工艺1班' AND `real_name` = '张翊超' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********5331'
WHERE `semester` = '24级' AND `class_name` = '24化工工艺1班' AND `real_name` = '曾伟杰' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********6822'
WHERE `semester` = '24级' AND `class_name` = '24化工工艺1班' AND `real_name` = '曾妞妞' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '361***********4216'
WHERE `semester` = '24级' AND `class_name` = '24化工工艺1班' AND `real_name` = '李一帆' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '361***********2517'
WHERE `semester` = '24级' AND `class_name` = '24化工工艺1班' AND `real_name` = '李峻熙' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********1027'
WHERE `semester` = '24级' AND `class_name` = '24化工工艺1班' AND `real_name` = '李慧雨' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********6817'
WHERE `semester` = '24级' AND `class_name` = '24化工工艺1班' AND `real_name` = '李邱乐' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********4222'
WHERE `semester` = '24级' AND `class_name` = '24化工工艺1班' AND `real_name` = '杨雨烟' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********504X'
WHERE `semester` = '24级' AND `class_name` = '24化工工艺1班' AND `real_name` = '樊斯妍' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********4260'
WHERE `semester` = '24级' AND `class_name` = '24化工工艺1班' AND `real_name` = '毛依萍' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********3236'
WHERE `semester` = '24级' AND `class_name` = '24化工工艺1班' AND `real_name` = '江俊轩' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********1067'
WHERE `semester` = '24级' AND `class_name` = '24化工工艺1班' AND `real_name` = '江凌薇' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********1020'
WHERE `semester` = '24级' AND `class_name` = '24化工工艺1班' AND `real_name` = '江栎鑫' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '361***********4241'
WHERE `semester` = '24级' AND `class_name` = '24化工工艺1班' AND `real_name` = '江莹' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********4248'
WHERE `semester` = '24级' AND `class_name` = '24化工工艺1班' AND `real_name` = '汪夏星' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********4216'
WHERE `semester` = '24级' AND `class_name` = '24化工工艺1班' AND `real_name` = '汪文皓' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '361***********6324'
WHERE `semester` = '24级' AND `class_name` = '24化工工艺1班' AND `real_name` = '祝思琴' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '361***********3911'
WHERE `semester` = '24级' AND `class_name` = '24化工工艺1班' AND `real_name` = '胡金浩' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********2235'
WHERE `semester` = '24级' AND `class_name` = '24化工工艺1班' AND `real_name` = '詹国旗' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********5438'
WHERE `semester` = '24级' AND `class_name` = '24化工工艺1班' AND `real_name` = '许杰珑' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********5411'
WHERE `semester` = '24级' AND `class_name` = '24化工工艺1班' AND `real_name` = '许杰琅' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********6825'
WHERE `semester` = '24级' AND `class_name` = '24化工工艺1班' AND `real_name` = '车思涵' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********682X'
WHERE `semester` = '24级' AND `class_name` = '24化工工艺1班' AND `real_name` = '邹依萍' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********3347'
WHERE `semester` = '24级' AND `class_name` = '24化工工艺1班' AND `real_name` = '陈欣怡' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********6128'
WHERE `semester` = '24级' AND `class_name` = '24化工工艺1班' AND `real_name` = '陈馨琳' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********6521'
WHERE `semester` = '24级' AND `class_name` = '24多媒体1班' AND `real_name` = '冯紫嫣' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********4720'
WHERE `semester` = '24级' AND `class_name` = '24多媒体1班' AND `real_name` = '刘亚菲' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********7719'
WHERE `semester` = '24级' AND `class_name` = '24多媒体1班' AND `real_name` = '刘博文' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********4721'
WHERE `semester` = '24级' AND `class_name` = '24多媒体1班' AND `real_name` = '刘梦瑶' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********1016'
WHERE `semester` = '24级' AND `class_name` = '24多媒体1班' AND `real_name` = '吴宇轩' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '361***********3923'
WHERE `semester` = '24级' AND `class_name` = '24多媒体1班' AND `real_name` = '吴思愉' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********1331'
WHERE `semester` = '24级' AND `class_name` = '24多媒体1班' AND `real_name` = '吴鑫磊' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********3614'
WHERE `semester` = '24级' AND `class_name` = '24多媒体1班' AND `real_name` = '周智轩' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********3618'
WHERE `semester` = '24级' AND `class_name` = '24多媒体1班' AND `real_name` = '夏宇瑞' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********3636'
WHERE `semester` = '24级' AND `class_name` = '24多媒体1班' AND `real_name` = '夏泽滨' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********362X'
WHERE `semester` = '24级' AND `class_name` = '24多媒体1班' AND `real_name` = '夏茹梦' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********7749'
WHERE `semester` = '24级' AND `class_name` = '24多媒体1班' AND `real_name` = '姚雨辰' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********4249'
WHERE `semester` = '24级' AND `class_name` = '24多媒体1班' AND `real_name` = '朱雨蔓' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********0044'
WHERE `semester` = '24级' AND `class_name` = '24多媒体1班' AND `real_name` = '李梦涵' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********1028'
WHERE `semester` = '24级' AND `class_name` = '24多媒体1班' AND `real_name` = '李芸茜' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********4740'
WHERE `semester` = '24级' AND `class_name` = '24多媒体1班' AND `real_name` = '杨依童' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '361***********362X'
WHERE `semester` = '24级' AND `class_name` = '24多媒体1班' AND `real_name` = '杨茹艳' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********3622'
WHERE `semester` = '24级' AND `class_name` = '24多媒体1班' AND `real_name` = '毛嘉婧' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********6829'
WHERE `semester` = '24级' AND `class_name` = '24多媒体1班' AND `real_name` = '潘艳艳' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********1314'
WHERE `semester` = '24级' AND `class_name` = '24多媒体1班' AND `real_name` = '熊睿泽' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********1338'
WHERE `semester` = '24级' AND `class_name` = '24多媒体1班' AND `real_name` = '程志奇' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********6529'
WHERE `semester` = '24级' AND `class_name` = '24多媒体1班' AND `real_name` = '肖静怡' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********3649'
WHERE `semester` = '24级' AND `class_name` = '24多媒体1班' AND `real_name` = '胡欣怡' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********1724'
WHERE `semester` = '24级' AND `class_name` = '24多媒体1班' AND `real_name` = '赵祎' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********1346'
WHERE `semester` = '24级' AND `class_name` = '24多媒体1班' AND `real_name` = '邱璐萍' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********361X'
WHERE `semester` = '24级' AND `class_name` = '24多媒体1班' AND `real_name` = '郑智宣' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********6547'
WHERE `semester` = '24级' AND `class_name` = '24多媒体1班' AND `real_name` = '郑江颖' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********4234'
WHERE `semester` = '24级' AND `class_name` = '24多媒体1班' AND `real_name` = '陈昊华' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********2670'
WHERE `semester` = '24级' AND `class_name` = '24多媒体1班' AND `real_name` = '项雨亮' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********4236'
WHERE `semester` = '24级' AND `class_name` = '24多媒体1班' AND `real_name` = '黄攀' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '361***********4227'
WHERE `semester` = '24级' AND `class_name` = '24多媒体1班' AND `real_name` = '龚语晨' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********1727'
WHERE `semester` = '24级' AND `class_name` = '24多媒体2班' AND `real_name` = '万紫琴' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********4726'
WHERE `semester` = '24级' AND `class_name` = '24多媒体2班' AND `real_name` = '乐子芊' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********0718'
WHERE `semester` = '24级' AND `class_name` = '24多媒体2班' AND `real_name` = '俞镥楷' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********4722'
WHERE `semester` = '24级' AND `class_name` = '24多媒体2班' AND `real_name` = '刘雨青' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********5338'
WHERE `semester` = '24级' AND `class_name` = '24多媒体2班' AND `real_name` = '吴志邦' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********4216'
WHERE `semester` = '24级' AND `class_name` = '24多媒体2班' AND `real_name` = '周佳宝' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********4256'
WHERE `semester` = '24级' AND `class_name` = '24多媒体2班' AND `real_name` = '周志杰' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********571X'
WHERE `semester` = '24级' AND `class_name` = '24多媒体2班' AND `real_name` = '周海波' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********4305'
WHERE `semester` = '24级' AND `class_name` = '24多媒体2班' AND `real_name` = '喻晨欣' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********4233'
WHERE `semester` = '24级' AND `class_name` = '24多媒体2班' AND `real_name` = '姚紫瑞' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********106X'
WHERE `semester` = '24级' AND `class_name` = '24多媒体2班' AND `real_name` = '张佳怡' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********1747'
WHERE `semester` = '24级' AND `class_name` = '24多媒体2班' AND `real_name` = '张佳敏' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********6818'
WHERE `semester` = '24级' AND `class_name` = '24多媒体2班' AND `real_name` = '张俊宇' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '361***********0352'
WHERE `semester` = '24级' AND `class_name` = '24多媒体2班' AND `real_name` = '张子琦' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********4261'
WHERE `semester` = '24级' AND `class_name` = '24多媒体2班' AND `real_name` = '张紫涵' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '361***********0012'
WHERE `semester` = '24级' AND `class_name` = '24多媒体2班' AND `real_name` = '徐振博' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********5011'
WHERE `semester` = '24级' AND `class_name` = '24多媒体2班' AND `real_name` = '徐梓彬' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********2610'
WHERE `semester` = '24级' AND `class_name` = '24多媒体2班' AND `real_name` = '徐诗咏' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********3623'
WHERE `semester` = '24级' AND `class_name` = '24多媒体2班' AND `real_name` = '揭欣怡' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********5025'
WHERE `semester` = '24级' AND `class_name` = '24多媒体2班' AND `real_name` = '李伊裴' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********6829'
WHERE `semester` = '24级' AND `class_name` = '24多媒体2班' AND `real_name` = '杨紫涵' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********3212'
WHERE `semester` = '24级' AND `class_name` = '24多媒体2班' AND `real_name` = '江浩天' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********3241'
WHERE `semester` = '24级' AND `class_name` = '24多媒体2班' AND `real_name` = '江绍晨' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '361***********2115'
WHERE `semester` = '24级' AND `class_name` = '24多媒体2班' AND `real_name` = '汪恩伦' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********4229'
WHERE `semester` = '24级' AND `class_name` = '24多媒体2班' AND `real_name` = '汪梦娜' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********4725'
WHERE `semester` = '24级' AND `class_name` = '24多媒体2班' AND `real_name` = '涂佳露' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********1322'
WHERE `semester` = '24级' AND `class_name` = '24多媒体2班' AND `real_name` = '程玲霞' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********4734'
WHERE `semester` = '24级' AND `class_name` = '24多媒体2班' AND `real_name` = '符建雄' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '361***********1825'
WHERE `semester` = '24级' AND `class_name` = '24多媒体2班' AND `real_name` = '陈恩惠' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********4543'
WHERE `semester` = '24级' AND `class_name` = '24多媒体2班' AND `real_name` = '陈馨怡' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********4266'
WHERE `semester` = '24级' AND `class_name` = '24多媒体2班' AND `real_name` = '高子悦' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********5328'
WHERE `semester` = '24级' AND `class_name` = '24多媒体2班' AND `real_name` = '黎思露' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********1331'
WHERE `semester` = '24级' AND `class_name` = '24多媒体3班' AND `real_name` = '丁闵' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********5341'
WHERE `semester` = '24级' AND `class_name` = '24多媒体3班' AND `real_name` = '冯丽玲' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********2516'
WHERE `semester` = '24级' AND `class_name` = '24多媒体3班' AND `real_name` = '占勋灿' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********3623'
WHERE `semester` = '24级' AND `class_name` = '24多媒体3班' AND `real_name` = '叶子凡' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********681X'
WHERE `semester` = '24级' AND `class_name` = '24多媒体3班' AND `real_name` = '吕宇尊' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********3229'
WHERE `semester` = '24级' AND `class_name` = '24多媒体3班' AND `real_name` = '吴梦娜' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********1037'
WHERE `semester` = '24级' AND `class_name` = '24多媒体3班' AND `real_name` = '吴逸成' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********1018'
WHERE `semester` = '24级' AND `class_name` = '24多媒体3班' AND `real_name` = '李子豪' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********6568'
WHERE `semester` = '24级' AND `class_name` = '24多媒体3班' AND `real_name` = '杨媛媛' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********1327'
WHERE `semester` = '24级' AND `class_name` = '24多媒体3班' AND `real_name` = '段澄鑫' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '361***********0016'
WHERE `semester` = '24级' AND `class_name` = '24多媒体3班' AND `real_name` = '江伟哲' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********572X'
WHERE `semester` = '24级' AND `class_name` = '24多媒体3班' AND `real_name` = '江佩芝' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********322X'
WHERE `semester` = '24级' AND `class_name` = '24多媒体3班' AND `real_name` = '江梦娜' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********3210'
WHERE `semester` = '24级' AND `class_name` = '24多媒体3班' AND `real_name` = '江起' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********3213'
WHERE `semester` = '24级' AND `class_name` = '24多媒体3班' AND `real_name` = '洪子阳' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********3227'
WHERE `semester` = '24级' AND `class_name` = '24多媒体3班' AND `real_name` = '洪晶怡' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********6817'
WHERE `semester` = '24级' AND `class_name` = '24多媒体3班' AND `real_name` = '熊佳豪' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '361***********0018'
WHERE `semester` = '24级' AND `class_name` = '24多媒体3班' AND `real_name` = '王博诚' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '361***********0919'
WHERE `semester` = '24级' AND `class_name` = '24多媒体3班' AND `real_name` = '王林炎' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********0515'
WHERE `semester` = '24级' AND `class_name` = '24多媒体3班' AND `real_name` = '王祺源' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********6518'
WHERE `semester` = '24级' AND `class_name` = '24多媒体3班' AND `real_name` = '程康吉' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********9322'
WHERE `semester` = '24级' AND `class_name` = '24多媒体3班' AND `real_name` = '程熙宁' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********6835'
WHERE `semester` = '24级' AND `class_name` = '24多媒体3班' AND `real_name` = '范思杰' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********1321'
WHERE `semester` = '24级' AND `class_name` = '24多媒体3班' AND `real_name` = '邵佳馨' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********6840'
WHERE `semester` = '24级' AND `class_name` = '24多媒体3班' AND `real_name` = '郭梦菡' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********5766'
WHERE `semester` = '24级' AND `class_name` = '24多媒体3班' AND `real_name` = '钱雅希' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********5028'
WHERE `semester` = '24级' AND `class_name` = '24多媒体3班' AND `real_name` = '钱静舒' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********3239'
WHERE `semester` = '24级' AND `class_name` = '24多媒体3班' AND `real_name` = '闻锦浩' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********5323'
WHERE `semester` = '24级' AND `class_name` = '24多媒体3班' AND `real_name` = '陈丽玲' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '500***********4101'
WHERE `semester` = '24级' AND `class_name` = '24多媒体3班' AND `real_name` = '陈露婷' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********6135'
WHERE `semester` = '24级' AND `class_name` = '24多媒体3班' AND `real_name` = '项高飞' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********101X'
WHERE `semester` = '24级' AND `class_name` = '24多媒体制作4班' AND `real_name` = '何奥亿' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********0022'
WHERE `semester` = '24级' AND `class_name` = '24多媒体制作4班' AND `real_name` = '何柏漩' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********5022'
WHERE `semester` = '24级' AND `class_name` = '24多媒体制作4班' AND `real_name` = '余圆霞' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********5014'
WHERE `semester` = '24级' AND `class_name` = '24多媒体制作4班' AND `real_name` = '刘层磊' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '361***********1868'
WHERE `semester` = '24级' AND `class_name` = '24多媒体制作4班' AND `real_name` = '刘星怡' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********1018'
WHERE `semester` = '24级' AND `class_name` = '24多媒体制作4班' AND `real_name` = '叶天宇' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********3221'
WHERE `semester` = '24级' AND `class_name` = '24多媒体制作4班' AND `real_name` = '叶婉晴' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********3242'
WHERE `semester` = '24级' AND `class_name` = '24多媒体制作4班' AND `real_name` = '叶彦玉' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********362X'
WHERE `semester` = '24级' AND `class_name` = '24多媒体制作4班' AND `real_name` = '吴思甜' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********704X'
WHERE `semester` = '24级' AND `class_name` = '24多媒体制作4班' AND `real_name` = '吴梦玲' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********4726'
WHERE `semester` = '24级' AND `class_name` = '24多媒体制作4班' AND `real_name` = '吴芷琳' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********1330'
WHERE `semester` = '24级' AND `class_name` = '24多媒体制作4班' AND `real_name` = '周辰祥' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********0825'
WHERE `semester` = '24级' AND `class_name` = '24多媒体制作4班' AND `real_name` = '唐子欣' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********0833'
WHERE `semester` = '24级' AND `class_name` = '24多媒体制作4班' AND `real_name` = '张文杰' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '361***********2227'
WHERE `semester` = '24级' AND `class_name` = '24多媒体制作4班' AND `real_name` = '曹紫娴' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********2528'
WHERE `semester` = '24级' AND `class_name` = '24多媒体制作4班' AND `real_name` = '朱紫芯' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********4746'
WHERE `semester` = '24级' AND `class_name` = '24多媒体制作4班' AND `real_name` = '杨倍怡' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********0026'
WHERE `semester` = '24级' AND `class_name` = '24多媒体制作4班' AND `real_name` = '林巧巧' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********1749'
WHERE `semester` = '24级' AND `class_name` = '24多媒体制作4班' AND `real_name` = '毕雨晨' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********1013'
WHERE `semester` = '24级' AND `class_name` = '24多媒体制作4班' AND `real_name` = '江弘仪' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********4245'
WHERE `semester` = '24级' AND `class_name` = '24多媒体制作4班' AND `real_name` = '潘雨亭' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********4261'
WHERE `semester` = '24级' AND `class_name` = '24多媒体制作4班' AND `real_name` = '熊佳怡' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********361X'
WHERE `semester` = '24级' AND `class_name` = '24多媒体制作4班' AND `real_name` = '王云皓' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '361***********3052'
WHERE `semester` = '24级' AND `class_name` = '24多媒体制作4班' AND `real_name` = '章铭友' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********1047'
WHERE `semester` = '24级' AND `class_name` = '24多媒体制作4班' AND `real_name` = '童欣怡' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********3236'
WHERE `semester` = '24级' AND `class_name` = '24多媒体制作4班' AND `real_name` = '翁家胜' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********3224'
WHERE `semester` = '24级' AND `class_name` = '24多媒体制作4班' AND `real_name` = '翁晓婷' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********0522'
WHERE `semester` = '24级' AND `class_name` = '24多媒体制作4班' AND `real_name` = '胡思琦' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********0049'
WHERE `semester` = '24级' AND `class_name` = '24多媒体制作4班' AND `real_name` = '邓凌菲' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********422X'
WHERE `semester` = '24级' AND `class_name` = '24多媒体制作4班' AND `real_name` = '邓璐艺' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********3220'
WHERE `semester` = '24级' AND `class_name` = '24多媒体制作4班' AND `real_name` = '邱智怡' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********1349'
WHERE `semester` = '24级' AND `class_name` = '24多媒体制作4班' AND `real_name` = '钱可芸' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********1046'
WHERE `semester` = '24级' AND `class_name` = '24多媒体制作4班' AND `real_name` = '阮紫嫣' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********4212'
WHERE `semester` = '24级' AND `class_name` = '24多媒体制作4班' AND `real_name` = '陈子贤' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********0815'
WHERE `semester` = '24级' AND `class_name` = '24多媒体制作4班' AND `real_name` = '陈恩科' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********3227'
WHERE `semester` = '24级' AND `class_name` = '24多媒体制作4班' AND `real_name` = '陈斯婷' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********2658'
WHERE `semester` = '24级' AND `class_name` = '24多媒体制作4班' AND `real_name` = '黄磊' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********6820'
WHERE `semester` = '24级' AND `class_name` = '24多媒体制作5班' AND `real_name` = '兰甜甜' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********6119'
WHERE `semester` = '24级' AND `class_name` = '24多媒体制作5班' AND `real_name` = '刘文卓' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********1345'
WHERE `semester` = '24级' AND `class_name` = '24多媒体制作5班' AND `real_name` = '吕佳欣' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********685X'
WHERE `semester` = '24级' AND `class_name` = '24多媒体制作5班' AND `real_name` = '吴新超' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********132X'
WHERE `semester` = '24级' AND `class_name` = '24多媒体制作5班' AND `real_name` = '吴欣妍' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********0726'
WHERE `semester` = '24级' AND `class_name` = '24多媒体制作5班' AND `real_name` = '周培芝' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********4212'
WHERE `semester` = '24级' AND `class_name` = '24多媒体制作5班' AND `real_name` = '周振文' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********681X'
WHERE `semester` = '24级' AND `class_name` = '24多媒体制作5班' AND `real_name` = '曾佳朋' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********4211'
WHERE `semester` = '24级' AND `class_name` = '24多媒体制作5班' AND `real_name` = '曾思楠' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********4235'
WHERE `semester` = '24级' AND `class_name` = '24多媒体制作5班' AND `real_name` = '朱伟沦' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********4212'
WHERE `semester` = '24级' AND `class_name` = '24多媒体制作5班' AND `real_name` = '李浩琦' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********106X'
WHERE `semester` = '24级' AND `class_name` = '24多媒体制作5班' AND `real_name` = '杨慧贤' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********1754'
WHERE `semester` = '24级' AND `class_name` = '24多媒体制作5班' AND `real_name` = '汪俊良' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********6521'
WHERE `semester` = '24级' AND `class_name` = '24多媒体制作5班' AND `real_name` = '汪文慧' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '361***********4612'
WHERE `semester` = '24级' AND `class_name` = '24多媒体制作5班' AND `real_name` = '汪钦杰' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********6849'
WHERE `semester` = '24级' AND `class_name` = '24多媒体制作5班' AND `real_name` = '潘思敏' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********6518'
WHERE `semester` = '24级' AND `class_name` = '24多媒体制作5班' AND `real_name` = '肖佳怡' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********4744'
WHERE `semester` = '24级' AND `class_name` = '24多媒体制作5班' AND `real_name` = '胡嘉怡' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '410***********0359'
WHERE `semester` = '24级' AND `class_name` = '24多媒体制作5班' AND `real_name` = '董润泽' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********0815'
WHERE `semester` = '24级' AND `class_name` = '24多媒体制作5班' AND `real_name` = '蒲靖轩' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********1322'
WHERE `semester` = '24级' AND `class_name` = '24多媒体制作5班' AND `real_name` = '裴春花' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********0742'
WHERE `semester` = '24级' AND `class_name` = '24多媒体制作5班' AND `real_name` = '谢佩娜' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********1311'
WHERE `semester` = '24级' AND `class_name` = '24多媒体制作5班' AND `real_name` = '邓子引' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********1344'
WHERE `semester` = '24级' AND `class_name` = '24多媒体制作5班' AND `real_name` = '邵莉婷' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********3611'
WHERE `semester` = '24级' AND `class_name` = '24多媒体制作5班' AND `real_name` = '陈子祥' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********504X'
WHERE `semester` = '24级' AND `class_name` = '24多媒体制作5班' AND `real_name` = '黄妃艳' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********1019'
WHERE `semester` = '24级' AND `class_name` = '24工业机器人1班' AND `real_name` = '丁俊杰' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********301X'
WHERE `semester` = '24级' AND `class_name` = '24工业机器人1班' AND `real_name` = '任世杰' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********6815'
WHERE `semester` = '24级' AND `class_name` = '24工业机器人1班' AND `real_name` = '兰晨浩' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********9014'
WHERE `semester` = '24级' AND `class_name` = '24工业机器人1班' AND `real_name` = '刘亦' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********2235'
WHERE `semester` = '24级' AND `class_name` = '24工业机器人1班' AND `real_name` = '刘凯峰' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********611X'
WHERE `semester` = '24级' AND `class_name` = '24工业机器人1班' AND `real_name` = '吴世杰' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********5012'
WHERE `semester` = '24级' AND `class_name` = '24工业机器人1班' AND `real_name` = '周佳明' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********1018'
WHERE `semester` = '24级' AND `class_name` = '24工业机器人1班' AND `real_name` = '周嘉诚' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********3611'
WHERE `semester` = '24级' AND `class_name` = '24工业机器人1班' AND `real_name` = '夏子伟' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********7717'
WHERE `semester` = '24级' AND `class_name` = '24工业机器人1班' AND `real_name` = '姚乐' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********4718'
WHERE `semester` = '24级' AND `class_name` = '24工业机器人1班' AND `real_name` = '张子昌' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********6131'
WHERE `semester` = '24级' AND `class_name` = '24工业机器人1班' AND `real_name` = '张智航' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********6112'
WHERE `semester` = '24级' AND `class_name` = '24工业机器人1班' AND `real_name` = '揭功进' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********0036'
WHERE `semester` = '24级' AND `class_name` = '24工业机器人1班' AND `real_name` = '朱子雄' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********4278'
WHERE `semester` = '24级' AND `class_name` = '24工业机器人1班' AND `real_name` = '朱统勋' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********5012'
WHERE `semester` = '24级' AND `class_name` = '24工业机器人1班' AND `real_name` = '李奥龙' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********1014'
WHERE `semester` = '24级' AND `class_name` = '24工业机器人1班' AND `real_name` = '李建豪' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********4717'
WHERE `semester` = '24级' AND `class_name` = '24工业机器人1班' AND `real_name` = '杨亚军' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********4711'
WHERE `semester` = '24级' AND `class_name` = '24工业机器人1班' AND `real_name` = '杨诗浩' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********1710'
WHERE `semester` = '24级' AND `class_name` = '24工业机器人1班' AND `real_name` = '毕文杰' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********3235'
WHERE `semester` = '24级' AND `class_name` = '24工业机器人1班' AND `real_name` = '江天昊' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********7733'
WHERE `semester` = '24级' AND `class_name` = '24工业机器人1班' AND `real_name` = '江海良' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********4718'
WHERE `semester` = '24级' AND `class_name` = '24工业机器人1班' AND `real_name` = '涂鑫程' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********6516'
WHERE `semester` = '24级' AND `class_name` = '24工业机器人1班' AND `real_name` = '潘亚博' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********6531'
WHERE `semester` = '24级' AND `class_name` = '24工业机器人1班' AND `real_name` = '潘咏琪' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********0011'
WHERE `semester` = '24级' AND `class_name` = '24工业机器人1班' AND `real_name` = '王思博' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********6817'
WHERE `semester` = '24级' AND `class_name` = '24工业机器人1班' AND `real_name` = '王贵添' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********6517'
WHERE `semester` = '24级' AND `class_name` = '24工业机器人1班' AND `real_name` = '罗宇轩' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********6511'
WHERE `semester` = '24级' AND `class_name` = '24工业机器人1班' AND `real_name` = '许有佳' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********3218'
WHERE `semester` = '24级' AND `class_name` = '24工业机器人1班' AND `real_name` = '闻少诗' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********7710'
WHERE `semester` = '24级' AND `class_name` = '24工业机器人1班' AND `real_name` = '陆燚' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********5719'
WHERE `semester` = '24级' AND `class_name` = '24工业机器人1班' AND `real_name` = '陈佳豪' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********3232'
WHERE `semester` = '24级' AND `class_name` = '24工业机器人1班' AND `real_name` = '陈琦阳' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********0016'
WHERE `semester` = '24级' AND `class_name` = '24工业机器人1班' AND `real_name` = '鲁煜祺' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********4271'
WHERE `semester` = '24级' AND `class_name` = '24工业机器人1班' AND `real_name` = '黄勇芝' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********683X'
WHERE `semester` = '24级' AND `class_name` = '24工业机器人1班' AND `real_name` = '黄子洋' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********6834'
WHERE `semester` = '24级' AND `class_name` = '24工业机器人1班' AND `real_name` = '黄长江' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********0019'
WHERE `semester` = '24级' AND `class_name` = '24工业机器人2班' AND `real_name` = '付泽文' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********6810'
WHERE `semester` = '24级' AND `class_name` = '24工业机器人2班' AND `real_name` = '兰跃鹏' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********6118'
WHERE `semester` = '24级' AND `class_name` = '24工业机器人2班' AND `real_name` = '刘鑫奥' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '361***********031X'
WHERE `semester` = '24级' AND `class_name` = '24工业机器人2班' AND `real_name` = '劳一心' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********1312'
WHERE `semester` = '24级' AND `class_name` = '24工业机器人2班' AND `real_name` = '叶泽雄' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********1031'
WHERE `semester` = '24级' AND `class_name` = '24工业机器人2班' AND `real_name` = '叶灵艺' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********5334'
WHERE `semester` = '24级' AND `class_name` = '24工业机器人2班' AND `real_name` = '叶运康' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********1313'
WHERE `semester` = '24级' AND `class_name` = '24工业机器人2班' AND `real_name` = '吕帅康' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********0913'
WHERE `semester` = '24级' AND `class_name` = '24工业机器人2班' AND `real_name` = '吴松林' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '361***********0337'
WHERE `semester` = '24级' AND `class_name` = '24工业机器人2班' AND `real_name` = '吴洲四洋' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********3553'
WHERE `semester` = '24级' AND `class_name` = '24工业机器人2班' AND `real_name` = '周一鸣' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********0530'
WHERE `semester` = '24级' AND `class_name` = '24工业机器人2班' AND `real_name` = '周喆昊' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********0011'
WHERE `semester` = '24级' AND `class_name` = '24工业机器人2班' AND `real_name` = '姜昊轩' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********323X'
WHERE `semester` = '24级' AND `class_name` = '24工业机器人2班' AND `real_name` = '尹晨曦' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********0018'
WHERE `semester` = '24级' AND `class_name` = '24工业机器人2班' AND `real_name` = '张俊轩' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********1313'
WHERE `semester` = '24级' AND `class_name` = '24工业机器人2班' AND `real_name` = '张建斌' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********0553'
WHERE `semester` = '24级' AND `class_name` = '24工业机器人2班' AND `real_name` = '徐昊昌' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '361***********3018'
WHERE `semester` = '24级' AND `class_name` = '24工业机器人2班' AND `real_name` = '李春阳' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********1018'
WHERE `semester` = '24级' AND `class_name` = '24工业机器人2班' AND `real_name` = '李晨旭' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********4212'
WHERE `semester` = '24级' AND `class_name` = '24工业机器人2班' AND `real_name` = '杨子贤' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********1811'
WHERE `semester` = '24级' AND `class_name` = '24工业机器人2班' AND `real_name` = '杨旭' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********9011'
WHERE `semester` = '24级' AND `class_name` = '24工业机器人2班' AND `real_name` = '杨梓卿' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********5318'
WHERE `semester` = '24级' AND `class_name` = '24工业机器人2班' AND `real_name` = '桂宏强' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********3634'
WHERE `semester` = '24级' AND `class_name` = '24工业机器人2班' AND `real_name` = '江俊宇' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********0030'
WHERE `semester` = '24级' AND `class_name` = '24工业机器人2班' AND `real_name` = '江坤维' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********0814'
WHERE `semester` = '24级' AND `class_name` = '24工业机器人2班' AND `real_name` = '江龙浩' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********4295'
WHERE `semester` = '24级' AND `class_name` = '24工业机器人2班' AND `real_name` = '汪俊超' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********0018'
WHERE `semester` = '24级' AND `class_name` = '24工业机器人2班' AND `real_name` = '王柏林' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********4271'
WHERE `semester` = '24级' AND `class_name` = '24工业机器人2班' AND `real_name` = '石金帅' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********4219'
WHERE `semester` = '24级' AND `class_name` = '24工业机器人2班' AND `real_name` = '章晨阳' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '361***********3618'
WHERE `semester` = '24级' AND `class_name` = '24工业机器人2班' AND `real_name` = '胡兆华' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********4219'
WHERE `semester` = '24级' AND `class_name` = '24工业机器人2班' AND `real_name` = '胡浩文' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********1311'
WHERE `semester` = '24级' AND `class_name` = '24工业机器人2班' AND `real_name` = '胡海涛' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********423X'
WHERE `semester` = '24级' AND `class_name` = '24工业机器人2班' AND `real_name` = '邓景颢' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********1079'
WHERE `semester` = '24级' AND `class_name` = '24工业机器人2班' AND `real_name` = '郑兆天' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********2236'
WHERE `semester` = '24级' AND `class_name` = '24工业机器人2班' AND `real_name` = '郑铭佛' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '361***********7518'
WHERE `semester` = '24级' AND `class_name` = '24工业机器人2班' AND `real_name` = '钱哲俊' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********5016'
WHERE `semester` = '24级' AND `class_name` = '24工业机器人2班' AND `real_name` = '陈子祥' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********6110'
WHERE `semester` = '24级' AND `class_name` = '24工业机器人2班' AND `real_name` = '黄一川' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********4257'
WHERE `semester` = '24级' AND `class_name` = '24工业机器人2班' AND `real_name` = '黄俊杰' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********6535'
WHERE `semester` = '24级' AND `class_name` = '24工业机器人2班' AND `real_name` = '黄子平' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********6532'
WHERE `semester` = '24级' AND `class_name` = '24工业机器人2班' AND `real_name` = '黄安定' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********7713'
WHERE `semester` = '24级' AND `class_name` = '24工业机器人3班' AND `real_name` = '上官子宸' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********5338'
WHERE `semester` = '24级' AND `class_name` = '24工业机器人3班' AND `real_name` = '余思哲' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********6115'
WHERE `semester` = '24级' AND `class_name` = '24工业机器人3班' AND `real_name` = '刘守林' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '361***********3916'
WHERE `semester` = '24级' AND `class_name` = '24工业机器人3班' AND `real_name` = '刘椿圣' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********6132'
WHERE `semester` = '24级' AND `class_name` = '24工业机器人3班' AND `real_name` = '刘章怿' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '361***********4236'
WHERE `semester` = '24级' AND `class_name` = '24工业机器人3班' AND `real_name` = '刘馨宇' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '361***********1032'
WHERE `semester` = '24级' AND `class_name` = '24工业机器人3班' AND `real_name` = '叶晨' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '361***********001X'
WHERE `semester` = '24级' AND `class_name` = '24工业机器人3班' AND `real_name` = '吴嘉宇' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********4218'
WHERE `semester` = '24级' AND `class_name` = '24工业机器人3班' AND `real_name` = '姚政宇' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '361***********3030'
WHERE `semester` = '24级' AND `class_name` = '24工业机器人3班' AND `real_name` = '宁火定' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '361***********0311'
WHERE `semester` = '24级' AND `class_name` = '24工业机器人3班' AND `real_name` = '屈梓贤' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********0815'
WHERE `semester` = '24级' AND `class_name` = '24工业机器人3班' AND `real_name` = '张亦帆' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********4215'
WHERE `semester` = '24级' AND `class_name` = '24工业机器人3班' AND `real_name` = '张子俊' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '361***********0315'
WHERE `semester` = '24级' AND `class_name` = '24工业机器人3班' AND `real_name` = '张晓明' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********1712'
WHERE `semester` = '24级' AND `class_name` = '24工业机器人3班' AND `real_name` = '张英杰' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '361***********3935'
WHERE `semester` = '24级' AND `class_name` = '24工业机器人3班' AND `real_name` = '彭杰' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '361***********0310'
WHERE `semester` = '24级' AND `class_name` = '24工业机器人3班' AND `real_name` = '徐吉意' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '361***********4512'
WHERE `semester` = '24级' AND `class_name` = '24工业机器人3班' AND `real_name` = '方文伟' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********4210'
WHERE `semester` = '24级' AND `class_name` = '24工业机器人3班' AND `real_name` = '曾子豪' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '361***********6512'
WHERE `semester` = '24级' AND `class_name` = '24工业机器人3班' AND `real_name` = '李佳通' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********1315'
WHERE `semester` = '24级' AND `class_name` = '24工业机器人3班' AND `real_name` = '李志雄' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '361***********245X'
WHERE `semester` = '24级' AND `class_name` = '24工业机器人3班' AND `real_name` = '李浩强' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '361***********3612'
WHERE `semester` = '24级' AND `class_name` = '24工业机器人3班' AND `real_name` = '李若天' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********1018'
WHERE `semester` = '24级' AND `class_name` = '24工业机器人3班' AND `real_name` = '江俊哲' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********3218'
WHERE `semester` = '24级' AND `class_name` = '24工业机器人3班' AND `real_name` = '江奥翔' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '361***********8791'
WHERE `semester` = '24级' AND `class_name` = '24工业机器人3班' AND `real_name` = '江智宇' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********3250'
WHERE `semester` = '24级' AND `class_name` = '24工业机器人3班' AND `real_name` = '江瑞德' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********1033'
WHERE `semester` = '24级' AND `class_name` = '24工业机器人3班' AND `real_name` = '江细平' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********107X'
WHERE `semester` = '24级' AND `class_name` = '24工业机器人3班' AND `real_name` = '江艺涵' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '361***********3617'
WHERE `semester` = '24级' AND `class_name` = '24工业机器人3班' AND `real_name` = '涂浩宇' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '361***********6332'
WHERE `semester` = '24级' AND `class_name` = '24工业机器人3班' AND `real_name` = '潘哲鹏' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********1014'
WHERE `semester` = '24级' AND `class_name` = '24工业机器人3班' AND `real_name` = '祝梓豪' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********105X'
WHERE `semester` = '24级' AND `class_name` = '24工业机器人3班' AND `real_name` = '罗政宇' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '361***********4897'
WHERE `semester` = '24级' AND `class_name` = '24工业机器人3班' AND `real_name` = '翁佳兴' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********0516'
WHERE `semester` = '24级' AND `class_name` = '24工业机器人3班' AND `real_name` = '薛习之' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '361***********4238'
WHERE `semester` = '24级' AND `class_name` = '24工业机器人3班' AND `real_name` = '赖智毅' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********3239'
WHERE `semester` = '24级' AND `class_name` = '24工业机器人3班' AND `real_name` = '邱晧楠' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '361***********4514'
WHERE `semester` = '24级' AND `class_name` = '24工业机器人3班' AND `real_name` = '邵华强' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********2610'
WHERE `semester` = '24级' AND `class_name` = '24工业机器人3班' AND `real_name` = '邹君豫' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********1319'
WHERE `semester` = '24级' AND `class_name` = '24工业机器人3班' AND `real_name` = '郑浩南' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********5532'
WHERE `semester` = '24级' AND `class_name` = '24工业机器人3班' AND `real_name` = '高忠朋' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '430***********0194'
WHERE `semester` = '24级' AND `class_name` = '24工业机器人3班' AND `real_name` = '黄庆杰' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********4715'
WHERE `semester` = '24级' AND `class_name` = '24工业机器人3班' AND `real_name` = '黄晨阳' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********1317'
WHERE `semester` = '24级' AND `class_name` = '24工业机器人3班' AND `real_name` = '黎铭哲' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '361***********4811'
WHERE `semester` = '24级' AND `class_name` = '24工业自动化1班' AND `real_name` = '上官世俊' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********681X'
WHERE `semester` = '24级' AND `class_name` = '24工业自动化1班' AND `real_name` = '付俊浩' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********1033'
WHERE `semester` = '24级' AND `class_name` = '24工业自动化1班' AND `real_name` = '何施捷' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********531X'
WHERE `semester` = '24级' AND `class_name` = '24工业自动化1班' AND `real_name` = '余民程' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********0015'
WHERE `semester` = '24级' AND `class_name` = '24工业自动化1班' AND `real_name` = '刘溢文' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********5331'
WHERE `semester` = '24级' AND `class_name` = '24工业自动化1班' AND `real_name` = '刘荣熙' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********2624'
WHERE `semester` = '24级' AND `class_name` = '24工业自动化1班' AND `real_name` = '叶心怡' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********421X'
WHERE `semester` = '24级' AND `class_name` = '24工业自动化1班' AND `real_name` = '吴浩天' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********1017'
WHERE `semester` = '24级' AND `class_name` = '24工业自动化1班' AND `real_name` = '吴浩宇' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********1035'
WHERE `semester` = '24级' AND `class_name` = '24工业自动化1班' AND `real_name` = '周峻熙' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********3631'
WHERE `semester` = '24级' AND `class_name` = '24工业自动化1班' AND `real_name` = '夏天佑' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '361***********5054'
WHERE `semester` = '24级' AND `class_name` = '24工业自动化1班' AND `real_name` = '娄子皓' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********1029'
WHERE `semester` = '24级' AND `class_name` = '24工业自动化1班' AND `real_name` = '孙凤霞' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '361***********5014'
WHERE `semester` = '24级' AND `class_name` = '24工业自动化1班' AND `real_name` = '张全智' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '361***********2250'
WHERE `semester` = '24级' AND `class_name` = '24工业自动化1班' AND `real_name` = '张振宇' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********5326'
WHERE `semester` = '24级' AND `class_name` = '24工业自动化1班' AND `real_name` = '徐子怡' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********6814'
WHERE `semester` = '24级' AND `class_name` = '24工业自动化1班' AND `real_name` = '李昱鑫' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********4732'
WHERE `semester` = '24级' AND `class_name` = '24工业自动化1班' AND `real_name` = '杨志翔' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********4716'
WHERE `semester` = '24级' AND `class_name` = '24工业自动化1班' AND `real_name` = '杨志辉' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********105X'
WHERE `semester` = '24级' AND `class_name` = '24工业自动化1班' AND `real_name` = '杨锦泽' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********3219'
WHERE `semester` = '24级' AND `class_name` = '24工业自动化1班' AND `real_name` = '江博益' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********1016'
WHERE `semester` = '24级' AND `class_name` = '24工业自动化1班' AND `real_name` = '江瀚明' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********9519'
WHERE `semester` = '24级' AND `class_name` = '24工业自动化1班' AND `real_name` = '江赣榆' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********0811'
WHERE `semester` = '24级' AND `class_name` = '24工业自动化1班' AND `real_name` = '涂志云哲' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********3218'
WHERE `semester` = '24级' AND `class_name` = '24工业自动化1班' AND `real_name` = '王荣斌' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********7710'
WHERE `semester` = '24级' AND `class_name` = '24工业自动化1班' AND `real_name` = '祝林松' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********4712'
WHERE `semester` = '24级' AND `class_name` = '24工业自动化1班' AND `real_name` = '胡柏文' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********221X'
WHERE `semester` = '24级' AND `class_name` = '24工业自动化1班' AND `real_name` = '董鑫禹' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********1336'
WHERE `semester` = '24级' AND `class_name` = '24工业自动化1班' AND `real_name` = '裴俊浩' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********3235'
WHERE `semester` = '24级' AND `class_name` = '24工业自动化1班' AND `real_name` = '邱双龙' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********3233'
WHERE `semester` = '24级' AND `class_name` = '24工业自动化1班' AND `real_name` = '邱宇祥' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********2210'
WHERE `semester` = '24级' AND `class_name` = '24工业自动化1班' AND `real_name` = '郑毅轩' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '361***********4210'
WHERE `semester` = '24级' AND `class_name` = '24工业自动化1班' AND `real_name` = '金盛平' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********1050'
WHERE `semester` = '24级' AND `class_name` = '24工业自动化1班' AND `real_name` = '阮智宸' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********0841'
WHERE `semester` = '24级' AND `class_name` = '24工业自动化1班' AND `real_name` = '陈可欣' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********0035'
WHERE `semester` = '24级' AND `class_name` = '24工业自动化1班' AND `real_name` = '陈宇轩' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********5032'
WHERE `semester` = '24级' AND `class_name` = '24工业自动化1班' AND `real_name` = '黄承勋' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********6859'
WHERE `semester` = '24级' AND `class_name` = '24工业自动化1班' AND `real_name` = '黄杰宇' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********4737'
WHERE `semester` = '24级' AND `class_name` = '24工业自动化1班' AND `real_name` = '黄梓轩' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********6816'
WHERE `semester` = '24级' AND `class_name` = '24工业自动化1班' AND `real_name` = '龚新宏' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********1366'
WHERE `semester` = '24级' AND `class_name` = '24平面设计1班' AND `real_name` = '丁晶晶' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '361***********0024'
WHERE `semester` = '24级' AND `class_name` = '24平面设计1班' AND `real_name` = '付圆梦' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********6826'
WHERE `semester` = '24级' AND `class_name` = '24平面设计1班' AND `real_name` = '兰思思' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********4715'
WHERE `semester` = '24级' AND `class_name` = '24平面设计1班' AND `real_name` = '刘江毅' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********1023'
WHERE `semester` = '24级' AND `class_name` = '24平面设计1班' AND `real_name` = '叶慧茹' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********6828'
WHERE `semester` = '24级' AND `class_name` = '24平面设计1班' AND `real_name` = '吕紫婧' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********6847'
WHERE `semester` = '24级' AND `class_name` = '24平面设计1班' AND `real_name` = '吕紫烨' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********4227'
WHERE `semester` = '24级' AND `class_name` = '24平面设计1班' AND `real_name` = '吴诗绮' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********6856'
WHERE `semester` = '24级' AND `class_name` = '24平面设计1班' AND `real_name` = '周志濠' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********0027'
WHERE `semester` = '24级' AND `class_name` = '24平面设计1班' AND `real_name` = '崔诺萌' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********0835'
WHERE `semester` = '24级' AND `class_name` = '24平面设计1班' AND `real_name` = '张韦毅' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********4223'
WHERE `semester` = '24级' AND `class_name` = '24平面设计1班' AND `real_name` = '彭佳仪' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '361***********4525'
WHERE `semester` = '24级' AND `class_name` = '24平面设计1班' AND `real_name` = '曹佳宜' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '361***********4222'
WHERE `semester` = '24级' AND `class_name` = '24平面设计1班' AND `real_name` = '李宝娜' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********6827'
WHERE `semester` = '24级' AND `class_name` = '24平面设计1班' AND `real_name` = '杨文琦' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '361***********5420'
WHERE `semester` = '24级' AND `class_name` = '24平面设计1班' AND `real_name` = '汪香玉' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********003X'
WHERE `semester` = '24级' AND `class_name` = '24平面设计1班' AND `real_name` = '熊博然' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********3248'
WHERE `semester` = '24级' AND `class_name` = '24平面设计1班' AND `real_name` = '翁蓝琪' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********422X'
WHERE `semester` = '24级' AND `class_name` = '24平面设计1班' AND `real_name` = '肖雨喧' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********4726'
WHERE `semester` = '24级' AND `class_name` = '24平面设计1班' AND `real_name` = '舒琪妙' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********3626'
WHERE `semester` = '24级' AND `class_name` = '24平面设计1班' AND `real_name` = '蒋熙珍' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********6844'
WHERE `semester` = '24级' AND `class_name` = '24平面设计1班' AND `real_name` = '邓诗瑶' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '361***********2311'
WHERE `semester` = '24级' AND `class_name` = '24平面设计1班' AND `real_name` = '邹子桓' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********1086'
WHERE `semester` = '24级' AND `class_name` = '24平面设计1班' AND `real_name` = '郑子寒' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********132X'
WHERE `semester` = '24级' AND `class_name` = '24平面设计1班' AND `real_name` = '黄思意' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********6518'
WHERE `semester` = '24级' AND `class_name` = '24平面设计1班' AND `real_name` = '黄新梓' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********5025'
WHERE `semester` = '24级' AND `class_name` = '24平面设计1班' AND `real_name` = '黄紫怡' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********4217'
WHERE `semester` = '24级' AND `class_name` = '24数字化设计1班' AND `real_name` = '乐智雄' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********4257'
WHERE `semester` = '24级' AND `class_name` = '24数字化设计1班' AND `real_name` = '乐泽钻' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********4233'
WHERE `semester` = '24级' AND `class_name` = '24数字化设计1班' AND `real_name` = '乐雪圣' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********5016'
WHERE `semester` = '24级' AND `class_name` = '24数字化设计1班' AND `real_name` = '刘彬霖' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********0019'
WHERE `semester` = '24级' AND `class_name` = '24数字化设计1班' AND `real_name` = '危佳宸' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********4715'
WHERE `semester` = '24级' AND `class_name` = '24数字化设计1班' AND `real_name` = '吴子江' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********1518'
WHERE `semester` = '24级' AND `class_name` = '24数字化设计1班' AND `real_name` = '吴帅杰' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********1334'
WHERE `semester` = '24级' AND `class_name` = '24数字化设计1班' AND `real_name` = '吴智军' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********1336'
WHERE `semester` = '24级' AND `class_name` = '24数字化设计1班' AND `real_name` = '吴素帆' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********4714'
WHERE `semester` = '24级' AND `class_name` = '24数字化设计1班' AND `real_name` = '吴迪笙' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********3258'
WHERE `semester` = '24级' AND `class_name` = '24数字化设计1班' AND `real_name` = '周可帆' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********6814'
WHERE `semester` = '24级' AND `class_name` = '24数字化设计1班' AND `real_name` = '周建平' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********4214'
WHERE `semester` = '24级' AND `class_name` = '24数字化设计1班' AND `real_name` = '姚康杰' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '361***********0030'
WHERE `semester` = '24级' AND `class_name` = '24数字化设计1班' AND `real_name` = '孔志涵' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********2538'
WHERE `semester` = '24级' AND `class_name` = '24数字化设计1班' AND `real_name` = '孔志豪' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********6134'
WHERE `semester` = '24级' AND `class_name` = '24数字化设计1班' AND `real_name` = '庄城俊' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********2213'
WHERE `semester` = '24级' AND `class_name` = '24数字化设计1班' AND `real_name` = '张毅凡' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********131X'
WHERE `semester` = '24级' AND `class_name` = '24数字化设计1班' AND `real_name` = '张雨晨' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********6112'
WHERE `semester` = '24级' AND `class_name` = '24数字化设计1班' AND `real_name` = '方正浩' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********1339'
WHERE `semester` = '24级' AND `class_name` = '24数字化设计1班' AND `real_name` = '方海洋' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********4212'
WHERE `semester` = '24级' AND `class_name` = '24数字化设计1班' AND `real_name` = '曾杰伦' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********6817'
WHERE `semester` = '24级' AND `class_name` = '24数字化设计1班' AND `real_name` = '李佳鑫' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********3235'
WHERE `semester` = '24级' AND `class_name` = '24数字化设计1班' AND `real_name` = '李俊豪1' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********681X'
WHERE `semester` = '24级' AND `class_name` = '24数字化设计1班' AND `real_name` = '李俊豪2' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********1310'
WHERE `semester` = '24级' AND `class_name` = '24数字化设计1班' AND `real_name` = '李波涛' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********4236'
WHERE `semester` = '24级' AND `class_name` = '24数字化设计1班' AND `real_name` = '李浩然' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********6816'
WHERE `semester` = '24级' AND `class_name` = '24数字化设计1班' AND `real_name` = '李远超' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********3219'
WHERE `semester` = '24级' AND `class_name` = '24数字化设计1班' AND `real_name` = '李隆辉' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********1036'
WHERE `semester` = '24级' AND `class_name` = '24数字化设计1班' AND `real_name` = '桂佳乐' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********0518'
WHERE `semester` = '24级' AND `class_name` = '24数字化设计1班' AND `real_name` = '梁智谦' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********3610'
WHERE `semester` = '24级' AND `class_name` = '24数字化设计1班' AND `real_name` = '毕国飞' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********3610'
WHERE `semester` = '24级' AND `class_name` = '24数字化设计1班' AND `real_name` = '毕郑伟' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********3219'
WHERE `semester` = '24级' AND `class_name` = '24数字化设计1班' AND `real_name` = '江俊铭' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********1032'
WHERE `semester` = '24级' AND `class_name` = '24数字化设计1班' AND `real_name` = '江力伟' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********4251'
WHERE `semester` = '24级' AND `class_name` = '24数字化设计1班' AND `real_name` = '汪智聪' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********4731'
WHERE `semester` = '24级' AND `class_name` = '24数字化设计1班' AND `real_name` = '涂浩涵' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********1333'
WHERE `semester` = '24级' AND `class_name` = '24数字化设计1班' AND `real_name` = '熊城' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '361***********4513'
WHERE `semester` = '24级' AND `class_name` = '24数字化设计1班' AND `real_name` = '石其乐' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********6819'
WHERE `semester` = '24级' AND `class_name` = '24数字化设计1班' AND `real_name` = '童一帆' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********3210'
WHERE `semester` = '24级' AND `class_name` = '24数字化设计1班' AND `real_name` = '胡俊君' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********6535'
WHERE `semester` = '24级' AND `class_name` = '24数字化设计1班' AND `real_name` = '苏画宇' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********3234'
WHERE `semester` = '24级' AND `class_name` = '24数字化设计1班' AND `real_name` = '蒋毅轩' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********4713'
WHERE `semester` = '24级' AND `class_name` = '24数字化设计1班' AND `real_name` = '邓子俊' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '361***********7514'
WHERE `semester` = '24级' AND `class_name` = '24数字化设计1班' AND `real_name` = '邓磊超' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '411***********0511'
WHERE `semester` = '24级' AND `class_name` = '24数字化设计1班' AND `real_name` = '郑邵威' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********4252'
WHERE `semester` = '24级' AND `class_name` = '24数字化设计1班' AND `real_name` = '高天露' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********6511'
WHERE `semester` = '24级' AND `class_name` = '24数字化设计1班' AND `real_name` = '高少普' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********421X'
WHERE `semester` = '24级' AND `class_name` = '24数字化设计1班' AND `real_name` = '高涵松' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********6515'
WHERE `semester` = '24级' AND `class_name` = '24数字化设计1班' AND `real_name` = '黄振楠' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********6510'
WHERE `semester` = '24级' AND `class_name` = '24数字化设计1班' AND `real_name` = '黄毅晨' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********4238'
WHERE `semester` = '24级' AND `class_name` = '24数字化设计1班' AND `real_name` = '黄首栋' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********0010'
WHERE `semester` = '24级' AND `class_name` = '24新能源汽车1班' AND `real_name` = '何俊楠' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********0059'
WHERE `semester` = '24级' AND `class_name` = '24新能源汽车1班' AND `real_name` = '况豪轩' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********1019'
WHERE `semester` = '24级' AND `class_name` = '24新能源汽车1班' AND `real_name` = '叶志晨' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********367X'
WHERE `semester` = '24级' AND `class_name` = '24新能源汽车1班' AND `real_name` = '吴俊杰' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********4239'
WHERE `semester` = '24级' AND `class_name` = '24新能源汽车1班' AND `real_name` = '吴少辉' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********431X'
WHERE `semester` = '24级' AND `class_name` = '24新能源汽车1班' AND `real_name` = '吴志明' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********4239'
WHERE `semester` = '24级' AND `class_name` = '24新能源汽车1班' AND `real_name` = '吴柏文' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********1012'
WHERE `semester` = '24级' AND `class_name` = '24新能源汽车1班' AND `real_name` = '周子豪' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '361***********4215'
WHERE `semester` = '24级' AND `class_name` = '24新能源汽车1班' AND `real_name` = '周弋明' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********4734'
WHERE `semester` = '24级' AND `class_name` = '24新能源汽车1班' AND `real_name` = '周梓剑' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********7734'
WHERE `semester` = '24级' AND `class_name` = '24新能源汽车1班' AND `real_name` = '周鹤轩' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********4212'
WHERE `semester` = '24级' AND `class_name` = '24新能源汽车1班' AND `real_name` = '姚睿宸' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********4737'
WHERE `semester` = '24级' AND `class_name` = '24新能源汽车1班' AND `real_name` = '张子军' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********4257'
WHERE `semester` = '24级' AND `class_name` = '24新能源汽车1班' AND `real_name` = '张庆杰' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********681X'
WHERE `semester` = '24级' AND `class_name` = '24新能源汽车1班' AND `real_name` = '张朝阳' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********2218'
WHERE `semester` = '24级' AND `class_name` = '24新能源汽车1班' AND `real_name` = '徐文博' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********2518'
WHERE `semester` = '24级' AND `class_name` = '24新能源汽车1班' AND `real_name` = '曾俊凡' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********5316'
WHERE `semester` = '24级' AND `class_name` = '24新能源汽车1班' AND `real_name` = '曾家旺' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********6836'
WHERE `semester` = '24级' AND `class_name` = '24新能源汽车1班' AND `real_name` = '朱辉凡' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********6815'
WHERE `semester` = '24级' AND `class_name` = '24新能源汽车1班' AND `real_name` = '李丰聪' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********2233'
WHERE `semester` = '24级' AND `class_name` = '24新能源汽车1班' AND `real_name` = '李林' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '361***********4598'
WHERE `semester` = '24级' AND `class_name` = '24新能源汽车1班' AND `real_name` = '李浩晨' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********4233'
WHERE `semester` = '24级' AND `class_name` = '24新能源汽车1班' AND `real_name` = '樊子豪' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********101X'
WHERE `semester` = '24级' AND `class_name` = '24新能源汽车1班' AND `real_name` = '樊淋欣' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********4234'
WHERE `semester` = '24级' AND `class_name` = '24新能源汽车1班' AND `real_name` = '樊靖杰' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********6818'
WHERE `semester` = '24级' AND `class_name` = '24新能源汽车1班' AND `real_name` = '熊伟欢' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********1015'
WHERE `semester` = '24级' AND `class_name` = '24新能源汽车1班' AND `real_name` = '熊梓烨' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********1018'
WHERE `semester` = '24级' AND `class_name` = '24新能源汽车1班' AND `real_name` = '琚世博' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********681X'
WHERE `semester` = '24级' AND `class_name` = '24新能源汽车1班' AND `real_name` = '琚世奥' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********1016'
WHERE `semester` = '24级' AND `class_name` = '24新能源汽车1班' AND `real_name` = '琚俊杰' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********5314'
WHERE `semester` = '24级' AND `class_name` = '24新能源汽车1班' AND `real_name` = '胡天洁' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '361***********4219'
WHERE `semester` = '24级' AND `class_name` = '24新能源汽车1班' AND `real_name` = '郑新鹏' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********6836'
WHERE `semester` = '24级' AND `class_name` = '24新能源汽车1班' AND `real_name` = '郑鑫涵' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********6158'
WHERE `semester` = '24级' AND `class_name` = '24新能源汽车1班' AND `real_name` = '陈凯' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********3615'
WHERE `semester` = '24级' AND `class_name` = '24新能源汽车1班' AND `real_name` = '陈加乐' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '361***********4230'
WHERE `semester` = '24级' AND `class_name` = '24新能源汽车1班' AND `real_name` = '陈建智' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********2213'
WHERE `semester` = '24级' AND `class_name` = '24新能源汽车1班' AND `real_name` = '饶思远' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********6511'
WHERE `semester` = '24级' AND `class_name` = '24新能源汽车1班' AND `real_name` = '黎伯乐' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********1315'
WHERE `semester` = '24级' AND `class_name` = '24新能源汽车2班' AND `real_name` = '丁奥航' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********107X'
WHERE `semester` = '24级' AND `class_name` = '24新能源汽车2班' AND `real_name` = '丁子科' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********4759'
WHERE `semester` = '24级' AND `class_name` = '24新能源汽车2班' AND `real_name` = '乐敏捷' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********3615'
WHERE `semester` = '24级' AND `class_name` = '24新能源汽车2班' AND `real_name` = '何俊奇' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********6813'
WHERE `semester` = '24级' AND `class_name` = '24新能源汽车2班' AND `real_name` = '何芳瑜' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********1316'
WHERE `semester` = '24级' AND `class_name` = '24新能源汽车2班' AND `real_name` = '包家宝' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********5311'
WHERE `semester` = '24级' AND `class_name` = '24新能源汽车2班' AND `real_name` = '叶贵祯' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********0010'
WHERE `semester` = '24级' AND `class_name` = '24新能源汽车2班' AND `real_name` = '周子棚' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********501X'
WHERE `semester` = '24级' AND `class_name` = '24新能源汽车2班' AND `real_name` = '夏世杰' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********5018'
WHERE `semester` = '24级' AND `class_name` = '24新能源汽车2班' AND `real_name` = '张笑' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********1032'
WHERE `semester` = '24级' AND `class_name` = '24新能源汽车2班' AND `real_name` = '张飞豪' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********1319'
WHERE `semester` = '24级' AND `class_name` = '24新能源汽车2班' AND `real_name` = '彭庆之' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '361***********1053'
WHERE `semester` = '24级' AND `class_name` = '24新能源汽车2班' AND `real_name` = '易靖' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********5330'
WHERE `semester` = '24级' AND `class_name` = '24新能源汽车2班' AND `real_name` = '曾伟' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********6130'
WHERE `semester` = '24级' AND `class_name` = '24新能源汽车2班' AND `real_name` = '朱样意' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********0018'
WHERE `semester` = '24级' AND `class_name` = '24新能源汽车2班' AND `real_name` = '李嘉晟' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '361***********2515'
WHERE `semester` = '24级' AND `class_name` = '24新能源汽车2班' AND `real_name` = '李国杰' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********1059'
WHERE `semester` = '24级' AND `class_name` = '24新能源汽车2班' AND `real_name` = '李宏博' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********1315'
WHERE `semester` = '24级' AND `class_name` = '24新能源汽车2班' AND `real_name` = '李政维' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********1034'
WHERE `semester` = '24级' AND `class_name` = '24新能源汽车2班' AND `real_name` = '杨忆辰' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '361***********3914'
WHERE `semester` = '24级' AND `class_name` = '24新能源汽车2班' AND `real_name` = '江盛贤' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '361***********0513'
WHERE `semester` = '24级' AND `class_name` = '24新能源汽车2班' AND `real_name` = '汪子凯' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********4213'
WHERE `semester` = '24级' AND `class_name` = '24新能源汽车2班' AND `real_name` = '汪子星' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********2216'
WHERE `semester` = '24级' AND `class_name` = '24新能源汽车2班' AND `real_name` = '熊俊宇' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********001X'
WHERE `semester` = '24级' AND `class_name` = '24新能源汽车2班' AND `real_name` = '班煜锋' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********0816'
WHERE `semester` = '24级' AND `class_name` = '24新能源汽车2班' AND `real_name` = '程孝天' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********1313'
WHERE `semester` = '24级' AND `class_name` = '24新能源汽车2班' AND `real_name` = '程煌琦' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********477X'
WHERE `semester` = '24级' AND `class_name` = '24新能源汽车2班' AND `real_name` = '符方涵' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********5457'
WHERE `semester` = '24级' AND `class_name` = '24新能源汽车2班' AND `real_name` = '胡广立' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '361***********4213'
WHERE `semester` = '24级' AND `class_name` = '24新能源汽车2班' AND `real_name` = '胡新强' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********4718'
WHERE `semester` = '24级' AND `class_name` = '24新能源汽车2班' AND `real_name` = '胡松林' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********1310'
WHERE `semester` = '24级' AND `class_name` = '24新能源汽车2班' AND `real_name` = '裴俊祥' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********3211'
WHERE `semester` = '24级' AND `class_name` = '24新能源汽车2班' AND `real_name` = '裴江磊' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********1358'
WHERE `semester` = '24级' AND `class_name` = '24新能源汽车2班' AND `real_name` = '邓科伟' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '361***********4210'
WHERE `semester` = '24级' AND `class_name` = '24新能源汽车2班' AND `real_name` = '邱雨轩' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********1717'
WHERE `semester` = '24级' AND `class_name` = '24新能源汽车2班' AND `real_name` = '郑喜财' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********1719'
WHERE `semester` = '24级' AND `class_name` = '24新能源汽车2班' AND `real_name` = '郑奕铭' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********0812'
WHERE `semester` = '24级' AND `class_name` = '24新能源汽车2班' AND `real_name` = '阮海东' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********1712'
WHERE `semester` = '24级' AND `class_name` = '24新能源汽车2班' AND `real_name` = '黄文帅' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********4255'
WHERE `semester` = '24级' AND `class_name` = '24智能制造1班' AND `real_name` = '刘博豪' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '361***********0050'
WHERE `semester` = '24级' AND `class_name` = '24智能制造1班' AND `real_name` = '叶君扬' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********3219'
WHERE `semester` = '24级' AND `class_name` = '24智能制造1班' AND `real_name` = '吴俊' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********4212'
WHERE `semester` = '24级' AND `class_name` = '24智能制造1班' AND `real_name` = '吴萧扬' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********3614'
WHERE `semester` = '24级' AND `class_name` = '24智能制造1班' AND `real_name` = '周国进' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********4235'
WHERE `semester` = '24级' AND `class_name` = '24智能制造1班' AND `real_name` = '周夏诚' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********4214'
WHERE `semester` = '24级' AND `class_name` = '24智能制造1班' AND `real_name` = '周子宇' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********4230'
WHERE `semester` = '24级' AND `class_name` = '24智能制造1班' AND `real_name` = '周子航' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********0010'
WHERE `semester` = '24级' AND `class_name` = '24智能制造1班' AND `real_name` = '周文浩' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********1313'
WHERE `semester` = '24级' AND `class_name` = '24智能制造1班' AND `real_name` = '周睿强' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********362X'
WHERE `semester` = '24级' AND `class_name` = '24智能制造1班' AND `real_name` = '夏斯琦' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********0018'
WHERE `semester` = '24级' AND `class_name` = '24智能制造1班' AND `real_name` = '张乾龙' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********3255'
WHERE `semester` = '24级' AND `class_name` = '24智能制造1班' AND `real_name` = '张雪岩' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********3233'
WHERE `semester` = '24级' AND `class_name` = '24智能制造1班' AND `real_name` = '徐伟豪' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********0037'
WHERE `semester` = '24级' AND `class_name` = '24智能制造1班' AND `real_name` = '李云莫' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********424X'
WHERE `semester` = '24级' AND `class_name` = '24智能制造1班' AND `real_name` = '李友情' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********4233'
WHERE `semester` = '24级' AND `class_name` = '24智能制造1班' AND `real_name` = '毛建平' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********4250'
WHERE `semester` = '24级' AND `class_name` = '24智能制造1班' AND `real_name` = '江文兴' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '361***********2651'
WHERE `semester` = '24级' AND `class_name` = '24智能制造1班' AND `real_name` = '江昱' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********9316'
WHERE `semester` = '24级' AND `class_name` = '24智能制造1班' AND `real_name` = '江松伦' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********1037'
WHERE `semester` = '24级' AND `class_name` = '24智能制造1班' AND `real_name` = '江陈俊' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********3213'
WHERE `semester` = '24级' AND `class_name` = '24智能制造1班' AND `real_name` = '江静城' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********4219'
WHERE `semester` = '24级' AND `class_name` = '24智能制造1班' AND `real_name` = '汪文杰' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********1043'
WHERE `semester` = '24级' AND `class_name` = '24智能制造1班' AND `real_name` = '王建玲' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********6112'
WHERE `semester` = '24级' AND `class_name` = '24智能制造1班' AND `real_name` = '祝江山' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********6821'
WHERE `semester` = '24级' AND `class_name` = '24智能制造1班' AND `real_name` = '童思思' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********1024'
WHERE `semester` = '24级' AND `class_name` = '24智能制造1班' AND `real_name` = '罗俊茜' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********321X'
WHERE `semester` = '24级' AND `class_name` = '24智能制造1班' AND `real_name` = '蒋思泽' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********3618'
WHERE `semester` = '24级' AND `class_name` = '24智能制造1班' AND `real_name` = '邱一凡' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********3612'
WHERE `semester` = '24级' AND `class_name` = '24智能制造1班' AND `real_name` = '邱子林' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********1096'
WHERE `semester` = '24级' AND `class_name` = '24智能制造1班' AND `real_name` = '邱栩鹏' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********6110'
WHERE `semester` = '24级' AND `class_name` = '24智能制造1班' AND `real_name` = '饶达琦' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********2219'
WHERE `semester` = '24级' AND `class_name` = '24智能制造1班' AND `real_name` = '黄子俊' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********6155'
WHERE `semester` = '24级' AND `class_name` = '24智能制造1班' AND `real_name` = '黄帅帅' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********4244'
WHERE `semester` = '24级' AND `class_name` = '24智能制造1班' AND `real_name` = '黄曼妮' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********4212'
WHERE `semester` = '24级' AND `class_name` = '24智能制造1班' AND `real_name` = '黄裔嘉' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********6118'
WHERE `semester` = '24级' AND `class_name` = '24智能制造1班' AND `real_name` = '黄钦宇' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '341***********0458'
WHERE `semester` = '24级' AND `class_name` = '24智能制造2班' AND `real_name` = '于文豪' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********0010'
WHERE `semester` = '24级' AND `class_name` = '24智能制造2班' AND `real_name` = '付俊凌' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********1018'
WHERE `semester` = '24级' AND `class_name` = '24智能制造2班' AND `real_name` = '倪伟锋' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '361***********8912'
WHERE `semester` = '24级' AND `class_name` = '24智能制造2班' AND `real_name` = '刘世俊' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '341***********0412'
WHERE `semester` = '24级' AND `class_name` = '24智能制造2班' AND `real_name` = '刘文豪' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********3530'
WHERE `semester` = '24级' AND `class_name` = '24智能制造2班' AND `real_name` = '刘泽烽' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********3672'
WHERE `semester` = '24级' AND `class_name` = '24智能制造2班' AND `real_name` = '吴壹平' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '361***********6315'
WHERE `semester` = '24级' AND `class_name` = '24智能制造2班' AND `real_name` = '吴文骏' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********5411'
WHERE `semester` = '24级' AND `class_name` = '24智能制造2班' AND `real_name` = '吴琰' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********0039'
WHERE `semester` = '24级' AND `class_name` = '24智能制造2班' AND `real_name` = '周挺' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********0057'
WHERE `semester` = '24级' AND `class_name` = '24智能制造2班' AND `real_name` = '夏家敏' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********2017'
WHERE `semester` = '24级' AND `class_name` = '24智能制造2班' AND `real_name` = '姚家星' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********1847'
WHERE `semester` = '24级' AND `class_name` = '24智能制造2班' AND `real_name` = '姜欣辰' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********3518'
WHERE `semester` = '24级' AND `class_name` = '24智能制造2班' AND `real_name` = '张严' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '361***********0018'
WHERE `semester` = '24级' AND `class_name` = '24智能制造2班' AND `real_name` = '张嘉伟' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********3310'
WHERE `semester` = '24级' AND `class_name` = '24智能制造2班' AND `real_name` = '张贤' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '361***********5730'
WHERE `semester` = '24级' AND `class_name` = '24智能制造2班' AND `real_name` = '戴子轶' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '362***********0031'
WHERE `semester` = '24级' AND `class_name` = '24智能制造2班' AND `real_name` = '曾永吉' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********333X'
WHERE `semester` = '24级' AND `class_name` = '24智能制造2班' AND `real_name` = '朱阳康' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '361***********051X'
WHERE `semester` = '24级' AND `class_name` = '24智能制造2班' AND `real_name` = '李强' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '361***********7514'
WHERE `semester` = '24级' AND `class_name` = '24智能制造2班' AND `real_name` = '杨闵宏' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********1315'
WHERE `semester` = '24级' AND `class_name` = '24智能制造2班' AND `real_name` = '熊天啸' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********0654'
WHERE `semester` = '24级' AND `class_name` = '24智能制造2班' AND `real_name` = '熊翼' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********5409'
WHERE `semester` = '24级' AND `class_name` = '24智能制造2班' AND `real_name` = '王汝祺' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********6873'
WHERE `semester` = '24级' AND `class_name` = '24智能制造2班' AND `real_name` = '琚佳烨' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '362***********3014'
WHERE `semester` = '24级' AND `class_name` = '24智能制造2班' AND `real_name` = '祝敬阳' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '361***********4211'
WHERE `semester` = '24级' AND `class_name` = '24智能制造2班' AND `real_name` = '祝灿鑫' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '361***********7210'
WHERE `semester` = '24级' AND `class_name` = '24智能制造2班' AND `real_name` = '秦源源' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********547X'
WHERE `semester` = '24级' AND `class_name` = '24智能制造2班' AND `real_name` = '程文涛' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********1012'
WHERE `semester` = '24级' AND `class_name` = '24智能制造2班' AND `real_name` = '童芷谨' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********2810'
WHERE `semester` = '24级' AND `class_name` = '24智能制造2班' AND `real_name` = '管轩' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '361***********0017'
WHERE `semester` = '24级' AND `class_name` = '24智能制造2班' AND `real_name` = '纪玉健' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********4847'
WHERE `semester` = '24级' AND `class_name` = '24智能制造2班' AND `real_name` = '胡梦瑶' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********4234'
WHERE `semester` = '24级' AND `class_name` = '24智能制造2班' AND `real_name` = '董志文' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********4718'
WHERE `semester` = '24级' AND `class_name` = '24智能制造2班' AND `real_name` = '谭旭' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********4212'
WHERE `semester` = '24级' AND `class_name` = '24智能制造2班' AND `real_name` = '邓智利' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '361***********017X'
WHERE `semester` = '24级' AND `class_name` = '24智能制造2班' AND `real_name` = '邱岩峰' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '361***********5111'
WHERE `semester` = '24级' AND `class_name` = '24智能制造2班' AND `real_name` = '郑孙恩' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********6131'
WHERE `semester` = '24级' AND `class_name` = '24智能制造2班' AND `real_name` = '黄海林' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********0012'
WHERE `semester` = '24级' AND `class_name` = '24智能制造2班' AND `real_name` = '黄辰文' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '361***********0010'
WHERE `semester` = '24级' AND `class_name` = '24计算机1班' AND `real_name` = '双嘉超' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********4283'
WHERE `semester` = '24级' AND `class_name` = '24计算机1班' AND `real_name` = '吴欣怡' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********5019'
WHERE `semester` = '24级' AND `class_name` = '24计算机1班' AND `real_name` = '周天瑜' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********6515'
WHERE `semester` = '24级' AND `class_name` = '24计算机1班' AND `real_name` = '周雅辉' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********6119'
WHERE `semester` = '24级' AND `class_name` = '24计算机1班' AND `real_name` = '夏武涛' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '361***********033X'
WHERE `semester` = '24级' AND `class_name` = '24计算机1班' AND `real_name` = '廖家宇' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********0528'
WHERE `semester` = '24级' AND `class_name` = '24计算机1班' AND `real_name` = '张依晨' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********3625'
WHERE `semester` = '24级' AND `class_name` = '24计算机1班' AND `real_name` = '张煜婷' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********6510'
WHERE `semester` = '24级' AND `class_name` = '24计算机1班' AND `real_name` = '张靖熙' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********6178'
WHERE `semester` = '24级' AND `class_name` = '24计算机1班' AND `real_name` = '揭昌豪' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********6117'
WHERE `semester` = '24级' AND `class_name` = '24计算机1班' AND `real_name` = '方彩伟' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********2512'
WHERE `semester` = '24级' AND `class_name` = '24计算机1班' AND `real_name` = '曾文龙' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********2245'
WHERE `semester` = '24级' AND `class_name` = '24计算机1班' AND `real_name` = '李梦茹' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '361***********5110'
WHERE `semester` = '24级' AND `class_name` = '24计算机1班' AND `real_name` = '林俊哲' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********4264'
WHERE `semester` = '24级' AND `class_name` = '24计算机1班' AND `real_name` = '桂文静' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '361***********5443'
WHERE `semester` = '24级' AND `class_name` = '24计算机1班' AND `real_name` = '毛紫涵' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********6179'
WHERE `semester` = '24级' AND `class_name` = '24计算机1班' AND `real_name` = '江子健' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********6519'
WHERE `semester` = '24级' AND `class_name` = '24计算机1班' AND `real_name` = '汪俊怡' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********6124'
WHERE `semester` = '24级' AND `class_name` = '24计算机1班' AND `real_name` = '汪珉君' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********6575'
WHERE `semester` = '24级' AND `class_name` = '24计算机1班' AND `real_name` = '潘浩泽' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********1054'
WHERE `semester` = '24级' AND `class_name` = '24计算机1班' AND `real_name` = '王浩宇' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********2292'
WHERE `semester` = '24级' AND `class_name` = '24计算机1班' AND `real_name` = '祝少杰' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********6125'
WHERE `semester` = '24级' AND `class_name` = '24计算机1班' AND `real_name` = '艾思雨' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********651X'
WHERE `semester` = '24级' AND `class_name` = '24计算机1班' AND `real_name` = '许天龙' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********4710'
WHERE `semester` = '24级' AND `class_name` = '24计算机1班' AND `real_name` = '谭康伟' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********2220'
WHERE `semester` = '24级' AND `class_name` = '24计算机1班' AND `real_name` = '邓海霞' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '361***********4231'
WHERE `semester` = '24级' AND `class_name` = '24计算机1班' AND `real_name` = '郑宇浩' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********3293'
WHERE `semester` = '24级' AND `class_name` = '24计算机1班' AND `real_name` = '陈帅' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********4226'
WHERE `semester` = '24级' AND `class_name` = '24计算机1班' AND `real_name` = '饶智琳' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********4227'
WHERE `semester` = '24级' AND `class_name` = '24计算机1班' AND `real_name` = '魏文惠' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********5413'
WHERE `semester` = '24级' AND `class_name` = '24计算机1班' AND `real_name` = '黄嘉辉' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '361***********152X'
WHERE `semester` = '24级' AND `class_name` = '24计算机1班' AND `real_name` = '黄慧珊' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********6516'
WHERE `semester` = '24级' AND `class_name` = '24计算机1班' AND `real_name` = '黎徐星' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********4816'
WHERE `semester` = '24级' AND `class_name` = '24计算机2班' AND `real_name` = '付高健' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********0849'
WHERE `semester` = '24级' AND `class_name` = '24计算机2班' AND `real_name` = '何邱诗芸' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********0029'
WHERE `semester` = '24级' AND `class_name` = '24计算机2班' AND `real_name` = '侯晨曦' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '500***********7813'
WHERE `semester` = '24级' AND `class_name` = '24计算机2班' AND `real_name` = '刘雨帆' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********3222'
WHERE `semester` = '24级' AND `class_name` = '24计算机2班' AND `real_name` = '叶子妍' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********1021'
WHERE `semester` = '24级' AND `class_name` = '24计算机2班' AND `real_name` = '叶梦阳' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********2628'
WHERE `semester` = '24级' AND `class_name` = '24计算机2班' AND `real_name` = '吴星娱' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********4715'
WHERE `semester` = '24级' AND `class_name` = '24计算机2班' AND `real_name` = '周佳一' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********1015'
WHERE `semester` = '24级' AND `class_name` = '24计算机2班' AND `real_name` = '周子阳' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********3612'
WHERE `semester` = '24级' AND `class_name` = '24计算机2班' AND `real_name` = '周悠江' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********0846'
WHERE `semester` = '24级' AND `class_name` = '24计算机2班' AND `real_name` = '唐子怡' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********6148'
WHERE `semester` = '24级' AND `class_name` = '24计算机2班' AND `real_name` = '姜钰煊' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '361***********5017'
WHERE `semester` = '24级' AND `class_name` = '24计算机2班' AND `real_name` = '宋佳乐' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********1043'
WHERE `semester` = '24级' AND `class_name` = '24计算机2班' AND `real_name` = '张思怡' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********6821'
WHERE `semester` = '24级' AND `class_name` = '24计算机2班' AND `real_name` = '张杨莉' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********5011'
WHERE `semester` = '24级' AND `class_name` = '24计算机2班' AND `real_name` = '徐宇帆' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '361***********5010'
WHERE `semester` = '24级' AND `class_name` = '24计算机2班' AND `real_name` = '徐杰' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********4237'
WHERE `semester` = '24级' AND `class_name` = '24计算机2班' AND `real_name` = '徐耀华' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********3705'
WHERE `semester` = '24级' AND `class_name` = '24计算机2班' AND `real_name` = '徐馨恬' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '361***********913X'
WHERE `semester` = '24级' AND `class_name` = '24计算机2班' AND `real_name` = '李东杰' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********6523'
WHERE `semester` = '24级' AND `class_name` = '24计算机2班' AND `real_name` = '李媛婧' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********1012'
WHERE `semester` = '24级' AND `class_name` = '24计算机2班' AND `real_name` = '江俊龙' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********4242'
WHERE `semester` = '24级' AND `class_name` = '24计算机2班' AND `real_name` = '江子怡' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '361***********1215'
WHERE `semester` = '24级' AND `class_name` = '24计算机2班' AND `real_name` = '汪灿' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********6554'
WHERE `semester` = '24级' AND `class_name` = '24计算机2班' AND `real_name` = '潘子豪' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********5028'
WHERE `semester` = '24级' AND `class_name` = '24计算机2班' AND `real_name` = '熊诗琪' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********6814'
WHERE `semester` = '24级' AND `class_name` = '24计算机2班' AND `real_name` = '王仕超' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********6849'
WHERE `semester` = '24级' AND `class_name` = '24计算机2班' AND `real_name` = '琚晨逍' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********1368'
WHERE `semester` = '24级' AND `class_name` = '24计算机2班' AND `real_name` = '祝紫蕙' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********133X'
WHERE `semester` = '24级' AND `class_name` = '24计算机2班' AND `real_name` = '程宇涵' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********2292'
WHERE `semester` = '24级' AND `class_name` = '24计算机2班' AND `real_name` = '童子骜' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********6522'
WHERE `semester` = '24级' AND `class_name` = '24计算机2班' AND `real_name` = '肖静如' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********7012'
WHERE `semester` = '24级' AND `class_name` = '24计算机2班' AND `real_name` = '胡垚晶' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********6817'
WHERE `semester` = '24级' AND `class_name` = '24计算机2班' AND `real_name` = '葛映涛' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********4232'
WHERE `semester` = '24级' AND `class_name` = '24计算机2班' AND `real_name` = '邓宇浩' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********0823'
WHERE `semester` = '24级' AND `class_name` = '24计算机2班' AND `real_name` = '郑思琦' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********2027'
WHERE `semester` = '24级' AND `class_name` = '24计算机2班' AND `real_name` = '陈娅芯' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********4214'
WHERE `semester` = '24级' AND `class_name` = '24计算机2班' AND `real_name` = '陈致远' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********612X'
WHERE `semester` = '24级' AND `class_name` = '24计算机2班' AND `real_name` = '饶善美' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********171X'
WHERE `semester` = '24级' AND `class_name` = '24计算机2班' AND `real_name` = '黄伊昊' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '341***********1037'
WHERE `semester` = '24级' AND `class_name` = '24计算机3班' AND `real_name` = '刁永鑫' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '341***********7619'
WHERE `semester` = '24级' AND `class_name` = '24计算机3班' AND `real_name` = '孙义涵' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********6116'
WHERE `semester` = '24级' AND `class_name` = '24计算机3班' AND `real_name` = '张威' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '361***********0319'
WHERE `semester` = '24级' AND `class_name` = '24计算机3班' AND `real_name` = '徐浩南' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********7312'
WHERE `semester` = '24级' AND `class_name` = '24计算机3班' AND `real_name` = '林振南' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********1214'
WHERE `semester` = '24级' AND `class_name` = '24计算机3班' AND `real_name` = '熊博文' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '360***********4217'
WHERE `semester` = '24级' AND `class_name` = '24计算机3班' AND `real_name` = '祝文豪' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '361***********1755'
WHERE `semester` = '24级' AND `class_name` = '24计算机3班' AND `real_name` = '程俊豪' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '361***********2915'
WHERE `semester` = '24级' AND `class_name` = '24计算机3班' AND `real_name` = '邓立涛' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
UPDATE `student_roster` SET `id_card_mask` = '362***********7852'
WHERE `semester` = '24级' AND `class_name` = '24计算机3班' AND `real_name` = '陈潇' AND (`id_card_mask` IS NULL OR `id_card_mask` = '');
