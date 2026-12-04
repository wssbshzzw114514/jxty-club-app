package fun.wsss.web.roster.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import fun.wsss.web.roster.entity.StudentRoster;
import fun.wsss.web.roster.mapper.StudentRosterMapper;
import fun.wsss.web.roster.util.RosterSheetParser;
import fun.wsss.web.roster.util.RosterUtils;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * 花名册导入服务
 *
 * <p>文件怎么读（表头在哪、哪列是姓名）交给 {@link RosterSheetParser} 智能识别；
 * 本类负责校验、判重、写库，并且支持「先预览再导入」：
 * <ol>
 *   <li><b>增量追加 append</b>：只新增，已存在的按错误明细报出来（不覆盖已有数据）；</li>
 *   <li><b>按学期重建 replace</b>：先清空该学期花名册再全量写入；</li>
 *   <li><b>按学号更新 update</b>：能匹配上的更新，匹配不上的新增（最适合每学期换一份新名单）。</li>
 * </ol>
 *
 * <p>判重顺序：学期 + 学号 → 学期 + 班级 + 姓名 → 学期 + 手机号。学号最可靠，所以排在最前。
 * 身份证号只存 SHA-256 哈希，日志与响应都不出现明文。
 *
 * @author backend-dev（jxty-club-app 阶段2 / v1.9 智能导入）
 */
@Service
public class RosterImportService {

    /** 身份证号：18 位（末位可为 X）或早期 15 位 */
    private static final Pattern ID_CARD_18 = Pattern.compile("^\\d{17}[\\dX]$");
    private static final Pattern ID_CARD_15 = Pattern.compile("^\\d{15}$");

    /** 手机号：11 位，1 开头 */
    private static final Pattern PHONE_PATTERN = Pattern.compile("^1\\d{10}$");

    private final StudentRosterMapper studentRosterMapper;
    private final SchoolClassService schoolClassService;

    public RosterImportService(StudentRosterMapper studentRosterMapper,
                               SchoolClassService schoolClassService) {
        this.studentRosterMapper = studentRosterMapper;
        this.schoolClassService = schoolClassService;
    }

    /* ===================== 结果结构 ===================== */

    /** 导入结果 */
    public static class ImportResult {
        public int total;
        public int success;
        public int failed;
        public int created;
        public int updated;
        /** 被跳过的非学生行（汇总行、分组标题行、重复表头） */
        public int ignored;
        public String semester = "";
        public String sheetName = "";
        public int sheetCount = 1;
        public int headerRowNo;
        public boolean headerFound;
        public List<String> warnings = new ArrayList<>();
        public Map<String, String> mapping = new LinkedHashMap<>();
        public List<Map<String, Object>> errors = new ArrayList<>();

        public Map<String, Object> toMap() {
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("total", total);
            data.put("success", success);
            data.put("failed", failed);
            data.put("created", created);
            data.put("updated", updated);
            data.put("ignored", ignored);
            data.put("semester", semester);
            data.put("sheetName", sheetName);
            data.put("sheetCount", sheetCount);
            data.put("headerRowNo", headerRowNo);
            data.put("headerFound", headerFound);
            data.put("mapping", mapping);
            data.put("warnings", warnings);
            data.put("errors", errors);
            return data;
        }
    }

    /** 预览结果 */
    public static class Preview {
        public int total;
        public int invalid;
        public int willCreate;
        public int willUpdate;
        public int ignored;
        public String semester = "";
        public String sheetName = "";
        public int sheetCount = 1;
        public int headerRowNo;
        public boolean headerFound;
        public String format = "";
        public List<String> warnings = new ArrayList<>();
        public Map<String, String> mapping = new LinkedHashMap<>();
        public List<Map<String, Object>> samples = new ArrayList<>();
        public List<Map<String, Object>> errors = new ArrayList<>();

        public Map<String, Object> toMap() {
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("total", total);
            data.put("invalid", invalid);
            data.put("willCreate", willCreate);
            data.put("willUpdate", willUpdate);
            data.put("ignored", ignored);
            data.put("semester", semester);
            data.put("sheetName", sheetName);
            data.put("sheetCount", sheetCount);
            data.put("headerRowNo", headerRowNo);
            data.put("headerFound", headerFound);
            data.put("format", format);
            data.put("mapping", mapping);
            data.put("warnings", warnings);
            data.put("samples", samples);
            data.put("errors", errors);
            return data;
        }
    }

    /* ===================== 预览 ===================== */

    /**
     * 预览：只解析 + 校验 + 比对库里数据，不写库
     *
     * @param file     上传文件
     * @param semester 学期（为空取当前学年学期）
     * @return 预览结果（含识别到的列映射、前 20 行样本、错误明细）
     */
    public Preview preview(MultipartFile file, String semester) {
        String semesterFinal = resolveSemester(semester);
        RosterSheetParser.Result parsed = RosterSheetParser.parse(file);
        Preview preview = new Preview();
        preview.semester = semesterFinal;
        preview.total = parsed.rows.size();
        preview.ignored = parsed.ignored;
        preview.sheetName = parsed.sheetName;
        preview.sheetCount = parsed.sheetCount;
        preview.headerRowNo = parsed.headerRowNo;
        preview.headerFound = parsed.headerFound;
        preview.format = parsed.format;
        preview.warnings.addAll(parsed.warnings);
        preview.mapping.putAll(parsed.mapping);

        Map<String, StudentRoster> byStudentNo = new HashMap<>();
        Map<String, StudentRoster> byName = new HashMap<>();
        Map<String, StudentRoster> byPhone = new HashMap<>();
        loadExisting(semesterFinal, byStudentNo, byName, byPhone);

        for (RosterSheetParser.ParsedRow row : parsed.rows) {
            String error = validate(row);
            String status;
            if (error != null) {
                preview.invalid++;
                addError(preview.errors, row, error);
                status = "错误：" + error;
            } else {
                StudentRoster existing = match(row, byStudentNo, byName, byPhone);
                if (existing == null) {
                    preview.willCreate++;
                    status = "新增";
                } else {
                    preview.willUpdate++;
                    status = "已存在（更新）";
                }
            }
            if (preview.samples.size() < 20) {
                Map<String, Object> sample = new LinkedHashMap<>();
                sample.put("row", row.rowNo);
                sample.put("studentNo", row.studentNo);
                sample.put("realName", row.realName);
                sample.put("className", row.className);
                sample.put("gender", row.gender);
                sample.put("phone", maskPhone(row.phone));
                sample.put("hasIdCard", !row.idCard.isEmpty());
                sample.put("status", status);
                preview.samples.add(sample);
            }
        }
        if (!parsed.mapping.containsKey(RosterSheetParser.F_CLASS)) {
            preview.warnings.add("没有识别到「班级」列，这些学生导入时会因缺少班级而失败。"
                    + "可以在表格第一行加上「班级」标题后重新导入。");
        }
        if (!parsed.mapping.containsKey(RosterSheetParser.F_PHONE)) {
            preview.warnings.add("没有识别到「手机号」列。手机号用于学生登录与身份识别，建议补上。");
        }
        return preview;
    }

    /* ===================== 导入 ===================== */

    /**
     * 解析并导入花名册文件
     *
     * @param file     multipart 文件
     * @param mode     append-增量追加 / replace-按学期重建 / update-按学号更新
     * @param semester 学期（为空取当前学年学期）
     * @return 导入统计
     */
    public ImportResult importFile(MultipartFile file, String mode, String semester) {
        String modeFinal = mode == null || mode.isBlank() ? "append" : mode.trim().toLowerCase();
        if (!"append".equals(modeFinal) && !"replace".equals(modeFinal) && !"update".equals(modeFinal)) {
            throw new IllegalArgumentException("导入方式只能是「增量追加」「按学期重建」或「按学号更新」");
        }
        String semesterFinal = resolveSemester(semester);
        RosterSheetParser.Result parsed = RosterSheetParser.parse(file);

        ImportResult result = new ImportResult();
        result.total = parsed.rows.size();
        result.ignored = parsed.ignored;
        result.semester = semesterFinal;
        result.sheetName = parsed.sheetName;
        result.sheetCount = parsed.sheetCount;
        result.headerRowNo = parsed.headerRowNo;
        result.headerFound = parsed.headerFound;
        result.warnings.addAll(parsed.warnings);
        result.mapping.putAll(parsed.mapping);

        boolean replace = "replace".equals(modeFinal);
        boolean update = "update".equals(modeFinal);

        if (replace) {
            QueryWrapper<StudentRoster> delete = new QueryWrapper<>();
            delete.lambda().eq(StudentRoster::getSemester, semesterFinal);
            int removed = studentRosterMapper.delete(delete);
            result.warnings.add("已清空学期 " + semesterFinal + " 的原有花名册（" + removed + " 人），本次为全量重建");
        }

        Map<String, StudentRoster> byStudentNo = new HashMap<>();
        Map<String, StudentRoster> byName = new HashMap<>();
        Map<String, StudentRoster> byPhone = new HashMap<>();
        if (!replace) {
            loadExisting(semesterFinal, byStudentNo, byName, byPhone);
        }

        // 同一份文件里重复出现的学生，只按第一次处理，避免自己把自己判重
        Map<String, Integer> seenStudentNo = new HashMap<>();
        Map<String, Integer> seenName = new HashMap<>();
        Map<String, Integer> seenPhone = new HashMap<>();

        Date now = new Date();
        for (RosterSheetParser.ParsedRow row : parsed.rows) {
            String error = validate(row);
            if (error != null) {
                addError(result.errors, row, error);
                result.failed++;
                continue;
            }
            String duplicate = checkFileDuplicate(row, seenStudentNo, seenName, seenPhone);
            if (duplicate != null) {
                addError(result.errors, row, duplicate);
                result.failed++;
                continue;
            }

            StudentRoster existing = replace ? null : match(row, byStudentNo, byName, byPhone);
            if (existing != null && !update) {
                addError(result.errors, row, existingMessage(row, existing));
                result.failed++;
                continue;
            }

            StudentRoster target = existing == null ? new StudentRoster() : existing;
            boolean isNew = existing == null;
            applyRow(target, row, semesterFinal, now);
            // v1.10：导入的班级自动登记进班级名单（学校名单本身就是权威来源）
            try {
                schoolClassService.ensureRegistered(semesterFinal, row.className);
            } catch (Exception ignore) {
                // 班级登记失败不影响学生导入
            }
            try {
                if (isNew) {
                    studentRosterMapper.insert(target);
                    result.created++;
                    result.success++;
                    remember(target, byStudentNo, byName, byPhone);
                } else {
                    studentRosterMapper.updateById(target);
                    result.updated++;
                    result.success++;
                }
            } catch (DuplicateKeyException e) {
                addError(result.errors, row, "该学期下已存在相同班级姓名的学生");
                result.failed++;
            }
        }
        return result;
    }

    /* ===================== 内部实现 ===================== */

    private String resolveSemester(String semester) {
        return semester == null || semester.isBlank() ? RosterUtils.currentGrade() : semester.trim();
    }

    /** 一次性把该学期现有花名册读进内存，避免几千行逐行查库 */
    private void loadExisting(String semester, Map<String, StudentRoster> byStudentNo,
                              Map<String, StudentRoster> byName, Map<String, StudentRoster> byPhone) {
        QueryWrapper<StudentRoster> query = new QueryWrapper<>();
        query.lambda().eq(StudentRoster::getSemester, semester);
        for (StudentRoster roster : studentRosterMapper.selectList(query)) {
            remember(roster, byStudentNo, byName, byPhone);
        }
    }

    private void remember(StudentRoster roster, Map<String, StudentRoster> byStudentNo,
                          Map<String, StudentRoster> byName, Map<String, StudentRoster> byPhone) {
        if (roster.getStudentNo() != null && !roster.getStudentNo().isBlank()) {
            byStudentNo.putIfAbsent(roster.getStudentNo().trim(), roster);
        }
        byName.putIfAbsent(nameKey(roster.getClassName(), roster.getRealName()), roster);
        if (roster.getPhone() != null && !roster.getPhone().isBlank()) {
            byPhone.putIfAbsent(roster.getPhone().trim(), roster);
        }
    }

    private static String nameKey(String className, String realName) {
        return (className == null ? "" : className.trim()) + "|" + (realName == null ? "" : realName.trim());
    }

    /** 按「学号 → 班级+姓名 → 手机号」的顺序匹配已有记录 */
    private StudentRoster match(RosterSheetParser.ParsedRow row,
                                Map<String, StudentRoster> byStudentNo,
                                Map<String, StudentRoster> byName,
                                Map<String, StudentRoster> byPhone) {
        if (!row.studentNo.isEmpty()) {
            StudentRoster hit = byStudentNo.get(row.studentNo);
            if (hit != null) {
                return hit;
            }
        }
        StudentRoster byNameHit = byName.get(nameKey(row.className, row.realName));
        if (byNameHit != null) {
            return byNameHit;
        }
        if (!row.phone.isEmpty()) {
            return byPhone.get(row.phone);
        }
        return null;
    }

    /** 已存在时给出的中文说明（说清是靠什么判重的，老师才知道该怎么改） */
    private String existingMessage(RosterSheetParser.ParsedRow row, StudentRoster existing) {
        if (!row.studentNo.isEmpty() && row.studentNo.equals(existing.getStudentNo())) {
            return "该学期下已存在相同学号的学生";
        }
        if (row.className.equals(existing.getClassName()) && row.realName.equals(existing.getRealName())) {
            return "该学期下已存在相同班级姓名的学生";
        }
        if (!row.phone.isEmpty() && row.phone.equals(existing.getPhone())) {
            return "手机号已存在";
        }
        return "该学期下已存在相同班级姓名的学生";
    }

    private String checkFileDuplicate(RosterSheetParser.ParsedRow row,
                                      Map<String, Integer> seenStudentNo,
                                      Map<String, Integer> seenName,
                                      Map<String, Integer> seenPhone) {
        if (!row.studentNo.isEmpty()) {
            Integer first = seenStudentNo.putIfAbsent(row.studentNo, row.rowNo);
            if (first != null && first.intValue() != row.rowNo) {
                return "同一份文件里学号 " + maskStudentNo(row.studentNo) + " 重复出现（第 " + first + " 行已有）";
            }
        }
        Integer nameFirst = seenName.putIfAbsent(nameKey(row.className, row.realName), row.rowNo);
        if (nameFirst != null && nameFirst.intValue() != row.rowNo) {
            return "同一份文件里「" + row.className + " · " + row.realName + "」重复出现（第 " + nameFirst + " 行已有）";
        }
        if (!row.phone.isEmpty()) {
            Integer phoneFirst = seenPhone.putIfAbsent(row.phone, row.rowNo);
            if (phoneFirst != null && phoneFirst.intValue() != row.rowNo) {
                return "同一份文件里手机号重复出现（第 " + phoneFirst + " 行已有）";
            }
        }
        return null;
    }

    /** 把解析行写进实体（更新模式下只覆盖有值的字段，不把已有信息清空） */
    private void applyRow(StudentRoster target, RosterSheetParser.ParsedRow row, String semester, Date now) {
        target.setSemester(semester);
        target.setClassName(row.className);
        target.setRealName(row.realName);
        if (!row.studentNo.isEmpty()) {
            target.setStudentNo(row.studentNo);
        }
        if (!row.gender.isEmpty()) {
            target.setGender(row.gender);
        }
        if (!row.phone.isEmpty()) {
            target.setPhone(row.phone);
        }
        if (!row.idCard.isEmpty()) {
            target.setIdCardHash(RosterUtils.hashIdCard(row.idCard));
        } else if (target.getIdCardHash() == null || target.getIdCardHash().isBlank()) {
            // 与历史行为一致：没填身份证时写入占位，保证列非空
            target.setIdCardHash("pending");
        }
        if (target.getStatus() == null) {
            target.setStatus(1);
        }
        if (target.getCreateTime() == null) {
            target.setCreateTime(now);
        }
        target.setUpdateTime(now);
    }

    private String validate(RosterSheetParser.ParsedRow row) {
        if (row.className.isEmpty()) {
            return "班级不能为空";
        }
        if (row.realName.isEmpty()) {
            return "姓名不能为空";
        }
        if (row.studentNo.length() > 50) {
            return "学号太长了（最多 50 个字符）";
        }
        if (!row.idCard.isEmpty()
                && !ID_CARD_18.matcher(row.idCard).matches()
                && !ID_CARD_15.matcher(row.idCard).matches()) {
            return "身份证号格式不正确";
        }
        if (!row.phone.isEmpty() && !PHONE_PATTERN.matcher(row.phone).matches()) {
            return "手机号格式不正确";
        }
        return null;
    }

    private void addError(List<Map<String, Object>> errors, RosterSheetParser.ParsedRow row, String msg) {
        Map<String, Object> error = new LinkedHashMap<>();
        error.put("row", row.rowNo);
        error.put("msg", msg);
        error.put("className", row.className);
        error.put("realName", row.realName);
        error.put("studentNo", row.studentNo);
        errors.add(error);
    }

    private static String maskPhone(String phone) {
        if (phone == null || phone.length() < 7) {
            return phone == null ? "" : phone;
        }
        return phone.substring(0, 3) + "****" + phone.substring(phone.length() - 4);
    }

    private static String maskStudentNo(String studentNo) {
        if (studentNo == null || studentNo.length() <= 4) {
            return studentNo == null ? "" : studentNo;
        }
        return "***" + studentNo.substring(studentNo.length() - 4);
    }
}
