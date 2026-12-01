package fun.wsss.web.roster.controller;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.core.toolkit.StringUtils;
import fun.wsss.status.StatusCode;
import fun.wsss.utils.ResultUtils;
import fun.wsss.utils.ResultVo;
import fun.wsss.web.roster.entity.StudentRoster;
import fun.wsss.web.roster.mapper.StudentRosterMapper;
import fun.wsss.web.roster.service.RosterImportService;
import fun.wsss.web.roster.util.RosterUtils;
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
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 花名册控制器（管理员）
 *
 * <p>学生登录前的班级/姓名下拉是公开接口（AuthInterceptor 放行），
 * 其余导入、补录、停用、分页查询均为管理员操作。
 * 身份证号只存 SHA-256 哈希，任何响应与日志都不含明文。
 *
 * @author backend-dev（jxty-club-app 阶段2）
 */
@RestController
@RequestMapping("/api/roster")
public class RosterController {

    private final StudentRosterMapper studentRosterMapper;
    private final RosterImportService rosterImportService;

    public RosterController(StudentRosterMapper studentRosterMapper,
                            RosterImportService rosterImportService) {
        this.studentRosterMapper = studentRosterMapper;
        this.rosterImportService = rosterImportService;
    }

    private ResultVo checkAdmin(Integer isAdmin) {
        if (isAdmin == null || isAdmin != 1) {
            return ResultUtils.error("没有权限执行该操作", StatusCode.FORBIDDEN);
        }
        return null;
    }

    /**
     * 班级下拉（学生登录前可访问，仅返回当前学期有学生的班级）
     *
     * @return 班级列表
     */
    @GetMapping("/classes")
    public ResultVo classes(@RequestParam(required = false) String semester) {
        String semesterFinal = StringUtils.isEmpty(semester)
                ? RosterUtils.currentSemester() : semester.trim();
        QueryWrapper<StudentRoster> query = new QueryWrapper<>();
        query.select("DISTINCT class_name")
                .eq("semester", semesterFinal)
                .eq("status", 1)
                .orderByAsc("class_name");
        List<Object> values = studentRosterMapper.selectObjs(query);
        Map<String, Object> data = new HashMap<>();
        data.put("classes", values);
        return ResultUtils.success("查询成功", data);
    }

    /**
     * 班级学生姓名列表（学生登录前可访问，不含身份证）
     *
     * @param className 班级
     * @return 姓名列表
     */
    @GetMapping("/names")
    public ResultVo names(@RequestParam String className,
                          @RequestParam(required = false) String semester) {
        if (StringUtils.isEmpty(className)) {
            return ResultUtils.error("班级不能为空");
        }
        String semesterFinal = StringUtils.isEmpty(semester)
                ? RosterUtils.currentSemester() : semester.trim();
        QueryWrapper<StudentRoster> query = new QueryWrapper<>();
        query.select("real_name")
                .eq("semester", semesterFinal)
                .eq("class_name", className)
                .eq("status", 1)
                .orderByAsc("real_name");
        return ResultUtils.success("查询成功", studentRosterMapper.selectObjs(query));
    }

    /**
     * 批量导入花名册（.xlsx/.csv）
     *
     * @param file     multipart 文件
     * @param mode     replace-按学期重建 / append-增量追加
     * @param semester 学期（默认当前学年学期）
     * @param isAdmin  是否管理员（来自 token）
     * @return 导入统计 {total,success,failed,errors:[{row,msg}]}
     */
    @PostMapping("/import")
    public ResultVo importFile(@RequestParam("file") MultipartFile file,
                               @RequestParam(required = false, defaultValue = "append") String mode,
                               @RequestParam(required = false) String semester,
                               @RequestAttribute(value = "isAdmin", required = false) Integer isAdmin) {
        ResultVo forbidden = checkAdmin(isAdmin);
        if (forbidden != null) {
            return forbidden;
        }
        try {
            RosterImportService.ImportResult result =
                    rosterImportService.importFile(file, mode, semester);
            return ResultUtils.success("导入完成", result.toMap());
        } catch (IllegalArgumentException e) {
            return ResultUtils.error(e.getMessage());
        }
    }

    /**
     * 分页查询花名册（管理员）
     *
     * @param className 班级筛选
     * @param realName  姓名筛选
     * @param semester  学期筛选
     * @param isAdmin   是否管理员（来自 token）
     * @return 分页结果
     */
    @GetMapping("/list")
    public ResultVo list(@RequestParam(defaultValue = "1") Integer currentPage,
                         @RequestParam(defaultValue = "10") Integer pageSize,
                         @RequestParam(required = false) String className,
                         @RequestParam(required = false) String realName,
                         @RequestParam(required = false) String semester,
                         @RequestAttribute(value = "isAdmin", required = false) Integer isAdmin) {
        ResultVo forbidden = checkAdmin(isAdmin);
        if (forbidden != null) {
            return forbidden;
        }
        Page<StudentRoster> page = new Page<>(currentPage, pageSize);
        QueryWrapper<StudentRoster> query = new QueryWrapper<>();
        query.lambda()
                .eq(StringUtils.isNotEmpty(semester), StudentRoster::getSemester, semester)
                .like(StringUtils.isNotEmpty(className), StudentRoster::getClassName, className)
                .like(StringUtils.isNotEmpty(realName), StudentRoster::getRealName, realName)
                .orderByDesc(StudentRoster::getId);
        IPage<StudentRoster> list = studentRosterMapper.selectPage(page, query);
        return ResultUtils.success("查询成功", list);
    }

    /**
     * 单个补录学生（管理员）
     *
     * @param body  {className, realName, idCard, phone, semester?}
     * @param isAdmin 是否管理员（来自 token）
     * @return 结果
     */
    @PostMapping("/student")
    public ResultVo addStudent(@RequestBody Map<String, String> body,
                               @RequestAttribute(value = "isAdmin", required = false) Integer isAdmin) {
        ResultVo forbidden = checkAdmin(isAdmin);
        if (forbidden != null) {
            return forbidden;
        }
        String className = body.get("className");
        String realName = body.get("realName");
        String idCard = body.get("idCard");
        String phone = body.get("phone");
        String semester = body.get("semester");
        if (StringUtils.isEmpty(className) || StringUtils.isEmpty(realName) || StringUtils.isEmpty(idCard)) {
            return ResultUtils.error("班级、姓名、身份证号不能为空");
        }
        if (!idCard.matches("^\\d{17}[\\dXx]$")) {
            return ResultUtils.error("身份证号格式不正确");
        }
        if (StringUtils.isEmpty(phone)) {
            return ResultUtils.error("手机号不能为空");
        }
        if (!phone.matches("^1\\d{10}$")) {
            return ResultUtils.error("手机号格式不正确");
        }
        String semesterFinal = StringUtils.isEmpty(semester)
                ? RosterUtils.currentSemester() : semester.trim();

        QueryWrapper<StudentRoster> check = new QueryWrapper<>();
        check.lambda()
                .eq(StudentRoster::getSemester, semesterFinal)
                .eq(StudentRoster::getClassName, className)
                .eq(StudentRoster::getRealName, realName);
        if (studentRosterMapper.selectCount(check) > 0) {
            return ResultUtils.error("该学期下已存在相同班级姓名的学生");
        }
        QueryWrapper<StudentRoster> phoneCheck = new QueryWrapper<>();
        phoneCheck.lambda()
                .eq(StudentRoster::getSemester, semesterFinal)
                .eq(StudentRoster::getPhone, phone.trim());
        if (studentRosterMapper.selectCount(phoneCheck) > 0) {
            return ResultUtils.error("手机号已存在");
        }

        StudentRoster roster = new StudentRoster();
        roster.setSemester(semesterFinal);
        roster.setClassName(className.trim());
        roster.setRealName(realName.trim());
        roster.setIdCardHash(RosterUtils.hashIdCard(idCard.trim()));
        roster.setPhone(phone.trim());
        roster.setStatus(1);
        roster.setCreateTime(new Date());
        return studentRosterMapper.insert(roster) > 0
                ? ResultUtils.success("补录成功")
                : ResultUtils.error("补录失败");
    }

    /**
     * 停用/启用学生（停用后无法核验登录）
     *
     * @param id      花名册ID
     * @param status  目标状态（0 停用 / 1 启用）
     * @param isAdmin 是否管理员（来自 token）
     * @return 结果
     */
    private ResultVo changeStatus(Long id, int status, Integer isAdmin) {
        ResultVo forbidden = checkAdmin(isAdmin);
        if (forbidden != null) {
            return forbidden;
        }
        UpdateWrapper<StudentRoster> update = new UpdateWrapper<>();
        update.lambda().eq(StudentRoster::getId, id).set(StudentRoster::getStatus, status);
        return studentRosterMapper.update(null, update) > 0
                ? ResultUtils.success(status == 1 ? "已启用" : "已停用")
                : ResultUtils.error("操作失败，记录不存在");
    }

    @PutMapping("/student/{id}/disable")
    public ResultVo disable(@PathVariable("id") Long id,
                            @RequestAttribute(value = "isAdmin", required = false) Integer isAdmin) {
        return changeStatus(id, 0, isAdmin);
    }

    @PutMapping("/student/{id}/enable")
    public ResultVo enable(@PathVariable("id") Long id,
                           @RequestAttribute(value = "isAdmin", required = false) Integer isAdmin) {
        return changeStatus(id, 1, isAdmin);
    }

    /**
     * 下载导入模板（.xlsx）
     *
     * @return 模板文件
     */
    @GetMapping("/template")
    public ResponseEntity<byte[]> template() throws IOException {
        try (XSSFWorkbook workbook = new XSSFWorkbook();
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            XSSFSheet sheet = workbook.createSheet("花名册");
            Row header = sheet.createRow(0);
            header.createCell(0).setCellValue("班级");
            header.createCell(1).setCellValue("姓名");
            header.createCell(2).setCellValue("身份证号");
            header.createCell(3).setCellValue("手机号");
            // 示例行：占位身份证号不通过校验，防止被原样导入真实库
            Row example = sheet.createRow(1);
            example.createCell(0).setCellValue("计算机2401");
            example.createCell(1).setCellValue("张三");
            example.createCell(2).setCellValue("3603xxxxxxxxxxxxxx");
            example.createCell(3).setCellValue("13800000000");
            sheet.setColumnWidth(0, 6000);
            sheet.setColumnWidth(1, 4000);
            sheet.setColumnWidth(2, 9000);
            sheet.setColumnWidth(3, 6000);
            workbook.write(out);
            return ResponseEntity.ok()
                    .header(HttpHeaders.CONTENT_DISPOSITION,
                            "attachment; filename=roster-template.xlsx")
                    .contentType(MediaType.APPLICATION_OCTET_STREAM)
                    .body(out.toByteArray());
        }
    }
}
