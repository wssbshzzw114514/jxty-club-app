package fun.wsss.web.v19;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import fun.wsss.web.roster.entity.StudentRoster;
import fun.wsss.web.roster.mapper.StudentRosterMapper;
import fun.wsss.web.support.AbstractIntegrationTest;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockMultipartFile;

import java.io.ByteArrayOutputStream;
import java.util.List;

import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

/**
 * v1.9 需求 4：花名册要能"读懂"各种奇怪格式，而不是只认固定模板。
 *
 * <p>本用例构造的表格故意"不像模板"：
 * <ul>
 *   <li>第 1 张表是填写说明，真数据在第 2 张表；</li>
 *   <li>列顺序是「序号 / 姓名 / 学号 / 行政班 / 联系电话 / 性别」，与模板完全不同；</li>
 *   <li>「行政班」用纵向合并单元格，只有第一行有值；</li>
 *   <li>末尾有「合计」汇总行。</li>
 * </ul>
 * 期望：自动挑对工作表、认出各列、补全合并单元格、跳过汇总行。
 */
class RosterSmartImportTest extends AbstractIntegrationTest {

    private static final String SEMESTER = "2099-2100-2";

    @Autowired
    private StudentRosterMapper studentRosterMapper;

    /** 造一个「格式很乱」的 xlsx：说明表 + 真数据表（列顺序不同、有合并单元格、有合计行） */
    private byte[] messyWorkbook(boolean changeSecondName) throws Exception {
        try (Workbook workbook = new XSSFWorkbook();
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet intro = workbook.createSheet("填写说明");
            Row introRow = intro.createRow(0);
            introRow.createCell(0).setCellValue("本表由教务处统一下发，请勿修改格式");

            Sheet sheet = workbook.createSheet("2025级名单");
            String[] titles = {"序号", "姓名", "学号", "行政班", "联系电话", "性别"};
            Row header = sheet.createRow(0);
            for (int i = 0; i < titles.length; i++) {
                header.createCell(i).setCellValue(titles[i]);
            }
            Row first = sheet.createRow(1);
            first.createCell(0).setCellValue("1");
            first.createCell(1).setCellValue("甲同学");
            first.createCell(2).setCellValue("2024001");
            first.createCell(3).setCellValue("智能2401");
            first.createCell(4).setCellValue("138 0000 7001");
            first.createCell(5).setCellValue("男");

            Row second = sheet.createRow(2);
            second.createCell(0).setCellValue("2");
            second.createCell(1).setCellValue(changeSecondName ? "乙同学（改名）" : "乙同学");
            second.createCell(2).setCellValue("2024002");
            // 行政班留空：真实花名册常把这一列纵向合并
            second.createCell(3).setCellValue("");
            second.createCell(4).setCellValue("13900007002");
            second.createCell(5).setCellValue("女");
            sheet.addMergedRegion(new CellRangeAddress(1, 2, 3, 3));

            Row summary = sheet.createRow(3);
            summary.createCell(0).setCellValue("合计");
            summary.createCell(1).setCellValue("2 人");

            workbook.write(out);
            return out.toByteArray();
        }
    }

    private MockMultipartFile xlsx(String name, byte[] bytes) {
        return new MockMultipartFile("file", name,
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", bytes);
    }

    private List<StudentRoster> rowsOf(String semester) {
        QueryWrapper<StudentRoster> query = new QueryWrapper<>();
        query.lambda().eq(StudentRoster::getSemester, semester).orderByAsc(StudentRoster::getId);
        return studentRosterMapper.selectList(query);
    }

    @Test
    void readsShuffledColumnsMergedCellsAndSheetSelection() throws Exception {
        mockMvc.perform(multipart("/api/roster/import")
                        .file(xlsx("名单.xlsx", messyWorkbook(false)))
                        .param("mode", "replace")
                        .param("semester", SEMESTER)
                        .header("token", adminToken()))
                .andExpect(jsonPath("$.code").value(200))
                // 合计行不算学生，只有 2 条
                .andExpect(jsonPath("$.data.total").value(2))
                .andExpect(jsonPath("$.data.success").value(2))
                .andExpect(jsonPath("$.data.failed").value(0))
                // 自动跳到真正有数据的那张表
                .andExpect(jsonPath("$.data.sheetName").value("2025级名单"))
                // 认出了学号列（模板里根本没有的列）
                .andExpect(jsonPath("$.data.mapping.studentNo").value("学号"))
                .andExpect(jsonPath("$.data.mapping.className").value("行政班"))
                .andExpect(jsonPath("$.data.mapping.phone").value("联系电话"));

        List<StudentRoster> rows = rowsOf(SEMESTER);
        org.junit.jupiter.api.Assertions.assertEquals(2, rows.size());
        // 合并单元格的班级被补全，手机号里的空格被清掉
        org.junit.jupiter.api.Assertions.assertEquals("智能2401", rows.get(1).getClassName());
        org.junit.jupiter.api.Assertions.assertEquals("13900007002", rows.get(1).getPhone());
        org.junit.jupiter.api.Assertions.assertEquals("2024001", rows.get(0).getStudentNo());
        org.junit.jupiter.api.Assertions.assertEquals("男", rows.get(0).getGender());
    }

    @Test
    void previewDoesNotWriteAnything() throws Exception {
        byte[] bytes = messyWorkbook(false);
        mockMvc.perform(multipart("/api/roster/import")
                        .file(xlsx("名单.xlsx", bytes))
                        .param("mode", "append")
                        .param("semester", SEMESTER)
                        .param("preview", "true")
                        .header("token", adminToken()))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.total").value(2))
                .andExpect(jsonPath("$.data.willCreate").value(2))
                .andExpect(jsonPath("$.data.willUpdate").value(0))
                .andExpect(jsonPath("$.data.samples").isArray())
                .andExpect(jsonPath("$.data.samples[0].realName").value("甲同学"));

        org.junit.jupiter.api.Assertions.assertEquals(0, rowsOf(SEMESTER).size());
    }

    @Test
    void updateModeMatchesByStudentNo() throws Exception {
        mockMvc.perform(multipart("/api/roster/import")
                        .file(xlsx("名单.xlsx", messyWorkbook(false)))
                        .param("mode", "append")
                        .param("semester", SEMESTER)
                        .header("token", adminToken()))
                .andExpect(jsonPath("$.data.success").value(2));

        // 同一份名单（其中一人改名）按学号更新：不新增，只更新
        mockMvc.perform(multipart("/api/roster/import")
                        .file(xlsx("名单.xlsx", messyWorkbook(true)))
                        .param("mode", "update")
                        .param("semester", SEMESTER)
                        .header("token", adminToken()))
                .andExpect(jsonPath("$.data.created").value(0))
                .andExpect(jsonPath("$.data.updated").value(2))
                .andExpect(jsonPath("$.data.failed").value(0));

        List<StudentRoster> rows = rowsOf(SEMESTER);
        org.junit.jupiter.api.Assertions.assertEquals(2, rows.size());
        org.junit.jupiter.api.Assertions.assertTrue(rows.stream()
                .anyMatch(r -> "乙同学（改名）".equals(r.getRealName())));
    }

    @Test
    void appendRejectsDuplicatesWithChineseReason() throws Exception {
        byte[] bytes = messyWorkbook(false);
        mockMvc.perform(multipart("/api/roster/import")
                        .file(xlsx("名单.xlsx", bytes))
                        .param("mode", "append")
                        .param("semester", SEMESTER)
                        .header("token", adminToken()))
                .andExpect(jsonPath("$.data.success").value(2));

        mockMvc.perform(multipart("/api/roster/import")
                        .file(xlsx("名单.xlsx", bytes))
                        .param("mode", "append")
                        .param("semester", SEMESTER)
                        .header("token", adminToken()))
                .andExpect(jsonPath("$.data.success").value(0))
                .andExpect(jsonPath("$.data.failed").value(2))
                .andExpect(jsonPath("$.data.errors[*].msg", hasItem("该学期下已存在相同学号的学生")));
    }

    /**
     * 学校常见的「人数统计」表：第一行是各班班名，第 1 列是序号，
     * 下面每行、每列交叉处是一个学生姓名（横排名单）。
     *
     * <p>这种表按常规「列 = 字段」的思路解析，会把班名当表头、把姓名当数据，完全读不出来，
     * 所以服务端要先识别出布局并转置。
     */
    private byte[] transposedWorkbook() throws Exception {
        try (Workbook workbook = new XSSFWorkbook();
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet("Sheet1");
            Row header = sheet.createRow(0);
            header.createCell(0).setCellValue("序号");
            header.createCell(1).setCellValue("23多媒体1班");
            header.createCell(2).setCellValue("23机器人2班");

            Row first = sheet.createRow(1);
            first.createCell(0).setCellValue("1");
            first.createCell(1).setCellValue("张三");
            first.createCell(2).setCellValue("李四");

            Row second = sheet.createRow(2);
            second.createCell(0).setCellValue("2");
            second.createCell(1).setCellValue("王五");
            // 第二个班只有 1 个人，空格要能自动跳过
            second.createCell(2).setCellValue("");

            workbook.write(out);
            return out.toByteArray();
        }
    }

    @Test
    void readsTransposedClassMatrixRoster() throws Exception {
        mockMvc.perform(multipart("/api/roster/import")
                        .file(xlsx("人数统计.xlsx", transposedWorkbook()))
                        .param("mode", "replace")
                        .param("semester", SEMESTER)
                        .header("token", adminToken()))
                .andExpect(jsonPath("$.code").value(200))
                // 3 个学生（序号列不算），空格自动跳过
                .andExpect(jsonPath("$.data.total").value(3))
                .andExpect(jsonPath("$.data.success").value(3))
                .andExpect(jsonPath("$.data.failed").value(0));

        List<StudentRoster> rows = rowsOf(SEMESTER);
        org.junit.jupiter.api.Assertions.assertEquals(3, rows.size());
        // 班名来自第 1 行的列标题
        org.junit.jupiter.api.Assertions.assertTrue(rows.stream()
                .anyMatch(r -> "张三".equals(r.getRealName()) && "23多媒体1班".equals(r.getClassName())));
        org.junit.jupiter.api.Assertions.assertTrue(rows.stream()
                .anyMatch(r -> "李四".equals(r.getRealName()) && "23机器人2班".equals(r.getClassName())));
    }
}
