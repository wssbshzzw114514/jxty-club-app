package fun.wsss.web.roster.controller;

import fun.wsss.status.StatusCode;
import fun.wsss.utils.ResultUtils;
import fun.wsss.utils.ResultVo;
import fun.wsss.web.roster.entity.SchoolClass;
import fun.wsss.web.roster.service.SchoolClassService;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 班级名单控制器（v1.10）
 *
 * <p>班级由学校统一维护：可以按年级手工新增，也可以直接导入学校给的班级名单表格。
 * 花名册补录学生时前端只能从这里选班级，不允许手输。
 *
 * @author backend-dev（jxty-club-app v1.10）
 */
@RestController
@RequestMapping("/api/roster")
public class SchoolClassController {

    private final SchoolClassService schoolClassService;

    public SchoolClassController(SchoolClassService schoolClassService) {
        this.schoolClassService = schoolClassService;
    }

    private ResultVo checkAdmin(Integer isAdmin) {
        if (isAdmin == null || isAdmin != 1) {
            return ResultUtils.error("没有权限执行该操作", StatusCode.FORBIDDEN);
        }
        return null;
    }

    /**
     * 年级列表（含班级数与在册人数）
     *
     * <p>v1.10.2：默认按学生花名册实时聚合（导入 26 级立刻出现，清空后消失）；
     * 班级名单维护页与补录学生页传 {@code source=class}，拿班级名单里维护的年级。
     *
     * @param source  roster（默认，花名册实时）/ class（班级名单）
     * @param isAdmin 是否管理员
     * @return {grades:[{grade,classCount,studentCount}]}
     */
    @GetMapping("/grades")
    public ResultVo grades(@RequestParam(required = false, defaultValue = "roster") String source,
                           @RequestAttribute(value = "isAdmin", required = false) Integer isAdmin) {
        ResultVo forbidden = checkAdmin(isAdmin);
        if (forbidden != null) {
            return forbidden;
        }
        boolean classView = "class".equalsIgnoreCase(source == null ? "" : source.trim());
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("source", classView ? "class" : "roster");
        data.put("grades", schoolClassService.grades(!classView));
        return ResultUtils.success("查询成功", data);
    }

    /**
     * 班级列表
     *
     * @param grade   年级（空表示全部）
     * @param isAdmin 是否管理员
     * @return {grade, classes:[{id,grade,name,studentCount}]}
     */
    @GetMapping("/class-list")
    public ResultVo classList(@RequestParam(required = false) String grade,
                              @RequestAttribute(value = "isAdmin", required = false) Integer isAdmin) {
        ResultVo forbidden = checkAdmin(isAdmin);
        if (forbidden != null) {
            return forbidden;
        }
        List<SchoolClass> classes = schoolClassService.listByGrade(grade);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("grade", grade);
        data.put("classes", classes);
        return ResultUtils.success("查询成功", data);
    }

    /**
     * 新增班级
     *
     * @param body    {grade, name}
     * @param isAdmin 是否管理员
     * @return 新增的班级
     */
    @PostMapping("/class-list")
    public ResultVo createClass(@RequestBody Map<String, String> body,
                                @RequestAttribute(value = "isAdmin", required = false) Integer isAdmin) {
        ResultVo forbidden = checkAdmin(isAdmin);
        if (forbidden != null) {
            return forbidden;
        }
        try {
            SchoolClass created = schoolClassService.create(
                    body == null ? null : body.get("grade"),
                    body == null ? null : body.get("name"));
            return ResultUtils.success("已新增班级", created);
        } catch (IllegalArgumentException e) {
            return ResultUtils.error(e.getMessage(), StatusCode.BAD_REQUEST);
        }
    }

    /**
     * 修改班级（改名会同步更新花名册里该班学生）
     *
     * @param id      班级ID
     * @param body    {grade?, name?}
     * @param isAdmin 是否管理员
     * @return 修改后的班级
     */
    @PutMapping("/class-list/{id}")
    public ResultVo updateClass(@PathVariable("id") Long id,
                                @RequestBody Map<String, String> body,
                                @RequestAttribute(value = "isAdmin", required = false) Integer isAdmin) {
        ResultVo forbidden = checkAdmin(isAdmin);
        if (forbidden != null) {
            return forbidden;
        }
        try {
            SchoolClass updated = schoolClassService.update(id,
                    body == null ? null : body.get("grade"),
                    body == null ? null : body.get("name"));
            return ResultUtils.success("已保存", updated);
        } catch (IllegalArgumentException e) {
            return ResultUtils.error(e.getMessage(), StatusCode.BAD_REQUEST);
        }
    }

    /**
     * 删除班级（班里还有学生时拒绝）
     *
     * @param id      班级ID
     * @param isAdmin 是否管理员
     * @return 结果
     */
    @DeleteMapping("/class-list/{id}")
    public ResultVo deleteClass(@PathVariable("id") Long id,
                                @RequestAttribute(value = "isAdmin", required = false) Integer isAdmin) {
        ResultVo forbidden = checkAdmin(isAdmin);
        if (forbidden != null) {
            return forbidden;
        }
        try {
            schoolClassService.delete(id);
            return ResultUtils.success("已删除");
        } catch (IllegalArgumentException e) {
            return ResultUtils.error(e.getMessage(), StatusCode.BAD_REQUEST);
        }
    }

    /**
     * 批量删除班级（v1.11）
     *
     * <p>班级名单弹窗支持多选删除。默认只删「空班级」；班里还有学生时，
     * 把删不了的班级与原因回给前端提示（不会整批失败）。
     * 传 {@code withStudents=true} 时连该班学生一起删（含学生账号、社团关系、签到记录）。
     *
     * @param body    {ids:[1,2,3], withStudents?:bool}
     * @param isAdmin 是否管理员
     * @return {requested, deleted, students, skipped:[{id,name,reason}]}
     */
    @PostMapping("/class-list/batch-delete")
    public ResultVo batchDelete(@RequestBody Map<String, Object> body,
                                @RequestAttribute(value = "isAdmin", required = false) Integer isAdmin) {
        ResultVo forbidden = checkAdmin(isAdmin);
        if (forbidden != null) {
            return forbidden;
        }
        List<Long> ids = new ArrayList<>();
        Object raw = body == null ? null : body.get("ids");
        if (raw instanceof List<?> items) {
            for (Object item : items) {
                if (item instanceof Number number) {
                    ids.add(number.longValue());
                } else if (item != null) {
                    try {
                        ids.add(Long.parseLong(String.valueOf(item).trim()));
                    } catch (NumberFormatException ignored) {
                        // 非数字项直接跳过
                    }
                }
            }
        }
        if (ids.isEmpty()) {
            return ResultUtils.error("请选择要删除的班级", StatusCode.BAD_REQUEST);
        }
        boolean withStudents = body != null && Boolean.parseBoolean(String.valueOf(body.get("withStudents")));
        Map<String, Object> data = schoolClassService.batchDelete(ids, withStudents);
        int deleted = ((Number) data.getOrDefault("deleted", 0)).intValue();
        return ResultUtils.success("已删除 " + deleted + " 个班级", data);
    }

    /**
     * 导入班级名单（.xlsx / .xls / .csv）
     *
     * @param file    表格
     * @param grade   兜底年级（表格里推断不出年级时使用）
     * @param isAdmin 是否管理员
     * @return {created, skipped, errors, classes}
     */
    @PostMapping("/class-list/import")
    public ResultVo importClasses(@RequestParam("file") MultipartFile file,
                                  @RequestParam(required = false) String grade,
                                  @RequestAttribute(value = "isAdmin", required = false) Integer isAdmin) {
        ResultVo forbidden = checkAdmin(isAdmin);
        if (forbidden != null) {
            return forbidden;
        }
        try {
            Map<String, Object> data = schoolClassService.importClasses(file, grade);
            return ResultUtils.success("导入完成", data);
        } catch (IllegalArgumentException e) {
            return ResultUtils.error(e.getMessage(), StatusCode.BAD_REQUEST);
        }
    }

    /**
     * 下载班级名单模板
     *
     * @return 模板文件
     */
    @GetMapping("/class-list/template")
    public ResponseEntity<byte[]> classTemplate() throws IOException {
        try (XSSFWorkbook workbook = new XSSFWorkbook();
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            XSSFSheet sheet = workbook.createSheet("班级名单");
            Row header = sheet.createRow(0);
            header.createCell(0).setCellValue("班级");
            Row example1 = sheet.createRow(1);
            example1.createCell(0).setCellValue("23化工工艺2班");
            Row example2 = sheet.createRow(2);
            example2.createCell(0).setCellValue("24数控技术1班");
            sheet.setColumnWidth(0, 9000);
            workbook.write(out);
            return ResponseEntity.ok()
                    .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=class-list-template.xlsx")
                    .contentType(MediaType.APPLICATION_OCTET_STREAM)
                    .body(out.toByteArray());
        }
    }
}
