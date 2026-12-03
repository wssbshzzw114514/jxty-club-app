package fun.wsss.web.roster.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import fun.wsss.web.roster.entity.StudentRoster;
import fun.wsss.web.roster.mapper.StudentRosterMapper;
import fun.wsss.web.roster.util.RosterUtils;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.BufferedReader;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * 花名册导入服务
 *
 * <p>支持 .xlsx（poi-ooxml）与 .csv 两种模板，列：班级/姓名/身份证号/手机号/性别
 * （性别可选，缺列不影响导入）。逐行校验并返回错误明细；身份证号只存 SHA-256 哈希，
 * 日志严禁打印原始身份证号；身份证与手机号均可留空（真实名单常有缺失），
 * 填写时手机号同学期唯一。
 *
 * @author backend-dev（jxty-club-app 阶段2 / v1.6 支持性别与可空字段）
 */
@Service
public class RosterImportService {

    /** 身份证号基本格式：18 位，末位可为 X */
    private static final Pattern ID_CARD_PATTERN = Pattern.compile("^\\d{17}[\\dXx]$");

    /** 手机号基本格式：11 位，1 开头 */
    private static final Pattern PHONE_PATTERN = Pattern.compile("^1\\d{10}$");

    private final StudentRosterMapper studentRosterMapper;

    public RosterImportService(StudentRosterMapper studentRosterMapper) {
        this.studentRosterMapper = studentRosterMapper;
    }

    /**
     * 导入结果：总数/成功/失败/错误明细
     */
    public static class ImportResult {
        public int total;
        public int success;
        public int failed;
        public List<Map<String, Object>> errors = new ArrayList<>();

        public Map<String, Object> toMap() {
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("total", total);
            data.put("success", success);
            data.put("failed", failed);
            data.put("errors", errors);
            return data;
        }
    }

    /**
     * 解析并导入花名册文件
     *
     * @param file     multipart 文件（.xlsx/.csv）
     * @param mode     replace-按学期重建 / append-增量追加
     * @param semester 学期（为空取当前学年学期）
     * @return 导入统计
     */
    public ImportResult importFile(MultipartFile file, String mode, String semester) {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("导入文件不能为空");
        }
        String semesterFinal = (semester == null || semester.isBlank())
                ? RosterUtils.currentSemester() : semester.trim();
        boolean replace = "replace".equalsIgnoreCase(mode);
        if (mode != null && !mode.isBlank() && !replace && !"append".equalsIgnoreCase(mode)) {
            throw new IllegalArgumentException("mode 只能是 replace 或 append");
        }

        String filename = file.getOriginalFilename() == null ? "" : file.getOriginalFilename().toLowerCase();
        List<String[]> rows;
        if (filename.endsWith(".csv")) {
            rows = parseCsv(file);
        } else if (filename.endsWith(".xlsx")) {
            rows = parseXlsx(file);
        } else {
            throw new IllegalArgumentException("仅支持 .xlsx 或 .csv 文件");
        }
        if (rows.isEmpty()) {
            throw new IllegalArgumentException("文件中没有可导入的数据行");
        }

        ImportResult result = new ImportResult();
        result.total = rows.size();

        if (replace) {
            QueryWrapper<StudentRoster> delete = new QueryWrapper<>();
            delete.lambda().eq(StudentRoster::getSemester, semesterFinal);
            studentRosterMapper.delete(delete);
        }

        Date now = new Date();
        for (String[] row : rows) {
            String className = row[0] == null ? "" : row[0].trim();
            String realName = row[1] == null ? "" : row[1].trim();
            String idCard = row[2] == null ? "" : row[2].trim();
            String phone = row[3] == null ? "" : row[3].trim();
            String gender = row[4] == null ? "" : row[4].trim();
            int rowNo = parseRowNo(row.length > 5 ? row[5] : null);

            String error = validate(className, realName, idCard, phone);
            if (error != null) {
                addError(result, rowNo, error);
                continue;
            }

            // 同学期同班级同姓名唯一（与 DB 唯一约束一致的预检，报错信息更友好）
            QueryWrapper<StudentRoster> nameCheck = new QueryWrapper<>();
            nameCheck.lambda()
                    .eq(StudentRoster::getSemester, semesterFinal)
                    .eq(StudentRoster::getClassName, className)
                    .eq(StudentRoster::getRealName, realName);
            if (studentRosterMapper.selectCount(nameCheck) > 0) {
                addError(result, rowNo, "该学期下已存在相同班级姓名的学生");
                continue;
            }

            // 手机号同学期唯一（身份识别关键字段，仅在填写时校验）
            if (!phone.isEmpty()) {
                QueryWrapper<StudentRoster> phoneCheck = new QueryWrapper<>();
                phoneCheck.lambda()
                        .eq(StudentRoster::getSemester, semesterFinal)
                        .eq(StudentRoster::getPhone, phone);
                if (studentRosterMapper.selectCount(phoneCheck) > 0) {
                    addError(result, rowNo, "手机号已存在");
                    continue;
                }
            }

            StudentRoster roster = new StudentRoster();
            roster.setSemester(semesterFinal);
            roster.setClassName(className);
            roster.setRealName(realName);
            roster.setGender(normalizeGender(gender));
            roster.setIdCardHash(idCard.isEmpty()
                    ? "pending" : RosterUtils.hashIdCard(idCard));
            roster.setPhone(phone.isEmpty() ? null : phone);
            roster.setStatus(1);
            roster.setCreateTime(now);
            roster.setUpdateTime(now);
            try {
                studentRosterMapper.insert(roster);
                result.success++;
            } catch (DuplicateKeyException e) {
                // 同学期同班级同姓名唯一约束：增量导入时视为已存在
                addError(result, rowNo, "该学期下已存在相同班级姓名的学生");
            }
        }
        return result;
    }

    private int parseRowNo(String text) {
        if (text == null || text.isBlank()) {
            return 0;
        }
        try {
            return Integer.parseInt(text.trim());
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private String normalizeGender(String gender) {
        if (gender == null || gender.isBlank()) {
            return null;
        }
        if (gender.contains("男")) {
            return "男";
        }
        if (gender.contains("女")) {
            return "女";
        }
        return gender.trim();
    }

    private String validate(String className, String realName, String idCard, String phone) {
        if (className.isEmpty()) {
            return "班级不能为空";
        }
        if (realName.isEmpty()) {
            return "姓名不能为空";
        }
        if (!idCard.isEmpty() && !ID_CARD_PATTERN.matcher(idCard).matches()) {
            return "身份证号格式不正确";
        }
        if (!phone.isEmpty() && !PHONE_PATTERN.matcher(phone).matches()) {
            return "手机号格式不正确";
        }
        return null;
    }

    private void addError(ImportResult result, int rowNo, String msg) {
        result.failed++;
        Map<String, Object> error = new LinkedHashMap<>();
        error.put("row", rowNo);
        error.put("msg", msg);
        result.errors.add(error);
    }

    /**
     * 解析 CSV（默认 UTF-8；若出现解码替换字符则回退 GBK，兼容 Excel 另存的 ANSI 文件）
     */
    private List<String[]> parseCsv(MultipartFile file) {
        try {
            byte[] bytes = file.getBytes();
            String content = new String(bytes, java.nio.charset.StandardCharsets.UTF_8);
            if (content.indexOf('\uFFFD') >= 0) {
                content = new String(bytes, java.nio.charset.Charset.forName("GBK"));
            }
            try (BufferedReader reader = new BufferedReader(new java.io.StringReader(content))) {
                return readRows(reader);
            }
        } catch (IllegalArgumentException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalArgumentException("CSV 文件解析失败：" + e.getMessage());
        }
    }

    private List<String[]> readRows(BufferedReader reader) throws java.io.IOException {
        List<String[]> rows = new ArrayList<>();
        String line;
        int rowNo = 0;
        boolean first = true;
        while ((line = reader.readLine()) != null) {
            rowNo++;
            // 去掉 UTF-8 BOM
            if (first && line.startsWith("\uFEFF")) {
                line = line.substring(1);
            }
            first = false;
            if (line.isBlank()) {
                continue;
            }
            String[] cells = line.split(",", -1);
            String className = cells.length > 0 ? cells[0].trim().replace("\"", "") : "";
            String realName = cells.length > 1 ? cells[1].trim().replace("\"", "") : "";
            String idCard = cells.length > 2 ? cells[2].trim().replace("\"", "") : "";
            String phone = cells.length > 3 ? cells[3].trim().replace("\"", "") : "";
            String gender = cells.length > 4 ? cells[4].trim().replace("\"", "") : "";
            if (isHeader(className, realName)) {
                continue;
            }
            rows.add(new String[]{className, realName, idCard, phone, gender, String.valueOf(rowNo)});
        }
        return rows;
    }

    /**
     * 解析 xlsx 第一个工作表（第一行若是表头则跳过）
     */
    private List<String[]> parseXlsx(MultipartFile file) {
        List<String[]> rows = new ArrayList<>();
        try (XSSFWorkbook workbook = new XSSFWorkbook(file.getInputStream())) {
            XSSFSheet sheet = workbook.getSheetAt(0);
            if (sheet == null) {
                return rows;
            }
            int rowNo = 0;
            for (Row row : sheet) {
                rowNo++;
                String className = readCell(row.getCell(0));
                String realName = readCell(row.getCell(1));
                String idCard = readCell(row.getCell(2));
                String phone = readCell(row.getCell(3));
                String gender = readCell(row.getCell(4));
                if (className.isEmpty() && realName.isEmpty() && idCard.isEmpty()) {
                    continue;
                }
                if (rowNo == 1 && isHeader(className, realName)) {
                    continue;
                }
                rows.add(new String[]{className, realName, idCard, phone, gender, String.valueOf(rowNo)});
            }
        } catch (IllegalArgumentException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalArgumentException("Excel 文件解析失败：" + e.getMessage());
        }
        return rows;
    }

    private String readCell(Cell cell) {
        if (cell == null) {
            return "";
        }
        // DataFormatter 统一按显示文本取值，数字型身份证号单元格也不会丢精度
        return new org.apache.poi.ss.usermodel.DataFormatter().formatCellValue(cell).trim();
    }

    private boolean isHeader(String className, String realName) {
        return className.contains("班级") || realName.contains("姓名");
    }
}
