package fun.wsss.web.roster.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import fun.wsss.web.roster.entity.SchoolClass;
import fun.wsss.web.roster.entity.StudentRoster;
import fun.wsss.web.roster.mapper.SchoolClassMapper;
import fun.wsss.web.roster.mapper.StudentRosterMapper;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 班级名单服务（v1.10）
 *
 * <p>设计原则：班级由学校统一提供（Excel/CSV 导入或手工新增），
 * 花名册补录学生时只能从名单里选，避免「23化工工艺2班」「23化工工艺二班」这类
 * 同一班级多种写法导致考勤、报表统计口径分裂。
 *
 * @author backend-dev（jxty-club-app v1.10）
 */
@Service
public class SchoolClassService {

    private final SchoolClassMapper schoolClassMapper;
    private final StudentRosterMapper studentRosterMapper;
    private final RosterCascadeService rosterCascadeService;

    public SchoolClassService(SchoolClassMapper schoolClassMapper,
                              StudentRosterMapper studentRosterMapper,
                              RosterCascadeService rosterCascadeService) {
        this.schoolClassMapper = schoolClassMapper;
        this.studentRosterMapper = studentRosterMapper;
        this.rosterCascadeService = rosterCascadeService;
    }

    /**
     * 年级列表（班级名单视角，用于班级名单维护 / 补录学生）
     *
     * @return 年级统计
     */
    public List<Map<String, Object>> grades() {
        return grades(false);
    }

    /**
     * 年级列表
     *
     * <p>v1.10.2：默认改为**学生花名册视角**——只列出花名册里真实存在的年级，
     * 人数实时统计。之前只读 school_class，清空花名册后仍然显示 23/24/25 级
     * 这些「死」的年级，导入 26 级也不会出现，管理员以为筛选器坏了。
     *
     * @param rosterOnly true=只看花名册实际年级（筛选器用）；false=班级名单维护的年级（含 0 人）
     * @return 年级统计
     */
    public List<Map<String, Object>> grades(boolean rosterOnly) {
        if (rosterOnly) {
            return gradesFromRoster();
        }
        List<SchoolClass> classes = schoolClassMapper.selectList(
                new QueryWrapper<SchoolClass>().orderByDesc("grade").orderByAsc("name"));
        Map<String, Map<String, Object>> byGrade = new LinkedHashMap<>();
        for (SchoolClass item : classes) {
            Map<String, Object> row = byGrade.computeIfAbsent(item.getGrade(), grade -> {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("grade", grade);
                m.put("classCount", 0);
                m.put("studentCount", countStudents(grade, null));
                return m;
            });
            row.put("classCount", ((Number) row.get("classCount")).intValue() + 1);
        }
        return new ArrayList<>(byGrade.values());
    }

    /**
     * 从 student_roster 实时聚合年级（年级、班级数、在册人数）
     *
     * @return 年级统计，按年级倒序
     */
    private List<Map<String, Object>> gradesFromRoster() {
        QueryWrapper<StudentRoster> query = new QueryWrapper<>();
        query.select("semester AS g", "COUNT(*) AS c", "COUNT(DISTINCT class_name) AS cc")
                .eq("status", 1)
                .isNotNull("semester")
                .ne("semester", "")
                .groupBy("semester");
        List<Map<String, Object>> rows = studentRosterMapper.selectMaps(query);
        List<Map<String, Object>> result = new ArrayList<>();
        for (Map<String, Object> row : rows) {
            String grade = stringOf(row, "g");
            if (grade == null || grade.isBlank()) {
                continue;
            }
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("grade", grade);
            item.put("classCount", numberOf(row, "cc"));
            item.put("studentCount", numberOf(row, "c"));
            result.add(item);
        }
        result.sort((a, b) -> String.valueOf(b.get("grade")).compareTo(String.valueOf(a.get("grade"))));
        return result;
    }

    /** 聚合结果取字段：H2 会把别名转小写，MySQL 保留原样，忽略大小写取值 */
    private static String stringOf(Map<String, Object> row, String key) {
        for (Map.Entry<String, Object> entry : row.entrySet()) {
            if (entry.getKey() != null && entry.getKey().equalsIgnoreCase(key)) {
                return entry.getValue() == null ? null : String.valueOf(entry.getValue());
            }
        }
        return null;
    }

    private static long numberOf(Map<String, Object> row, String key) {
        for (Map.Entry<String, Object> entry : row.entrySet()) {
            if (entry.getKey() != null && entry.getKey().equalsIgnoreCase(key)) {
                return entry.getValue() instanceof Number number ? number.longValue() : 0L;
            }
        }
        return 0L;
    }

    /**
     * 某年级的班级列表（含在册人数）
     *
     * @param grade 年级，空表示全部
     * @return 班级列表
     */
    public List<SchoolClass> listByGrade(String grade) {
        QueryWrapper<SchoolClass> query = new QueryWrapper<>();
        query.lambda()
                .eq(grade != null && !grade.isBlank(), SchoolClass::getGrade, grade == null ? null : grade.trim())
                .orderByAsc(SchoolClass::getGrade)
                .orderByAsc(SchoolClass::getName);
        List<SchoolClass> list = schoolClassMapper.selectList(query);
        for (SchoolClass item : list) {
            item.setStudentCount(countStudents(item.getGrade(), item.getName()));
        }
        return list;
    }

    /**
     * 新增班级
     *
     * @param grade 年级
     * @param name  班级全称
     * @return 新增的班级
     */
    @Transactional(rollbackFor = Exception.class)
    public SchoolClass create(String grade, String name) {
        String gradeFinal = requireGrade(grade);
        String nameFinal = requireName(name);
        if (exists(gradeFinal, nameFinal)) {
            throw new IllegalArgumentException("该年级下已存在班级「" + nameFinal + "」");
        }
        SchoolClass entity = new SchoolClass();
        entity.setGrade(gradeFinal);
        entity.setName(nameFinal);
        entity.setSort(0);
        entity.setStatus(1);
        entity.setCreateTime(new Date());
        schoolClassMapper.insert(entity);
        return entity;
    }

    /**
     * 修改班级（年级 / 名称）
     *
     * @param id    班级ID
     * @param grade 新年级（可空表示不改）
     * @param name  新名称（可空表示不改）
     * @return 修改后的班级
     */
    @Transactional(rollbackFor = Exception.class)
    public SchoolClass update(Long id, String grade, String name) {
        SchoolClass entity = schoolClassMapper.selectById(id);
        if (entity == null) {
            throw new IllegalArgumentException("班级不存在");
        }
        String gradeFinal = grade == null || grade.isBlank() ? entity.getGrade() : requireGrade(grade);
        String nameFinal = name == null || name.isBlank() ? entity.getName() : requireName(name);
        if ((!gradeFinal.equals(entity.getGrade()) || !nameFinal.equals(entity.getName()))
                && exists(gradeFinal, nameFinal)) {
            throw new IllegalArgumentException("该年级下已存在班级「" + nameFinal + "」");
        }
        // 同步花名册里的历史数据，避免改名后班级与学生脱节
        if (!nameFinal.equals(entity.getName()) || !gradeFinal.equals(entity.getGrade())) {
            StudentRoster patch = new StudentRoster();
            patch.setClassName(nameFinal);
            patch.setSemester(gradeFinal);
            studentRosterMapper.update(patch, new QueryWrapper<StudentRoster>()
                    .lambda()
                    .eq(StudentRoster::getSemester, entity.getGrade())
                    .eq(StudentRoster::getClassName, entity.getName()));
        }
        entity.setGrade(gradeFinal);
        entity.setName(nameFinal);
        schoolClassMapper.updateById(entity);
        return entity;
    }

    /**
     * 删除班级（该班还有学生时拒绝，避免花名册出现孤儿班级）
     *
     * @param id 班级ID
     */
    @Transactional(rollbackFor = Exception.class)
    public void delete(Long id) {
        SchoolClass entity = schoolClassMapper.selectById(id);
        if (entity == null) {
            throw new IllegalArgumentException("班级不存在");
        }
        long students = countStudents(entity.getGrade(), entity.getName());
        if (students > 0) {
            throw new IllegalArgumentException("该班还有 " + students + " 名学生，请先把学生转到其他班级或删除学生");
        }
        schoolClassMapper.deleteById(id);
    }

    /**
     * 批量删除班级（v1.11，班级名单弹窗多选删除）
     *
     * <p>与单条删除的区别：批量删除不会因为「某个班还有学生」就整批失败，
     * 而是把能删的都删掉，把删不了的连同原因一起回给前端提示。
     *
     * @param ids          班级ID列表
     * @param withStudents true 表示连该班学生一起删（含学生账号、社团关系、签到记录）；
     *                     false 表示跳过还有学生的班级
     * @return {requested, deleted, skipped:[{id,name,reason}], students}
     */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> batchDelete(List<Long> ids, boolean withStudents) {
        Map<String, Object> result = new LinkedHashMap<>();
        List<Map<String, Object>> skipped = new ArrayList<>();
        int deleted = 0;
        int students = 0;
        if (ids == null || ids.isEmpty()) {
            result.put("requested", 0);
            result.put("deleted", 0);
            result.put("skipped", skipped);
            result.put("students", 0);
            return result;
        }
        List<Long> unique = new ArrayList<>(new LinkedHashSet<>(ids));
        for (Long id : unique) {
            SchoolClass entity = id == null ? null : schoolClassMapper.selectById(id);
            if (entity == null) {
                skipped.add(skipItem(id, "", "班级不存在或已被删除"));
                continue;
            }
            long count = countStudents(entity.getGrade(), entity.getName());
            if (count > 0 && !withStudents) {
                skipped.add(skipItem(id, entity.getName(), "该班还有 " + count + " 名学生"));
                continue;
            }
            if (count > 0) {
                students += deleteStudentsOf(entity.getGrade(), entity.getName());
            }
            schoolClassMapper.deleteById(id);
            deleted++;
        }
        result.put("requested", unique.size());
        result.put("deleted", deleted);
        result.put("skipped", skipped);
        result.put("students", students);
        return result;
    }

    /**
     * 删除某班的全部学生（含账号、社团关系、签到记录）
     *
     * @return 删除的学生数
     */
    private int deleteStudentsOf(String grade, String className) {
        QueryWrapper<StudentRoster> query = new QueryWrapper<>();
        query.lambda()
                .eq(StudentRoster::getSemester, grade)
                .eq(StudentRoster::getClassName, className);
        List<Long> rosterIds = new ArrayList<>();
        for (StudentRoster roster : studentRosterMapper.selectList(query)) {
            rosterIds.add(roster.getId());
        }
        if (rosterIds.isEmpty()) {
            return 0;
        }
        Map<String, Object> stats = rosterCascadeService.deleteStudents(rosterIds);
        Object removed = stats.get("roster");
        return removed instanceof Number number ? number.intValue() : 0;
    }

    private Map<String, Object> skipItem(Long id, String name, String reason) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("id", id);
        item.put("name", name);
        item.put("reason", reason);
        return item;
    }

    /**
     * 批量导入班级名单（Excel / CSV）
     *
     * <p>表格里只要有班级名即可，列顺序不限；年级优先按班级名前两位推断，
     * 推断不出时用页面选择的年级兜底。
     *
     * @param file  上传文件
     * @param grade 兜底年级
     * @return {created, skipped, errors, classes}
     */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> importClasses(MultipartFile file, String grade) {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("请先选择要导入的班级名单文件");
        }
        String fallback = grade == null || grade.isBlank() ? null : requireGrade(grade);
        List<String> raw = readNames(file);
        if (raw.isEmpty()) {
            throw new IllegalArgumentException("文件里没有读到班级名称，请确认第一列或任意一列写的是班级全称");
        }
        int created = 0;
        int skipped = 0;
        List<String> errors = new ArrayList<>();
        List<String> createdNames = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();
        for (String text : raw) {
            String name = cleanName(text);
            if (name == null) {
                continue;
            }
            if (!seen.add(name)) {
                skipped++;
                continue;
            }
            String gradeFinal = guessGrade(name);
            if (gradeFinal == null) {
                gradeFinal = fallback;
            }
            if (gradeFinal == null) {
                errors.add(name + "：无法判断年级，请在页面上先选择年级再导入");
                continue;
            }
            if (exists(gradeFinal, name)) {
                skipped++;
                continue;
            }
            SchoolClass entity = new SchoolClass();
            entity.setGrade(gradeFinal);
            entity.setName(name);
            entity.setSort(0);
            entity.setStatus(1);
            entity.setCreateTime(new Date());
            schoolClassMapper.insert(entity);
            created++;
            createdNames.add(gradeFinal + " · " + name);
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("created", created);
        data.put("skipped", skipped);
        data.put("errors", errors);
        data.put("classes", createdNames);
        return data;
    }

    /**
     * 花名册导入时自动登记班级（导入的表格本身就是学校名单，比手工登记更权威）
     *
     * @param grade 年级
     * @param name  班级名
     */
    public void ensureRegistered(String grade, String name) {
        if (grade == null || grade.isBlank() || name == null || name.isBlank()) {
            return;
        }
        if (exists(grade, name)) {
            return;
        }
        SchoolClass entity = new SchoolClass();
        entity.setGrade(grade);
        entity.setName(name);
        entity.setSort(0);
        entity.setStatus(1);
        entity.setCreateTime(new Date());
        schoolClassMapper.insert(entity);
    }

    /**
     * 校验班级是否在名单里（补录学生用）
     *
     * @param grade 年级
     * @param name  班级
     * @return true 表示合法
     */
    public boolean isRegistered(String grade, String name) {
        return exists(grade, name);
    }

    /**
     * 该年级是否已维护班级名单
     *
     * @param grade 年级
     * @return true 表示有名单，补录学生时必须从名单里选
     */
    public boolean hasClasses(String grade) {
        if (grade == null || grade.isBlank()) {
            return false;
        }
        QueryWrapper<SchoolClass> query = new QueryWrapper<>();
        query.lambda().eq(SchoolClass::getGrade, grade.trim()).eq(SchoolClass::getStatus, 1);
        return schoolClassMapper.selectCount(query) > 0;
    }

    /**
     * 年级推导：23化工工艺2班 → 23级
     *
     * @param className 班级名
     * @return 年级，无法推断返回 null
     */
    public static String guessGrade(String className) {
        if (className == null) {
            return null;
        }
        String text = className.trim();
        if (text.length() < 2) {
            return null;
        }
        String head = text.substring(0, 2);
        if (!head.chars().allMatch(Character::isDigit)) {
            return null;
        }
        int year = Integer.parseInt(head);
        if (year < 15 || year > 35) {
            return null;
        }
        return head + "级";
    }

    /* ===================== 内部工具 ===================== */

    private long countStudents(String grade, String className) {
        QueryWrapper<StudentRoster> query = new QueryWrapper<>();
        query.lambda()
                .eq(StudentRoster::getSemester, grade)
                .eq(className != null, StudentRoster::getClassName, className)
                .eq(StudentRoster::getStatus, 1);
        return studentRosterMapper.selectCount(query);
    }

    private boolean exists(String grade, String name) {
        QueryWrapper<SchoolClass> query = new QueryWrapper<>();
        query.lambda().eq(SchoolClass::getGrade, grade).eq(SchoolClass::getName, name);
        return schoolClassMapper.selectCount(query) > 0;
    }

    private String requireGrade(String grade) {
        String value = grade == null ? "" : grade.trim();
        if (value.isEmpty()) {
            throw new IllegalArgumentException("请先选择年级");
        }
        if (value.length() > 20) {
            throw new IllegalArgumentException("年级名称太长了");
        }
        return value;
    }

    private String requireName(String name) {
        String value = name == null ? "" : name.trim();
        if (value.isEmpty()) {
            throw new IllegalArgumentException("班级名称不能为空");
        }
        if (value.length() < 2 || value.length() > 60) {
            throw new IllegalArgumentException("班级名称长度应在 2-60 个字符之间");
        }
        return value;
    }

    /** 清洗单元格文本：去空白、过滤表头与说明行 */
    private String cleanName(String text) {
        if (text == null) {
            return null;
        }
        String value = text.replace("\u00A0", " ").trim().replaceAll("\\s+", "");
        if (value.length() < 2 || value.length() > 60) {
            return null;
        }
        if (value.contains("班级") || value.contains("年级") || value.contains("序号")
                || value.contains("说明") || value.contains("班主任")) {
            return null;
        }
        return value;
    }

    /** 读取 xlsx/xls/csv 中的全部单元格文本，交给 cleanName 过滤班级名 */
    private List<String> readNames(MultipartFile file) {
        String filename = file.getOriginalFilename() == null ? "" : file.getOriginalFilename().toLowerCase();
        try {
            if (filename.endsWith(".csv") || filename.endsWith(".txt")) {
                return readCsv(file);
            }
            List<String> result = new ArrayList<>();
            try (Workbook workbook = WorkbookFactory.create(file.getInputStream())) {
                DataFormatter formatter = new DataFormatter();
                for (int s = 0; s < workbook.getNumberOfSheets(); s++) {
                    Sheet sheet = workbook.getSheetAt(s);
                    for (Row row : sheet) {
                        for (Cell cell : row) {
                            String text = formatter.formatCellValue(cell);
                            if (text != null && !text.isBlank()) {
                                result.add(text.trim());
                            }
                        }
                    }
                }
            }
            return result;
        } catch (Exception e) {
            throw new IllegalArgumentException("文件解析失败：" + e.getMessage());
        }
    }

    private List<String> readCsv(MultipartFile file) {
        List<String> result = new ArrayList<>();
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(file.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                line = line.replace("\uFEFF", "");
                for (String part : line.split(",|;|\\t")) {
                    if (!part.isBlank()) {
                        result.add(part.trim());
                    }
                }
            }
        } catch (Exception e) {
            throw new IllegalArgumentException("CSV 解析失败：" + e.getMessage());
        }
        return result;
    }
}
