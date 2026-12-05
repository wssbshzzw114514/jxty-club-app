package fun.wsss.web.roster.util;

import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.apache.poi.ss.util.CellRangeAddress;
import org.springframework.web.multipart.MultipartFile;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.StringReader;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * 花名册「智能解析器」：把各种格式的 Excel / CSV 尽量都读出来
 *
 * <p>学校的真实花名册格式五花八门，老师并不清楚「模板」长什么样，所以这里不假设固定列顺序：
 * <ol>
 *   <li>支持 .xlsx / .xls / .csv（CSV 自动识别逗号、制表符、分号分隔与 GBK 编码）；</li>
 *   <li>多工作表时自动挑「能识别出最多字段 + 数据最多」的那一张；</li>
 *   <li>表头自动定位：在前 12 行里找同时出现「姓名」与其他已知字段的那一行；</li>
 *   <li>列名同义词映射：姓名/学生姓名、学号/学籍号、班级/行政班、手机/联系电话、身份证/证件号码…；</li>
 *   <li>兼容合并单元格（班级纵向合并时自动向下填充）；</li>
 *   <li>兼容「班级分组标题行」（整行只有一个班级名，如「计算机2401」）与「合计/制表人」等汇总行；</li>
 *   <li>找不到表头时退回「按位置猜测」，并把猜测结果作为提示返回，让用户知道读到了什么。</li>
 * </ol>
 *
 * <p>解析器只负责「读成结构化行」，校验与落库在 {@code RosterImportService}。
 *
 * @author backend-dev（jxty-club-app v1.9）
 */
public final class RosterSheetParser {

    public static final String F_NAME = "realName";
    public static final String F_STUDENT_NO = "studentNo";
    public static final String F_CLASS = "className";
    public static final String F_GENDER = "gender";
    public static final String F_ID_CARD = "idCard";
    public static final String F_PHONE = "phone";

    /** 字段 → 中文名（用于给用户展示"识别到了哪几列"） */
    public static final Map<String, String> FIELD_LABELS = new LinkedHashMap<>();

    static {
        FIELD_LABELS.put(F_NAME, "姓名");
        FIELD_LABELS.put(F_STUDENT_NO, "学号");
        FIELD_LABELS.put(F_CLASS, "班级");
        FIELD_LABELS.put(F_GENDER, "性别");
        FIELD_LABELS.put(F_ID_CARD, "身份证号");
        FIELD_LABELS.put(F_PHONE, "手机号");
    }

    /** 列名同义词（判断顺序即优先级，越具体越靠前） */
    private static final Map<String, String[]> ALIASES = new LinkedHashMap<>();

    static {
        ALIASES.put(F_NAME, new String[]{"学生姓名", "学生名称", "真实姓名", "姓 名", "姓名", "名字"});
        ALIASES.put(F_STUDENT_NO, new String[]{"学生学号", "学籍编号", "学籍号", "考生号", "考号", "学号"});
        ALIASES.put(F_CLASS, new String[]{"班级名称", "所在班级", "行政班级", "行政班", "班级全称", "教学班", "班别", "班级", "班"});
        ALIASES.put(F_GENDER, new String[]{"性别", "性 别"});
        ALIASES.put(F_ID_CARD, new String[]{"公民身份号码", "身份证号码", "身份证号", "身份证", "证件号码", "证件号"});
        ALIASES.put(F_PHONE, new String[]{"学生手机", "手机号码", "联系电话", "联系方式", "手机号", "手机", "电话"});
    }

    /** 出现这些词说明该列不是学生本人的信息，不能当同名字段用 */
    private static final Map<String, String[]> NEGATIVE_WORDS = new LinkedHashMap<>();

    static {
        NEGATIVE_WORDS.put(F_NAME, new String[]{"家长", "父亲", "母亲", "监护人", "班主任", "教师", "老师", "联系人",
                "制表", "状态", "类型", "人数", "编号", "来源"});
        NEGATIVE_WORDS.put(F_PHONE, new String[]{"家长", "父亲", "母亲", "监护人", "班主任", "教师", "老师", "家庭", "宿舍"});
        NEGATIVE_WORDS.put(F_STUDENT_NO, new String[]{"座号", "座位"});
        NEGATIVE_WORDS.put(F_CLASS, new String[]{"主任", "教师", "老师", "人数", "家长", "编号"});
    }

    /** 汇总行 / 说明行：这些行不是学生数据 */
    private static final String[] SUMMARY_WORDS = {
            "合计", "小计", "总计", "共计", "总人数", "班级人数", "制表", "统计", "备注", "说明", "填表"
    };

    private static final Pattern DIGITS = Pattern.compile("^\\d+$");
    private static final Pattern PHONE_CHARS = Pattern.compile("[^0-9+]");
    /** 像中文姓名：2-6 个汉字（允许末尾带 1 位数字，用于"王思彤2"这类同名区分） */
    private static final Pattern NAME_LIKE = Pattern.compile("^[\\u4e00-\\u9fa5·]{2,6}\\d?$");
    /** 像身份证号：18 位（末位可为 X）或 15 位 */
    private static final Pattern ID_LIKE = Pattern.compile("^(\\d{17}[\\dXx]|\\d{15})$");
    /** 像手机号 */
    private static final Pattern PHONE_LIKE = Pattern.compile("^1[3-9]\\d{9}$");
    private static final Pattern HAN = Pattern.compile("[\\u4e00-\\u9fa5]");
    private static final Pattern DIGIT = Pattern.compile("\\d");
    private static final int MAX_ROWS = 50000;
    private static final int MAX_COLS = 60;
    private static final int HEADER_SCAN_ROWS = 12;

    private RosterSheetParser() {
    }

    /* ===================== 结果结构 ===================== */

    /** 一条解析出来的学生数据（尚未校验） */
    public static class ParsedRow {
        public String studentNo = "";
        public String className = "";
        public String realName = "";
        public String gender = "";
        public String idCard = "";
        public String phone = "";
        /** 文件中的真实行号（1 开始，方便老师对照 Excel 定位） */
        public int rowNo;
    }

    /** 解析结果 */
    public static class Result {
        public final List<ParsedRow> rows = new ArrayList<>();
        public final List<String> warnings = new ArrayList<>();
        /** 字段 → 原始列名，例如 {realName=学生姓名, className=行政班} */
        public final Map<String, String> mapping = new LinkedHashMap<>();
        public String sheetName = "";
        public int sheetCount = 1;
        /** 表头所在行（1 开始；0 表示没找到表头，按位置猜测） */
        public int headerRowNo;
        public boolean headerFound;
        /** 被跳过的非数据行数（汇总行、分组标题行、重复表头） */
        public int ignored;
        public String format = "";
    }

    /* ===================== 入口 ===================== */

    /**
     * 解析上传的文件
     *
     * @param file multipart 文件
     * @return 解析结果
     */
    public static Result parse(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("请选择要导入的花名册文件");
        }
        String filename = file.getOriginalFilename() == null ? "" : file.getOriginalFilename().toLowerCase(Locale.ROOT);
        if (filename.endsWith(".csv") || filename.endsWith(".txt")) {
            return parseCsv(file);
        }
        if (filename.endsWith(".xlsx") || filename.endsWith(".xls") || filename.endsWith(".xlsm")) {
            return parseWorkbook(file);
        }
        // 没有扩展名时按内容猜：ZIP 头（xlsx）否则当 CSV
        byte[] head = new byte[4];
        try (InputStream in = file.getInputStream()) {
            int read = in.read(head);
            if (read >= 2 && (head[0] & 0xFF) == 0x50 && (head[1] & 0xFF) == 0x4B) {
                return parseWorkbook(file);
            }
            if (read >= 4 && (head[0] & 0xFF) == 0xD0 && (head[1] & 0xFF) == 0xCF) {
                return parseWorkbook(file);
            }
        } catch (Exception ignored) {
            // 读不到头部就按 CSV 试一次
        }
        return parseCsv(file);
    }

    /* ===================== Excel ===================== */

    private static Result parseWorkbook(MultipartFile file) {
        Result best = null;
        int bestScore = -1;
        String lastMessage = null;
        try (InputStream in = file.getInputStream();
             Workbook workbook = WorkbookFactory.create(in)) {
            int sheetCount = workbook.getNumberOfSheets();
            for (int i = 0; i < sheetCount; i++) {
                Sheet sheet = workbook.getSheetAt(i);
                if (sheet == null) {
                    continue;
                }
                List<String[]> raw = readSheet(sheet);
                // Excel 里合并单元格已按左上角展开，残留的空白班级基本就是"承接上一行"，
                // 所以这里允许向下填充；CSV 不做该妥协，避免掩盖真正的空班级错误。
                Result result;
                try {
                    result = analyzeSheet(raw, sheet.getSheetName(), sheetCount, "Excel", true);
                } catch (IllegalArgumentException e) {
                    // 单张表读不出来（比如"填写说明"页），继续试下一张，不要整份文件直接失败
                    lastMessage = e.getMessage();
                    continue;
                }
                // 有表头且识别字段多、数据行多的工作表优先
                int score = (result.headerFound ? 1000 : 0) + result.mapping.size() * 100
                        + Math.min(result.rows.size(), 99);
                if (score > bestScore) {
                    bestScore = score;
                    best = result;
                }
            }
        } catch (Exception e) {
            throw new IllegalArgumentException("Excel 文件打不开，请确认是 .xlsx 或 .xls 格式（可以先用 Excel 另存一次）");
        }
        if (best == null) {
            throw new IllegalArgumentException(lastMessage != null ? lastMessage : "Excel 里没有任何工作表内容");
        }
        if (best.rows.isEmpty()) {
            throw new IllegalArgumentException("没有读到学生数据。请检查表格里是否有「姓名」「班级」等列，"
                    + "或表头是否在前 " + HEADER_SCAN_ROWS + " 行内");
        }
        return best;
    }

    /**
     * 解析一张工作表：按「表头行」切块，每块单独解析后合并。
     *
     * <p>v1.10.1 修复：学校的《学校总人数》表在一张 sheet 里叠了 3 段——
     * 23级横排（第 1 行是 24 个班名）、24级横排（第 54 行是 19 个班名）、
     * 25级竖排（第 115 行是 序号/姓名/性别/班级）。原实现只取「第一个表头」，
     * 把后面所有行都当它的数据，导致 23 级的班把 24 级、25 级的名字全吃进去
     * （「23多媒体制作1班」被算成 1171 人），而 24级/25级 的学生姓名被写到
     * 错误班级、按班级搜索自然搜不到。
     *
     * <p>现在先按表头行切块，每块各自判断横排/竖排，最后合并。
     */
    private static Result analyzeSheet(List<String[]> raw, String sheetName, int sheetCount,
                                       String format, boolean allowClassFill) {
        return analyzeSheet(raw, sheetName, sheetCount, format, allowClassFill, true);
    }

    private static Result analyzeSheet(List<String[]> raw, String sheetName, int sheetCount,
                                       String format, boolean allowClassFill, boolean allowTranspose) {
        List<int[]> blocks = allowTranspose ? splitBlocks(raw) : List.of(new int[]{0, raw.size() - 1});
        if (blocks.size() <= 1) {
            // 单段表格：先试横排（每列一个班），不像横排就走常规解析
            List<String[]> matrix = allowTranspose ? transposeMatrix(raw) : null;
            if (matrix == null) {
                return analyze(raw, sheetName, sheetCount, format, allowClassFill);
            }
            Result result = analyze(matrix, sheetName, sheetCount, format, allowClassFill);
            result.warnings.removeIf(w -> w.startsWith("在第 ") && w.contains("行找到表头"));
            result.headerRowNo = 1;
            result.headerFound = true;
            result.warnings.add(0, "检测到横排名单（每列一个班），已自动展开成「班级 + 姓名」两列读取，共 "
                    + result.rows.size() + " 人");
            return result;
        }

        Result merged = new Result();
        merged.sheetName = sheetName == null ? "" : sheetName;
        merged.sheetCount = sheetCount;
        merged.format = format;
        merged.headerFound = true;
        int matrixBlocks = 0;
        int blockNo = 0;
        for (int[] range : blocks) {
            List<String[]> block = new ArrayList<>(raw.subList(range[0], range[1] + 1));
            blockNo++;
            boolean transposed = false;
            List<String[]> matrix = transposeMatrix(block);
            if (matrix != null) {
                block = matrix;
                transposed = true;
                matrixBlocks++;
            }
            Result part;
            try {
                part = analyze(block, sheetName, sheetCount, format, allowClassFill);
            } catch (IllegalArgumentException e) {
                // 这一段读不出姓名列（标题页、说明页），跳过不影响其它段
                merged.warnings.add("第 " + blockNo + " 段（原表第 " + (range[0] + 1) + " 行起）未识别到学生数据，已跳过");
                continue;
            }
            part.warnings.removeIf(w -> w.startsWith("在第 ") && w.contains("行找到表头"));
            if (transposed) {
                merged.warnings.add("第 " + blockNo + " 段检测到横排名单（每列一个班），已展开为「班级 + 姓名」两列");
            }
            if (merged.headerRowNo == 0) {
                merged.headerRowNo = range[0] + 1;
            }
            part.mapping.forEach(merged.mapping::putIfAbsent);
            merged.rows.addAll(part.rows);
            merged.warnings.addAll(part.warnings);
            merged.ignored += part.ignored;
        }
        if (matrixBlocks > 0) {
            merged.warnings.add(0, "这张表里有 " + blocks.size() + " 段名单（" + matrixBlocks
                    + " 段是「每列一个班」的横排），已分别展开后合并，共 " + merged.rows.size() + " 人");
        }
        if (merged.rows.isEmpty()) {
            throw new IllegalArgumentException("没有读到学生数据，表格里的每段名单都没有识别到姓名列");
        }
        return merged;
    }

    /**
     * 按「表头行」把一张表切成多段。
     *
     * <p>表头行 = 能识别出「姓名」列的行，或「一半以上单元格是班名」的横排标题行。
     * 第一个表头行之前的行（学校名、表名之类）归到第一段，交给解析器当标题跳过。
     *
     * @return 每段的 [起, 止] 行下标（含），至少返回一段
     */
    private static List<int[]> splitBlocks(List<String[]> raw) {
        List<int[]> blocks = new ArrayList<>();
        if (raw == null || raw.isEmpty()) {
            return blocks;
        }
        List<Integer> headers = new ArrayList<>();
        for (int r = 0; r < raw.size(); r++) {
            if (isHeaderCandidate(raw.get(r))) {
                headers.add(r);
            }
        }
        if (headers.isEmpty()) {
            blocks.add(new int[]{0, raw.size() - 1});
            return blocks;
        }
        int start = 0;
        for (int i = 0; i < headers.size(); i++) {
            int headerAt = headers.get(i);
            if (i == 0) {
                // 首个表头之前的内容（标题行）跟着第一段一起走
                continue;
            }
            blocks.add(new int[]{start, headerAt - 1});
            start = headerAt;
        }
        blocks.add(new int[]{start, raw.size() - 1});
        // 丢弃「表头后面没有任何内容」的空段，避免噪声
        List<int[]> kept = new ArrayList<>();
        for (int[] range : blocks) {
            if (range[1] >= range[0]) {
                kept.add(range);
            }
        }
        return kept.isEmpty() ? blocks : kept;
    }

    /** 这一行像不像段首表头：识别出姓名字段，或多数非空单元格是班名 */
    private static boolean isHeaderCandidate(String[] cells) {
        if (cells == null || countNonEmpty(cells) < 2) {
            return false;
        }
        Map<Integer, String> mapped = mapColumns(cells);
        if (mapped.containsValue(F_NAME)) {
            // v1.10.1：数据行里也可能恰好出现「姓名」两个字（真实表里第 24 行就有），
            // 不能仅凭一个 F_NAME 就把名单切成两段，否则前半段学生全丢。
            // 真正的竖排表头要么首列是「序号」，要么同一行还有班级/性别等表头字段。
            String first = countNonEmpty(cells) > 0 ? clean(cells[0]) : "";
            boolean serialHeader = "序号".equals(first) || "编号".equals(first);
            boolean multiFieldHeader = mapped.size() >= 2;
            if (serialHeader || multiFieldHeader) {
                return true;
            }
        }
        int classCells = 0;
        for (String cell : cells) {
            if (looksLikeClass(clean(cell))) {
                classCells++;
            }
        }
        int nonEmpty = countNonEmpty(cells);
        return classCells >= 2 && classCells * 1.0 / nonEmpty >= 0.6;
    }


    /** 把一个工作表读成「行 → 单元格文本」，保留原始行号，合并单元格取值于左上角 */
    private static List<String[]> readSheet(Sheet sheet) {
        int lastRow = Math.min(sheet.getLastRowNum(), MAX_ROWS);
        Map<String, String> mergedValues = resolveMergedCells(sheet);
        DataFormatter formatter = new DataFormatter();
        List<String[]> rows = new ArrayList<>();
        for (int r = 0; r <= lastRow; r++) {
            Row row = sheet.getRow(r);
            if (row == null) {
                rows.add(new String[0]);
                continue;
            }
            int lastCol = Math.min(Math.max(row.getLastCellNum(), 0), MAX_COLS);
            String[] cells = new String[lastCol];
            for (int c = 0; c < lastCol; c++) {
                Cell cell = row.getCell(c);
                String text = "";
                if (cell != null) {
                    text = formatter.formatCellValue(cell);
                }
                if (text == null || text.isBlank()) {
                    String merged = mergedValues.get(r + ":" + c);
                    if (merged != null) {
                        text = merged;
                    }
                }
                cells[c] = clean(text);
            }
            rows.add(cells);
        }
        return rows;
    }

    /**
     * 预解析合并单元格：把「被合并区域的左上角值」映射到区域内每个单元格
     *
     * <p>真实花名册常把「班级」纵向合并成一整块，只有第一行有值，
     * 不处理会导致后面几十行的班级全为空。
     */
    private static Map<String, String> resolveMergedCells(Sheet sheet) {
        Map<String, String> values = new HashMap<>();
        DataFormatter formatter = new DataFormatter();
        int budget = 200000;
        for (CellRangeAddress region : sheet.getMergedRegions()) {
            int height = region.getLastRow() - region.getFirstRow() + 1;
            int width = region.getLastColumn() - region.getFirstColumn() + 1;
            if (height * width > budget) {
                continue;
            }
            budget -= height * width;
            Row firstRow = sheet.getRow(region.getFirstRow());
            if (firstRow == null) {
                continue;
            }
            Cell firstCell = firstRow.getCell(region.getFirstColumn());
            if (firstCell == null) {
                continue;
            }
            String text = clean(formatter.formatCellValue(firstCell));
            if (text.isEmpty()) {
                continue;
            }
            for (int r = region.getFirstRow(); r <= region.getLastRow(); r++) {
                for (int c = region.getFirstColumn(); c <= region.getLastColumn(); c++) {
                    values.put(r + ":" + c, text);
                }
            }
            if (budget <= 0) {
                break;
            }
        }
        return values;
    }

    /* ===================== CSV ===================== */

    private static Result parseCsv(MultipartFile file) {
        String content;
        try {
            byte[] bytes = file.getBytes();
            content = new String(bytes, StandardCharsets.UTF_8);
            // 出现替换字符说明不是 UTF-8：Windows 上 Excel 另存的 CSV 常是 GBK
            if (content.indexOf('\uFFFD') >= 0) {
                content = new String(bytes, Charset.forName("GBK"));
            }
        } catch (Exception e) {
            throw new IllegalArgumentException("CSV 文件读取失败，请另存为 .xlsx 后重试");
        }
        if (!content.isEmpty() && content.charAt(0) == '\uFEFF') {
            content = content.substring(1);
        }
        char delimiter = detectDelimiter(content);
        List<String[]> raw = new ArrayList<>();
        try (BufferedReader reader = new BufferedReader(new StringReader(content))) {
            List<String> buffer = new ArrayList<>();
            String line;
            int guard = 0;
            while ((line = reader.readLine()) != null) {
                guard++;
                if (guard > MAX_ROWS) {
                    break;
                }
                buffer.add(line);
                // 处理被引号包裹的跨行单元格
                if (countQuotes(line) % 2 == 1) {
                    continue;
                }
                raw.add(splitCsv(String.join("\n", buffer), delimiter));
                buffer.clear();
            }
            if (!buffer.isEmpty()) {
                raw.add(splitCsv(String.join("\n", buffer), delimiter));
            }
        } catch (Exception e) {
            throw new IllegalArgumentException("CSV 文件解析失败，请另存为 .xlsx 后重试");
        }
        Result result = analyzeSheet(raw, "CSV", 1, "CSV", false);
        if (result.rows.isEmpty()) {
            throw new IllegalArgumentException("没有读到学生数据。请检查 CSV 里是否有「姓名」「班级」等列"
                    + "（若表格是从网页复制的，建议先粘贴到 Excel 再导出）");
        }
        return result;
    }

    private static int countQuotes(String line) {
        int count = 0;
        for (int i = 0; i < line.length(); i++) {
            if (line.charAt(i) == '"') {
                count++;
            }
        }
        return count;
    }

    /** 按第一行非空内容判断分隔符：逗号 / 制表符 / 分号 */
    private static char detectDelimiter(String content) {
        String sample = null;
        for (String line : content.split("\n", 40)) {
            if (!line.isBlank()) {
                sample = line;
                break;
            }
        }
        if (sample == null) {
            return ',';
        }
        int comma = 0;
        int tab = 0;
        int semicolon = 0;
        for (int i = 0; i < sample.length(); i++) {
            char ch = sample.charAt(i);
            if (ch == ',') {
                comma++;
            } else if (ch == '\t') {
                tab++;
            } else if (ch == ';') {
                semicolon++;
            }
        }
        if (tab >= comma && tab >= semicolon && tab > 0) {
            return '\t';
        }
        if (semicolon > comma) {
            return ';';
        }
        return ',';
    }

    /** 简单 CSV 分词：支持 "..." 包裹与 "" 转义 */
    private static String[] splitCsv(String line, char delimiter) {
        List<String> cells = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean quoted = false;
        for (int i = 0; i < line.length(); i++) {
            char ch = line.charAt(i);
            if (quoted) {
                if (ch == '"') {
                    if (i + 1 < line.length() && line.charAt(i + 1) == '"') {
                        current.append('"');
                        i++;
                    } else {
                        quoted = false;
                    }
                } else {
                    current.append(ch);
                }
            } else if (ch == '"') {
                quoted = true;
            } else if (ch == delimiter) {
                cells.add(clean(current.toString()));
                current.setLength(0);
            } else if (ch == '\r') {
                // 忽略
            } else {
                current.append(ch);
            }
        }
        cells.add(clean(current.toString()));
        return cells.toArray(new String[0]);
    }

    /* ===================== 核心：表头识别 + 列映射 + 行清洗 ===================== */

    /**
     * 对「表格行」做表头识别、列映射与数据行清洗
     *
     * @param raw            行内容（每行按列拆好）
     * @param sheetName      工作表名
     * @param sheetCount     工作表总数
     * @param format         文件格式（Excel / CSV）
     * @param allowClassFill 是否允许「班级为空时承接上方最近的班级」
     * @return 解析结果
     */
    private static Result analyze(List<String[]> raw, String sheetName, int sheetCount,
                                  String format, boolean allowClassFill) {
        Result result = new Result();
        result.sheetName = sheetName == null ? "" : sheetName;
        result.sheetCount = sheetCount;
        result.format = format;

        int headerIndex = findHeaderRow(raw);
        Map<Integer, String> columnField = new LinkedHashMap<>();
        if (headerIndex >= 0) {
            headerIndex = mergeMultiRowHeader(raw, headerIndex);
            result.headerFound = true;
            result.headerRowNo = headerIndex + 1;
            columnField = mapColumns(raw.get(headerIndex));
        }

        if (columnField.size() < 2 || !columnField.containsValue(F_NAME)) {
            // 找不到像样的表头：退回「按位置猜测」，同时保留已有映射中可用的部分
            Map<Integer, String> guess = guessColumns(raw);
            if (columnField.isEmpty()) {
                columnField = guess;
                result.headerRowNo = 0;
                result.headerFound = false;
                result.warnings.add("没有找到表头行，已按单元格内容自动判断每列是什么（姓名 / 班级 / 身份证 / 手机号）；"
                        + "若识别有误，建议在表格第一行加上「班级、姓名、学号、手机号」等标题后重新导入。");
            } else {
                guess.forEach(columnField::putIfAbsent);
            }
        }

        if (columnField.isEmpty()) {
            throw new IllegalArgumentException("没有识别到「姓名」列，无法导入。请确认表格里有姓名列（列名可以是「姓名」「学生姓名」「名字」）");
        }

        for (Map.Entry<Integer, String> entry : columnField.entrySet()) {
            String field = entry.getValue();
            if (result.mapping.containsKey(field)) {
                continue;
            }
            String title = headerIndex >= 0 && headerIndex < raw.size()
                    && entry.getKey() < raw.get(headerIndex).length
                    ? raw.get(headerIndex)[entry.getKey()] : "";
            result.mapping.put(field, title.isBlank() ? ("第 " + (entry.getKey() + 1) + " 列") : title);
        }
        if (result.headerFound) {
            result.warnings.add("在第 " + result.headerRowNo + " 行找到表头，识别到的列：" + describeMapping(result.mapping));
        }

        String currentClass = "";
        boolean classFilledFromAbove = false;
        boolean classFromSectionHeader = false;
        int start = headerIndex >= 0 ? headerIndex + 1 : 0;
        for (int r = start; r < raw.size(); r++) {
            String[] cells = raw.get(r);
            if (cells == null || cells.length == 0) {
                continue;
            }
            int rowNo = r + 1;
            String name = get(cells, indexOfField(columnField, F_NAME));
            String studentNo = get(cells, indexOfField(columnField, F_STUDENT_NO));
            String className = get(cells, indexOfField(columnField, F_CLASS));
            String gender = get(cells, indexOfField(columnField, F_GENDER));
            String idCard = get(cells, indexOfField(columnField, F_ID_CARD));
            String phone = get(cells, indexOfField(columnField, F_PHONE));

            if (name.isEmpty() && studentNo.isEmpty() && idCard.isEmpty() && phone.isEmpty()
                    && className.isEmpty()) {
                continue; // 全空行
            }
            if (isRepeatedHeader(name, studentNo, className, idCard, phone)) {
                result.ignored++;
                continue;
            }
            if (isSummaryRow(name, className, cells)) {
                result.ignored++;
                continue;
            }
            // 「班级分组标题行」：整行只有一个单元格，且不是纯数字 → 记为当前班级
            int nonEmpty = countNonEmpty(cells);
            if (nonEmpty == 1 && name.isEmpty()) {
                String only = firstNonEmpty(cells);
                if (!only.isEmpty() && !DIGITS.matcher(only).matches() && only.length() <= 40) {
                    currentClass = only;
                    // 一旦出现分组标题行，说明下面的行班级是"承接"的，允许自动补全
                    classFromSectionHeader = true;
                    result.ignored++;
                    result.warnings.add("第 " + rowNo + " 行只有「" + only + "」一个单元格，已按班级分组标题处理");
                    continue;
                }
            }
            if (className.isEmpty() && (allowClassFill || classFromSectionHeader) && !currentClass.isEmpty()) {
                className = currentClass;
                classFilledFromAbove = true;
            } else if (!className.isEmpty()) {
                currentClass = className;
            }

            ParsedRow row = new ParsedRow();
            row.rowNo = rowNo;
            row.realName = name;
            row.studentNo = studentNo;
            row.className = className;
            row.gender = normalizeGender(gender);
            row.idCard = normalizeIdCard(idCard);
            row.phone = normalizePhone(phone);
            result.rows.add(row);
        }
        if (classFilledFromAbove) {
            result.warnings.add("部分行的班级为空，已按上方最近出现的班级自动补全（合并单元格的常见写法）");
        }
        return result;
    }

    private static String describeMapping(Map<String, String> mapping) {
        List<String> parts = new ArrayList<>();
        for (Map.Entry<String, String> entry : mapping.entrySet()) {
            parts.add(FIELD_LABELS.getOrDefault(entry.getKey(), entry.getKey()) + " ← " + entry.getValue());
        }
        return String.join("，", parts);
    }

    /**
     * 在前若干行里找表头：同时出现「姓名」与其他已知字段的那一行
     *
     * @return 行下标（0 开始），找不到返回 -1
     */
    private static int findHeaderRow(List<String[]> raw) {
        int limit = Math.min(raw.size(), HEADER_SCAN_ROWS);
        for (int r = 0; r < limit; r++) {
            Map<Integer, String> mapped = mapColumns(raw.get(r));
            boolean hasName = mapped.containsValue(F_NAME);
            if (hasName && mapped.size() >= 2) {
                return r;
            }
        }
        // 放宽：只要出现姓名列也认（只有两列的小表格常见）
        for (int r = 0; r < limit; r++) {
            Map<Integer, String> mapped = mapColumns(raw.get(r));
            if (mapped.containsValue(F_NAME)) {
                return r;
            }
        }
        return -1;
    }

    /** 双行表头（如第一行「基本信息」合并、第二行「姓名/性别」）→ 取真正有列名的那一行 */
    private static int mergeMultiRowHeader(List<String[]> raw, int headerIndex) {
        if (headerIndex + 1 >= raw.size()) {
            return headerIndex;
        }
        Map<Integer, String> current = mapColumns(raw.get(headerIndex));
        Map<Integer, String> next = mapColumns(raw.get(headerIndex + 1));
        // 下一行能识别出更多字段，说明上面那行是分组标题，真正的表头在下一行
        if (next.size() > current.size() && next.containsValue(F_NAME)) {
            return headerIndex + 1;
        }
        return headerIndex;
    }

    /** 一行表头 → {列下标: 字段} */
    private static Map<Integer, String> mapColumns(String[] cells) {
        Map<Integer, String> mapped = new LinkedHashMap<>();
        if (cells == null) {
            return mapped;
        }
        Map<String, Integer> bestScore = new LinkedHashMap<>();
        Map<String, Integer> bestColumn = new LinkedHashMap<>();
        for (int c = 0; c < cells.length; c++) {
            String header = clean(cells[c]);
            if (header.isEmpty() || header.length() > 30) {
                continue;
            }
            String normalized = normalize(header);
            for (Map.Entry<String, String[]> entry : ALIASES.entrySet()) {
                String field = entry.getKey();
                if (isNegative(header, field)) {
                    continue;
                }
                for (String alias : entry.getValue()) {
                    String normalizedAlias = normalize(alias);
                    int score = 0;
                    if (normalized.equals(normalizedAlias)) {
                        score = 100 + normalizedAlias.length();
                    } else if (normalized.startsWith(normalizedAlias)) {
                        score = 80 + normalizedAlias.length();
                    } else if (normalized.contains(normalizedAlias)) {
                        score = 60 + normalizedAlias.length();
                    }
                    if (score > 0 && score > bestScore.getOrDefault(field, 0)) {
                        bestScore.put(field, score);
                        bestColumn.put(field, c);
                    }
                }
            }
        }
        for (Map.Entry<String, Integer> entry : bestColumn.entrySet()) {
            mapped.put(entry.getValue(), entry.getKey());
        }
        return mapped;
    }

    private static boolean isNegative(String header, String field) {
        String[] words = NEGATIVE_WORDS.get(field);
        if (words == null) {
            return false;
        }
        for (String word : words) {
            if (header.contains(word)) {
                return true;
            }
        }
        return false;
    }

    /**
     * 没有表头时按「列内容」判断每列是什么，而不是按位置盲猜。
     *
     * <p>真实学校的表格列序千奇百怪（序号在最前、班级在最前、身份证在最后…），
     * 位置猜测经常把「序号」当成班级。这里改为对每列采样打分：
     * 像中文姓名的一列 → 姓名；含「班/级/专业」或重复出现的一列 → 班级；
     * 18 位 → 身份证；1[3-9] 开头 11 位 → 手机号；只有男/女 → 性别。
     *
     * @param raw 原始行
     * @return 字段 → 列号；找不到姓名列时返回空 Map（由上层给出明确提示）
     */
    private static Map<Integer, String> guessColumns(List<String[]> raw) {
        Map<Integer, String> guess = new LinkedHashMap<>();
        int width = 0;
        for (String[] cells : raw) {
            if (cells != null) {
                width = Math.max(width, cells.length);
            }
        }
        if (width == 0) {
            return guess;
        }

        // 每列采样（最多 60 个值），跳过汇总/说明类文本
        List<List<String>> samples = new ArrayList<>();
        for (int c = 0; c < width; c++) {
            samples.add(new ArrayList<>());
        }
        for (String[] cells : raw) {
            if (cells == null) {
                continue;
            }
            for (int c = 0; c < Math.min(width, cells.length); c++) {
                String value = get(cells, c);
                if (value.isEmpty() || value.length() > 40 || isSummaryWord(value)) {
                    continue;
                }
                if (samples.get(c).size() < 60) {
                    samples.get(c).add(value);
                }
            }
        }

        double[] nameScore = new double[width];
        double[] classScore = new double[width];
        double[] idScore = new double[width];
        double[] phoneScore = new double[width];
        double[] genderScore = new double[width];
        for (int c = 0; c < width; c++) {
            List<String> values = samples.get(c);
            if (values.isEmpty()) {
                continue;
            }
            int nameHit = 0;
            int classHit = 0;
            int idHit = 0;
            int phoneHit = 0;
            int genderHit = 0;
            for (String value : values) {
                if (NAME_LIKE.matcher(value).matches() && !looksLikeClass(value)) {
                    nameHit++;
                }
                if (looksLikeClass(value)) {
                    classHit++;
                }
                if (ID_LIKE.matcher(value).matches()) {
                    idHit++;
                }
                if (PHONE_LIKE.matcher(value).matches()) {
                    phoneHit++;
                }
                if (isGenderWord(value)) {
                    genderHit++;
                }
            }
            double total = values.size();
            long distinct = values.stream().distinct().count();
            // 班级列通常是同一批班名反复出现；行数很少时不做这个惩罚
            double repeatBonus = (values.size() <= 3 || distinct * 1.0 / values.size() <= 0.6) ? 0.4 : 0D;
            nameScore[c] = nameHit / total;
            classScore[c] = classHit / total * 0.6 + repeatBonus;
            idScore[c] = idHit / total;
            phoneScore[c] = phoneHit / total;
            genderScore[c] = genderHit / total;
        }

        Set<Integer> used = new HashSet<>();
        int nameCol = pick(nameScore, 0.6, used);
        if (nameCol < 0) {
            return new LinkedHashMap<>();
        }
        guess.put(nameCol, F_NAME);
        used.add(nameCol);

        int classCol = pick(classScore, 0.6, used);
        if (classCol >= 0) {
            guess.put(classCol, F_CLASS);
            used.add(classCol);
        }
        int idCol = pick(idScore, 0.6, used);
        if (idCol >= 0) {
            guess.put(idCol, F_ID_CARD);
            used.add(idCol);
        }
        int phoneCol = pick(phoneScore, 0.6, used);
        if (phoneCol >= 0) {
            guess.put(phoneCol, F_PHONE);
            used.add(phoneCol);
        }
        int genderCol = pick(genderScore, 0.7, used);
        if (genderCol >= 0) {
            guess.put(genderCol, F_GENDER);
        }
        return guess;
    }

    /** 在未被占用的列里挑分数最高且达到门槛的一列 */
    private static int pick(double[] scores, double min, Set<Integer> used) {
        int bestCol = -1;
        double bestScore = 0;
        for (int c = 0; c < scores.length; c++) {
            if (used.contains(c) || scores[c] < min) {
                continue;
            }
            if (scores[c] > bestScore) {
                bestScore = scores[c];
                bestCol = c;
            }
        }
        return bestCol;
    }

    /** 像班级名：含「班 / 级 / 专业」，或「汉字 + 数字」混排（如 计算机2401），且不是说明性文字 */
    private static boolean looksLikeClass(String value) {
        if (value == null) {
            return false;
        }
        String text = value.trim();
        if (text.isEmpty() || text.length() > 30 || isSummaryWord(text)) {
            return false;
        }
        if (text.contains("班") || text.contains("级") || text.contains("专业")) {
            return true;
        }
        return HAN.matcher(text).find() && DIGIT.matcher(text).find() && text.length() <= 20;
    }

    private static boolean isGenderWord(String value) {
        return "男".equals(value) || "女".equals(value)
                || "M".equalsIgnoreCase(value) || "F".equalsIgnoreCase(value);
    }

    /** 是否命中汇总/说明类关键词 */
    private static boolean isSummaryWord(String value) {
        if (value == null) {
            return false;
        }
        for (String word : SUMMARY_WORDS) {
            if (value.contains(word)) {
                return true;
            }
        }
        return false;
    }

    /**
     * 识别「每列一个班」的横排名单并转成「班级 + 姓名」两列。
     *
     * <p>学校常见的统计表长这样：第一行是各班的班名，第 1 列是序号，
     * 下面每一行、每一格是一个学生姓名。这种表按常规解析会把班名当表头、把姓名当数据列，
     * 完全读不出来，所以这里先尝试转置；不像横排名单就返回 null，按原样继续解析。
     *
     * @param raw 原始行
     * @return 转置后的两列数据（首行为「班级,姓名」）；不像横排名单时返回 null
     */
    private static List<String[]> transposeMatrix(List<String[]> raw) {
        if (raw == null || raw.size() < 3) {
            return null;
        }
        // 1）在前 5 行里找「班名最多」的一行，作为班级标题行
        int headerRow = -1;
        int classCells = 0;
        for (int r = 0; r < Math.min(raw.size(), 5); r++) {
            String[] cells = raw.get(r);
            if (cells == null) {
                continue;
            }
            int count = 0;
            for (String cell : cells) {
                if (looksLikeClass(clean(cell))) {
                    count++;
                }
            }
            if (count > classCells) {
                classCells = count;
                headerRow = r;
            }
        }
        if (headerRow < 0 || classCells < 2) {
            return null;
        }
        String[] header = raw.get(headerRow);
        // 2）这一行非空单元格里，绝大多数得是班名（排除"序号"之类的第一列）
        int nonEmpty = countNonEmpty(header);
        if (nonEmpty == 0 || classCells * 1.0 / nonEmpty < 0.6) {
            return null;
        }
        // 3）班名列下面几行的内容得真的像姓名，否则可能只是普通报表
        int nameHit = 0;
        int nameTotal = 0;
        for (int r = headerRow + 1; r < Math.min(raw.size(), headerRow + 4); r++) {
            String[] cells = raw.get(r);
            if (cells == null) {
                continue;
            }
            for (int c = 0; c < cells.length && c < header.length; c++) {
                if (!looksLikeClass(get(header, c))) {
                    continue;
                }
                String value = get(cells, c);
                if (value.isEmpty()) {
                    continue;
                }
                nameTotal++;
                if (NAME_LIKE.matcher(value).matches()) {
                    nameHit++;
                }
            }
        }
        if (nameTotal == 0 || nameHit * 1.0 / nameTotal < 0.6) {
            return null;
        }
        // 4）按「列 = 班级」展开成行
        List<String[]> out = new ArrayList<>();
        out.add(new String[]{"班级", "姓名"});
        for (int c = 0; c < header.length; c++) {
            String className = get(header, c);
            if (!looksLikeClass(className)) {
                continue;
            }
            for (int r = headerRow + 1; r < raw.size(); r++) {
                String[] cells = raw.get(r);
                if (cells == null || c >= cells.length) {
                    continue;
                }
                String name = get(cells, c);
                if (name.isEmpty() || !NAME_LIKE.matcher(name).matches()) {
                    continue;
                }
                out.add(new String[]{className, name});
            }
        }
        return out.size() > 1 ? out : null;
    }

    private static boolean isRepeatedHeader(String name, String studentNo, String className,
                                            String idCard, String phone) {
        for (String value : new String[]{name, studentNo, className, idCard, phone}) {
            if (value.isEmpty()) {
                continue;
            }
            String normalized = normalize(value);
            for (String[] aliases : ALIASES.values()) {
                for (String alias : aliases) {
                    if (normalized.equals(normalize(alias))) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private static boolean isSummaryRow(String name, String className, String[] cells) {
        for (String value : new String[]{name, className}) {
            if (value.isEmpty()) {
                continue;
            }
            for (String word : SUMMARY_WORDS) {
                if (value.contains(word)) {
                    return true;
                }
            }
        }
        // 只有第一格写了「合计：35 人」这类
        int nonEmpty = countNonEmpty(cells);
        if (nonEmpty <= 2) {
            String first = firstNonEmpty(cells);
            for (String word : SUMMARY_WORDS) {
                if (first.contains(word)) {
                    return true;
                }
            }
        }
        return false;
    }

    /* ===================== 小工具 ===================== */

    private static int indexOfField(Map<Integer, String> columnField, String field) {
        for (Map.Entry<Integer, String> entry : columnField.entrySet()) {
            if (field.equals(entry.getValue())) {
                return entry.getKey();
            }
        }
        return -1;
    }

    private static String get(String[] cells, int index) {
        if (index < 0 || cells == null || index >= cells.length) {
            return "";
        }
        return clean(cells[index]);
    }

    private static int countNonEmpty(String[] cells) {
        int count = 0;
        if (cells == null) {
            return 0;
        }
        for (String cell : cells) {
            if (cell != null && !cell.isBlank()) {
                count++;
            }
        }
        return count;
    }

    private static String firstNonEmpty(String[] cells) {
        if (cells == null) {
            return "";
        }
        for (String cell : cells) {
            if (cell != null && !cell.isBlank()) {
                return cell.trim();
            }
        }
        return "";
    }

    /** 清洗单元格：去 BOM / 全角空格 / 零宽字符 / 首尾空白 / 连续空白折叠 */
    static String clean(String raw) {
        if (raw == null) {
            return "";
        }
        String text = raw.replace("\uFEFF", "")
                .replace('\u00A0', ' ')
                .replace("\u3000", " ")
                .replaceAll("[\\p{Cf}]", "");
        text = text.replaceAll("[\\r\\n\\t]+", " ");
        text = text.replaceAll("\\s{2,}", " ");
        return text.trim();
    }

    /** 归一化列名：去掉空白与常见标点，便于同义词匹配 */
    static String normalize(String raw) {
        if (raw == null) {
            return "";
        }
        return clean(raw).replaceAll("[\\s:：*()（）\\[\\]【】.、,，/\\\\\"'《》<>]", "").toLowerCase(Locale.ROOT);
    }

    static String normalizeGender(String gender) {
        String value = clean(gender);
        if (value.isEmpty()) {
            return "";
        }
        if (value.contains("男") || "M".equalsIgnoreCase(value)) {
            return "男";
        }
        if (value.contains("女") || "F".equalsIgnoreCase(value)) {
            return "女";
        }
        return "";
    }

    /** 身份证：去空格与分隔符，末位 x 统一大写，去掉 Excel 常见的「'」前缀 */
    static String normalizeIdCard(String raw) {
        String value = clean(raw).replace("'", "").trim();
        value = value.replace(" ", "").replace("-", "");
        if (value.endsWith("x") || value.endsWith("X")) {
            value = value.substring(0, value.length() - 1) + "X";
        }
        return value;
    }

    /** 手机号：去掉 +86 / 86 前缀、空格、横线与括号 */
    static String normalizePhone(String raw) {
        String value = clean(raw);
        if (value.isEmpty()) {
            return "";
        }
        value = PHONE_CHARS.matcher(value).replaceAll("");
        if (value.startsWith("+86")) {
            value = value.substring(3);
        } else if (value.startsWith("0086")) {
            value = value.substring(4);
        } else if (value.length() == 13 && value.startsWith("86")) {
            value = value.substring(2);
        }
        return value;
    }

    /** 供上层判断某字段是否被识别出来 */
    public static Set<String> recognizedFields(Result result) {
        return new LinkedHashSet<>(result.mapping.keySet());
    }
}
