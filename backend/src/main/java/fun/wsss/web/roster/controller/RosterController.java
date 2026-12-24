package fun.wsss.web.roster.controller;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.StringUtils;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import fun.wsss.status.StatusCode;
import fun.wsss.utils.ResultUtils;
import fun.wsss.utils.ResultVo;
import fun.wsss.web.roster.entity.StudentRoster;
import fun.wsss.web.roster.mapper.StudentRosterMapper;
import fun.wsss.web.roster.service.RosterCascadeService;
import fun.wsss.web.roster.service.RosterImportService;
import fun.wsss.web.roster.service.RosterTeamService;
import fun.wsss.web.roster.service.SchoolClassService;
import fun.wsss.web.roster.util.RosterUtils;
import fun.wsss.web.webui.service.DangerTokenService;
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
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 花名册控制器（管理员）
 *
 * <p>学生登录前的班级/姓名下拉是公开接口（AuthInterceptor 放行），
 * 其余查询、新增、编辑、删除、启停、导入导出均为管理员操作。
 * 身份证号只存 SHA-256 哈希，任何响应与日志都不含明文；未录入身份证的行
 * 用占位标记 {@link #ID_CARD_PENDING} 表示，前端据此显示“未录入”。
 *
 * @author backend-dev（jxty-club-app 阶段2 / v1.6 支持完整增删改查）
 */
@RestController
@RequestMapping("/api/roster")
public class RosterController {

    /** 未录入身份证时的占位标记（永远不会与真实哈希相同） */
    public static final String ID_CARD_PENDING = "pending";

    private final StudentRosterMapper studentRosterMapper;
    private final RosterImportService rosterImportService;
    private final RosterTeamService rosterTeamService;
    private final SchoolClassService schoolClassService;
    private final RosterCascadeService rosterCascadeService;
    private final DangerTokenService dangerTokenService;

    public RosterController(StudentRosterMapper studentRosterMapper,
                            RosterImportService rosterImportService,
                            RosterTeamService rosterTeamService,
                            SchoolClassService schoolClassService,
                            RosterCascadeService rosterCascadeService,
                            DangerTokenService dangerTokenService) {
        this.studentRosterMapper = studentRosterMapper;
        this.rosterImportService = rosterImportService;
        this.rosterTeamService = rosterTeamService;
        this.schoolClassService = schoolClassService;
        this.rosterCascadeService = rosterCascadeService;
        this.dangerTokenService = dangerTokenService;
    }

    private ResultVo checkAdmin(Integer isAdmin) {
        if (isAdmin == null || isAdmin != 1) {
            return ResultUtils.error("没有权限执行该操作", StatusCode.FORBIDDEN);
        }
        return null;
    }

    /**
     * 标记是否已录入身份证
     */
    private void decorate(StudentRoster roster) {
        if (roster == null) {
            return;
        }
        String hash = roster.getIdCardHash();
        boolean has = hash != null && !hash.isBlank() && !ID_CARD_PENDING.equals(hash);
        roster.setHasIdCard(has);
        if (!has) {
            roster.setIdCardMask(null);
        }
    }

    private void decorate(List<StudentRoster> list) {
        for (StudentRoster roster : list) {
            decorate(roster);
        }
    }

    /**
     * 班级下拉（学生登录前可访问，仅返回当前学期有学生的班级）
     *
     * <p>学期为空时取库中最新学期，避免部署包里的名单学期与“当前自然学期”不一致导致下拉空白。
     *
     * @return 班级列表
     */
    @GetMapping("/classes")
    public ResultVo classes(@RequestParam(required = false) String semester) {
        String semesterFinal = resolveSemester(semester);
        QueryWrapper<StudentRoster> query = new QueryWrapper<>();
        query.select("DISTINCT class_name")
                .eq("semester", semesterFinal)
                .eq("status", 1)
                .orderByAsc("class_name");
        List<Object> values = studentRosterMapper.selectObjs(query);
        Map<String, Object> data = new HashMap<>();
        data.put("classes", values);
        data.put("semester", semesterFinal);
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
        String semesterFinal = resolveSemester(semester);
        QueryWrapper<StudentRoster> query = new QueryWrapper<>();
        query.select("real_name")
                .eq("semester", semesterFinal)
                .eq("class_name", className)
                .eq("status", 1)
                .orderByAsc("real_name");
        return ResultUtils.success("查询成功", studentRosterMapper.selectObjs(query));
    }

    /**
     * 学期下拉（管理员）：库中已有的全部学期，倒序
     *
     * @param isAdmin 是否管理员
     * @return 学期列表
     */
    @GetMapping("/semesters")
    public ResultVo semesters(@RequestAttribute(value = "isAdmin", required = false) Integer isAdmin) {
        ResultVo forbidden = checkAdmin(isAdmin);
        if (forbidden != null) {
            return forbidden;
        }
        QueryWrapper<StudentRoster> query = new QueryWrapper<>();
        query.select("DISTINCT semester").orderByDesc("semester");
        List<Object> values = studentRosterMapper.selectObjs(query);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("semesters", values);
        // 当前学期以库里最新学期为准：真实名单只有 2025-2026-1 时，不能拿系统日期算出的
        // 2026-2027-1 当默认值，否则前端标记不上“（当前）”、默认筛选也会落到空数据上。
        String current = values.isEmpty() || values.get(0) == null
                ? RosterUtils.currentSemester()
                : String.valueOf(values.get(0));
        data.put("current", current);
        return ResultUtils.success("查询成功", data);
    }

    /**
     * 班级下拉（管理员，用于筛选，不区分状态）
     *
     * <p>v1.9 起返回结构化对象而不是裸数组：下拉的数据来源、可选学期、当前学期一起返回，
     * 前端「按班级筛选」不再因为拿错字段而渲染成空下拉。
     *
     * @param semester 学期（空则全部）
     * @param isAdmin  是否管理员
     * @return {classes:[...], semesters:[...], current:"2025-2026-1"}
     */
    @GetMapping("/admin-classes")
    public ResultVo adminClasses(@RequestParam(required = false) String semester,
                                 @RequestAttribute(value = "isAdmin", required = false) Integer isAdmin) {
        ResultVo forbidden = checkAdmin(isAdmin);
        if (forbidden != null) {
            return forbidden;
        }
        QueryWrapper<StudentRoster> query = new QueryWrapper<>();
        query.select("DISTINCT class_name")
                .eq(StringUtils.isNotEmpty(semester), "semester", semester)
                .orderByAsc("class_name");
        List<Object> classes = studentRosterMapper.selectObjs(query).stream()
                .filter(java.util.Objects::nonNull)
                .toList();
        List<Object> semesters = studentRosterMapper.selectObjs(new QueryWrapper<StudentRoster>()
                .select("DISTINCT semester").orderByDesc("semester"));
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("classes", classes);
        data.put("semesters", semesters);
        data.put("current", semesters.isEmpty() ? resolveSemester(null) : String.valueOf(semesters.get(0)));
        return ResultUtils.success("查询成功", data);
    }

    /**
     * 孤儿数据体检（管理员）
     *
     * <p>v1.11：查「花名册已经没了、账号/成员/签到/班级还在」的脏数据。
     * 老版本删学生只删花名册行，账号与社团记录留着，于是重新导入后
     * 考勤名单里仍然挂上一轮的人。
     *
     * @param isAdmin 是否管理员
     * @return {orphanAccounts, orphanMembers, orphanRecords, orphanClasses, hasOrphan}
     */
    @GetMapping("/orphan-check")
    public ResultVo orphanCheck(@RequestAttribute(value = "isAdmin", required = false) Integer isAdmin) {
        ResultVo forbidden = checkAdmin(isAdmin);
        if (forbidden != null) {
            return forbidden;
        }
        return ResultUtils.success("查询成功", rosterCascadeService.orphanReport());
    }

    /**
     * 清理孤儿数据（管理员）
     *
     * <p>只删花名册里已不存在学生的派生数据；教师/管理员账号与在册学生不受影响。
     *
     * @param isAdmin 是否管理员
     * @return {accounts, members, records, classes}
     */
    @PostMapping("/orphan-purge")
    public ResultVo orphanPurge(@RequestAttribute(value = "isAdmin", required = false) Integer isAdmin,
                                @RequestAttribute(value = "userId", required = false) Long userId) {
        ResultVo forbidden = checkAdmin(isAdmin);
        if (forbidden != null) {
            return forbidden;
        }
        // v2.1.2 S-14：高危清理须在 120 秒密码确认窗口内，纯 API 调用不能绕过弹窗
        if (!dangerTokenService.recentlyPasswordVerified(userId)) {
            return ResultUtils.error("请先输入管理员密码进行二次确认", StatusCode.FORBIDDEN);
        }
        return ResultUtils.success("已清理孤儿数据", rosterCascadeService.purgeOrphans());
    }

    /**
     * 清空花名册（管理员，连班级名单一起清）
     *
     * <p>v1.11：把「清空花名册」从「只删学生」升级为「学生 + 学生账号 + 社团关系 + 签到 + 班级名单」，
     * 这样重置之后再重新导入才是干净的一份数据。
     *
     * @param body    {grade?} 只清某个年级；不传清全部
     * @param isAdmin 是否管理员
     * @return 各表清空条数
     */
    @PostMapping("/clear")
    public ResultVo clear(@RequestBody(required = false) Map<String, String> body,
                          @RequestAttribute(value = "isAdmin", required = false) Integer isAdmin) {
        ResultVo forbidden = checkAdmin(isAdmin);
        if (forbidden != null) {
            return forbidden;
        }
        String grade = body == null ? null : body.get("grade");
        Map<String, Object> stats = rosterCascadeService.clearRoster(grade);
        return ResultUtils.success("已清空花名册与班级名单", stats);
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
                               @RequestParam(required = false, defaultValue = "false") boolean preview,
                               @RequestAttribute(value = "isAdmin", required = false) Integer isAdmin) {
        ResultVo forbidden = checkAdmin(isAdmin);
        if (forbidden != null) {
            return forbidden;
        }
        try {
            if (preview) {
                // 先看「读到了哪些列、多少条能导入」，确认无误再真正写库
                RosterImportService.Preview result = rosterImportService.preview(file, semester);
                return ResultUtils.success("解析完成，请核对后再导入", result.toMap());
            }
            RosterImportService.ImportResult result =
                    rosterImportService.importFile(file, mode, semester);
            return ResultUtils.success("导入完成", result.toMap());
        } catch (IllegalArgumentException e) {
            return ResultUtils.error(e.getMessage(), StatusCode.BAD_REQUEST);
        }
    }

    /**
     * 分页查询花名册（管理员）
     *
     * @param className 班级筛选（模糊）
     * @param realName  姓名筛选（模糊）
     * @param semester  学期筛选（精确）
     * @param status    状态筛选（0 停用 / 1 正常）
     * @param isAdmin   是否管理员（来自 token）
     * @return 分页结果
     */
    @GetMapping("/list")
    public ResultVo list(@RequestParam(defaultValue = "1") Integer currentPage,
                         @RequestParam(defaultValue = "20") Integer pageSize,
                         @RequestParam(required = false) String className,
                         @RequestParam(required = false) String realName,
                         @RequestParam(required = false) String keyword,
                         @RequestParam(required = false) String semester,
                         @RequestParam(required = false) Integer status,
                         @RequestParam(required = false) Long teamId,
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
                .eq(status != null, StudentRoster::getStatus, status)
                .orderByAsc(StudentRoster::getClassName)
                .orderByAsc(StudentRoster::getId);
        // 统一关键字模糊搜索：姓名 / 班级 / 学号 / 手机号 任一命中即可（OR 关系）
        if (StringUtils.isNotEmpty(keyword)) {
            String kw = keyword.trim();
            query.lambda().and(w -> w.like(StudentRoster::getRealName, kw)
                    .or().like(StudentRoster::getClassName, kw)
                    .or().like(StudentRoster::getStudentNo, kw)
                    .or().like(StudentRoster::getPhone, kw));
        }
        if (teamId != null) {
            List<Long> rosterIds = rosterTeamService.rosterIdsInTeam(teamId);
            if (rosterIds.isEmpty()) {
                // 该社团没有成员：直接返回空页，避免 IN () 语法错误
                return ResultUtils.success("查询成功", new Page<StudentRoster>(currentPage, pageSize));
            }
            query.lambda().in(StudentRoster::getId, rosterIds);
        }
        IPage<StudentRoster> list = studentRosterMapper.selectPage(page, query);
        decorate(list.getRecords());
        rosterTeamService.fillTeamNames(list.getRecords());
        return ResultUtils.success("查询成功", list);
    }

    /**
     * 学生详情（管理员）
     *
     * @param id      花名册ID
     * @param isAdmin 是否管理员
     * @return 学生信息
     */
    @GetMapping("/{id}")
    public ResultVo detail(@PathVariable("id") Long id,
                           @RequestAttribute(value = "isAdmin", required = false) Integer isAdmin) {
        ResultVo forbidden = checkAdmin(isAdmin);
        if (forbidden != null) {
            return forbidden;
        }
        StudentRoster roster = studentRosterMapper.selectById(id);
        if (roster == null) {
            return ResultUtils.error("学生不存在");
        }
        decorate(roster);
        return ResultUtils.success("查询成功", roster);
    }

    /**
     * 单个补录学生（管理员）
     *
     * @param body    {className, realName, gender?, idCard?, phone?, semester?}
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
        String className = trim(body.get("className"));
        String realName = trim(body.get("realName"));
        String studentNo = trim(body.get("studentNo"));
        String gender = normalizeGender(body.get("gender"));
        String idCard = trim(body.get("idCard"));
        String phone = trim(body.get("phone"));
        String semester = trim(body.get("semester"));
        // v1.14 P2-10：与批量导入口径一致——有合法身份证时按第 17 位回填性别
        String genderFromCard = RosterUtils.genderFromIdCard(idCard);
        if (!genderFromCard.isEmpty()) {
            gender = genderFromCard;
        }

        if (className.isEmpty() || realName.isEmpty()) {
            return ResultUtils.error("班级、姓名不能为空");
        }
        if (studentNo.length() > 50) {
            return ResultUtils.error("学号太长了（最多 50 个字符）");
        }
        String idError = checkIdCard(idCard);
        if (idError != null) {
            return ResultUtils.error(idError);
        }
        String phoneError = checkPhone(phone);
        if (phoneError != null) {
            return ResultUtils.error(phoneError);
        }
        // v1.10.1：补录年级优先按班级名前两位推断（24工业机器人2班 → 24级），
        // 推断不出才回落到库里最新年级。以前一律取 MAX(semester)，多年级库里补录
        // 24级 学生会落到 25级，在「24级」筛选里当然搜不到。
        String semesterFinal = semester.isEmpty()
                ? (SchoolClassService.guessGrade(className) == null
                        ? resolveSemester(null) : SchoolClassService.guessGrade(className))
                : semester;
        // v1.10：班级必须来自班级名单，避免同一班级多种写法
        String classError = checkClassInList(semesterFinal, className);
        if (classError != null) {
            // 班级不在名单里属于用户输入问题，返回 400 而不是 500，前端可以直接提示改选
            return ResultUtils.error(classError, fun.wsss.status.StatusCode.BAD_REQUEST);
        }

        QueryWrapper<StudentRoster> check = new QueryWrapper<>();
        check.lambda()
                .eq(StudentRoster::getSemester, semesterFinal)
                .eq(StudentRoster::getClassName, className)
                .eq(StudentRoster::getRealName, realName);
        if (studentRosterMapper.selectCount(check) > 0) {
            return ResultUtils.error("该学期下已存在相同班级姓名的学生");
        }
        if (!phone.isEmpty() && countByPhone(semesterFinal, phone, null) > 0) {
            return ResultUtils.error("手机号已存在");
        }

        StudentRoster roster = new StudentRoster();
        roster.setSemester(semesterFinal);
        roster.setClassName(className);
        roster.setRealName(realName);
        roster.setStudentNo(studentNo.isEmpty() ? null : studentNo);
        roster.setGender(gender);
        roster.setIdCardHash(idCard.isEmpty() ? ID_CARD_PENDING : RosterUtils.hashIdCard(idCard));
        roster.setIdCardMask(idCard.isEmpty() ? null : RosterUtils.maskIdCard(idCard));
        roster.setPhone(phone.isEmpty() ? null : phone);
        roster.setStatus(1);
        roster.setCreateTime(new Date());
        roster.setUpdateTime(new Date());
        return studentRosterMapper.insert(roster) > 0
                ? ResultUtils.success("补录成功")
                : ResultUtils.error("补录失败");
    }

    /**
     * 编辑学生（管理员）
     *
     * <p>身份证号留空表示不修改；填写则重新计算哈希。手机号留空表示清空。
     *
     * @param id      花名册ID
     * @param body    {className, realName, gender, idCard?, phone?, semester, status}
     * @param isAdmin 是否管理员
     * @return 结果
     */
    @PutMapping("/student/{id}")
    public ResultVo updateStudent(@PathVariable("id") Long id,
                                  @RequestBody Map<String, String> body,
                                  @RequestAttribute(value = "isAdmin", required = false) Integer isAdmin) {
        ResultVo forbidden = checkAdmin(isAdmin);
        if (forbidden != null) {
            return forbidden;
        }
        StudentRoster exist = studentRosterMapper.selectById(id);
        if (exist == null) {
            return ResultUtils.error("学生不存在");
        }
        String className = trim(body.get("className"));
        String realName = trim(body.get("realName"));
        String studentNo = trim(body.get("studentNo"));
        String gender = normalizeGender(body.get("gender"));
        String idCard = trim(body.get("idCard"));
        String phone = trim(body.get("phone"));
        String semester = trim(body.get("semester"));
        // v1.14 P2-10：编辑时如带身份证，同样按身份证回填性别（与补录/批量导入一致）
        String genderFromCard = RosterUtils.genderFromIdCard(idCard);
        if (!genderFromCard.isEmpty()) {
            gender = genderFromCard;
        }
        if (className.isEmpty() || realName.isEmpty()) {
            return ResultUtils.error("班级、姓名不能为空");
        }
        if (studentNo.length() > 50) {
            return ResultUtils.error("学号太长了（最多 50 个字符）");
        }
        String idError = checkIdCard(idCard);
        if (idError != null) {
            return ResultUtils.error(idError);
        }
        String phoneError = checkPhone(phone);
        if (phoneError != null) {
            return ResultUtils.error(phoneError);
        }
        String semesterFinal = semester.isEmpty() ? exist.getSemester() : semester;
        String classError = checkClassInList(semesterFinal, className);
        if (classError != null) {
            // 班级不在名单里属于用户输入问题，返回 400 而不是 500，前端可以直接提示改选
            return ResultUtils.error(classError, fun.wsss.status.StatusCode.BAD_REQUEST);
        }

        QueryWrapper<StudentRoster> same = new QueryWrapper<>();
        same.lambda()
                .eq(StudentRoster::getSemester, semesterFinal)
                .eq(StudentRoster::getClassName, className)
                .eq(StudentRoster::getRealName, realName)
                .ne(StudentRoster::getId, id);
        if (studentRosterMapper.selectCount(same) > 0) {
            return ResultUtils.error("该学期下已存在相同班级姓名的学生");
        }
        if (!phone.isEmpty() && countByPhone(semesterFinal, phone, id) > 0) {
            return ResultUtils.error("手机号已存在");
        }

        UpdateWrapper<StudentRoster> update = new UpdateWrapper<>();
        update.lambda()
                .eq(StudentRoster::getId, id)
                .set(StudentRoster::getSemester, semesterFinal)
                .set(StudentRoster::getClassName, className)
                .set(StudentRoster::getRealName, realName)
                .set(StudentRoster::getStudentNo, studentNo.isEmpty() ? null : studentNo)
                .set(StudentRoster::getGender, gender)
                .set(StudentRoster::getPhone, phone.isEmpty() ? null : phone)
                .set(StudentRoster::getUpdateTime, new Date());
        if (!idCard.isEmpty()) {
            update.lambda()
                    .set(StudentRoster::getIdCardHash, RosterUtils.hashIdCard(idCard))
                    .set(StudentRoster::getIdCardMask, RosterUtils.maskIdCard(idCard));
        }
        String status = trim(body.get("status"));
        if (!status.isEmpty()) {
            update.lambda().set(StudentRoster::getStatus, Integer.parseInt(status));
        }
        return studentRosterMapper.update(null, update) > 0
                ? ResultUtils.success("已保存")
                : ResultUtils.error("保存失败");
    }

    /**
     * 删除学生（管理员，物理删除）
     *
     * <p>v1.11：级联清掉学生账号、社团成员关系与签到记录。
     * 以前只删 {@code student_roster}，账号与 member 行留着，
     * 表现为「删掉的学生还在考勤名单里」。
     *
     * @param id      花名册ID
     * @param isAdmin 是否管理员
     * @return 结果
     */
    @DeleteMapping("/student/{id}")
    public ResultVo deleteStudent(@PathVariable("id") Long id,
                                  @RequestAttribute(value = "isAdmin", required = false) Integer isAdmin) {
        ResultVo forbidden = checkAdmin(isAdmin);
        if (forbidden != null) {
            return forbidden;
        }
        if (studentRosterMapper.selectById(id) == null) {
            return ResultUtils.error("删除失败，记录不存在");
        }
        Map<String, Object> stats = rosterCascadeService.deleteStudents(List.of(id));
        return ResultUtils.success("已删除（同时清理学生账号与社团记录）", stats);
    }

    /**
     * 批量删除学生（管理员）
     *
     * @param body    {ids: [1,2,3]}
     * @param isAdmin 是否管理员
     * @return 结果
     */
    @PostMapping("/batch-delete")
    public ResultVo batchDelete(@RequestBody Map<String, List<Long>> body,
                               @RequestAttribute(value = "isAdmin", required = false) Integer isAdmin) {
        ResultVo forbidden = checkAdmin(isAdmin);
        if (forbidden != null) {
            return forbidden;
        }
        List<Long> ids = body == null ? null : body.get("ids");
        if (ids == null || ids.isEmpty()) {
            return ResultUtils.error("请选择要删除的学生");
        }
        Map<String, Object> stats = rosterCascadeService.deleteStudents(ids);
        return ResultUtils.success("已删除 " + stats.get("roster") + " 条，并清理对应学生账号与社团记录", stats);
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
        update.lambda()
                .eq(StudentRoster::getId, id)
                .set(StudentRoster::getStatus, status)
                .set(StudentRoster::getUpdateTime, new Date());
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
     * 导出花名册 CSV（按当前筛选条件，UTF-8 带 BOM）
     *
     * @param className 班级关键字
     * @param realName  姓名关键字
     * @param semester  学期
     * @param status    状态
     * @param isAdmin   是否管理员
     * @return CSV 文件
     */
    @GetMapping("/export")
    public ResponseEntity<byte[]> export(@RequestParam(required = false) String className,
                                         @RequestParam(required = false) String realName,
                                         @RequestParam(required = false) String semester,
                                         @RequestParam(required = false) Integer status,
                                         @RequestAttribute(value = "isAdmin", required = false) Integer isAdmin) {
        if (isAdmin == null || isAdmin != 1) {
            return ResponseEntity.status(403)
                    .body("没有权限执行该操作".getBytes(StandardCharsets.UTF_8));
        }
        QueryWrapper<StudentRoster> query = new QueryWrapper<>();
        query.lambda()
                .eq(StringUtils.isNotEmpty(semester), StudentRoster::getSemester, semester)
                .like(StringUtils.isNotEmpty(className), StudentRoster::getClassName, className)
                .like(StringUtils.isNotEmpty(realName), StudentRoster::getRealName, realName)
                .eq(status != null, StudentRoster::getStatus, status)
                .orderByAsc(StudentRoster::getClassName)
                .orderByAsc(StudentRoster::getId);
        List<StudentRoster> rows = studentRosterMapper.selectList(query);

        StringBuilder csv = new StringBuilder();
        csv.append('\uFEFF');
        csv.append("学期,班级,学号,姓名,性别,手机号,身份证,状态\r\n");
        for (StudentRoster row : rows) {
            boolean hasIdCard = row.getIdCardHash() != null
                    && !row.getIdCardHash().isBlank()
                    && !ID_CARD_PENDING.equals(row.getIdCardHash());
            csv.append(cell(row.getSemester())).append(',')
                    .append(cell(row.getClassName())).append(',')
                    .append(cell(row.getStudentNo())).append(',')
                    .append(cell(row.getRealName())).append(',')
                    .append(cell(row.getGender())).append(',')
                    .append(cell(row.getPhone())).append(',')
                    .append(hasIdCard ? "已录入" : "未录入").append(',')
                    .append(row.getStatus() != null && row.getStatus() == 1 ? "启用" : "停用")
                    .append("\r\n");
        }
        byte[] bytes = csv.toString().getBytes(StandardCharsets.UTF_8);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=roster-" + System.currentTimeMillis() + ".csv")
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .body(bytes);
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
            String[] titles = {"班级", "姓名", "学号", "身份证号", "手机号", "性别"};
            for (int i = 0; i < titles.length; i++) {
                header.createCell(i).setCellValue(titles[i]);
            }
            // 示例行：占位身份证号不通过校验，防止被原样导入真实库
            Row example = sheet.createRow(1);
            example.createCell(0).setCellValue("计算机2401");
            example.createCell(1).setCellValue("张三");
            example.createCell(2).setCellValue("20240101");
            example.createCell(3).setCellValue("3603xxxxxxxxxxxxxx");
            example.createCell(4).setCellValue("13800000000");
            example.createCell(5).setCellValue("男");
            sheet.setColumnWidth(0, 6000);
            sheet.setColumnWidth(1, 4000);
            sheet.setColumnWidth(2, 5000);
            sheet.setColumnWidth(3, 9000);
            sheet.setColumnWidth(4, 6000);
            sheet.setColumnWidth(5, 3000);
            workbook.write(out);
            return ResponseEntity.ok()
                    .header(HttpHeaders.CONTENT_DISPOSITION,
                            "attachment; filename=roster-template.xlsx")
                    .contentType(MediaType.APPLICATION_OCTET_STREAM)
                    .body(out.toByteArray());
        }
    }

    /**
     * 学期解析：入参为空时取库中最新学期，库为空才退回当前自然学期
     */
    /**
     * 学生所属社团（管理员）
     *
     * <p>链路：花名册行 → 账号 {@code stu_{id}} → member 行 → team。
     *
     * @param id      花名册ID
     * @param isAdmin 是否管理员
     * @return [{memberId, teamId, teamName, role, status, joinTime}]
     */
    @GetMapping("/{id}/teams")
    public ResultVo studentTeams(@PathVariable("id") Long id,
                                 @RequestAttribute(value = "isAdmin", required = false) Integer isAdmin) {
        ResultVo forbidden = checkAdmin(isAdmin);
        if (forbidden != null) {
            return forbidden;
        }
        StudentRoster roster = studentRosterMapper.selectById(id);
        if (roster == null) {
            return ResultUtils.error("学生不存在");
        }
        return ResultUtils.success("查询成功", rosterTeamService.listTeamsOfRoster(id));
    }

    /**
     * 把学生加入社团（管理员）
     *
     * @param id      花名册ID
     * @param body    {teamId, role?}
     * @param isAdmin 是否管理员
     * @return 结果
     */
    @PostMapping("/{id}/teams")
    public ResultVo addStudentTeam(@PathVariable("id") Long id,
                                   @RequestBody Map<String, String> body,
                                   @RequestAttribute(value = "isAdmin", required = false) Integer isAdmin) {
        ResultVo forbidden = checkAdmin(isAdmin);
        if (forbidden != null) {
            return forbidden;
        }
        Long teamId = parseLong(body == null ? null : body.get("teamId"));
        if (teamId == null) {
            return ResultUtils.error("请选择社团");
        }
        try {
            int role = parseStudentRole(body == null ? null : body.get("role"));
            return ResultUtils.success("已加入社团", rosterTeamService.addToTeam(id, teamId, role));
        } catch (IllegalArgumentException e) {
            return ResultUtils.error(e.getMessage(), StatusCode.BAD_REQUEST);
        }
    }

    /**
     * 调整学生在社团里的角色（管理员）
     *
     * @param id       花名册ID
     * @param memberId 成员记录ID
     * @param body     {role}
     * @param isAdmin  是否管理员
     * @return 结果
     */
    @PutMapping("/{id}/teams/{memberId}")
    public ResultVo updateStudentTeamRole(@PathVariable("id") Long id,
                                          @PathVariable("memberId") Long memberId,
                                          @RequestBody Map<String, String> body,
                                          @RequestAttribute(value = "isAdmin", required = false) Integer isAdmin) {
        ResultVo forbidden = checkAdmin(isAdmin);
        if (forbidden != null) {
            return forbidden;
        }
        try {
            int role = parseStudentRole(body == null ? null : body.get("role"));
            rosterTeamService.updateRole(id, memberId, role);
            return ResultUtils.success("已更新角色");
        } catch (IllegalArgumentException e) {
            return ResultUtils.error(e.getMessage(), StatusCode.BAD_REQUEST);
        }
    }

    /**
     * 把学生移出社团（管理员，逻辑删除）
     *
     * @param id       花名册ID
     * @param memberId 成员记录ID
     * @param isAdmin  是否管理员
     * @return 结果
     */
    @DeleteMapping("/{id}/teams/{memberId}")
    public ResultVo removeStudentTeam(@PathVariable("id") Long id,
                                      @PathVariable("memberId") Long memberId,
                                      @RequestAttribute(value = "isAdmin", required = false) Integer isAdmin) {
        ResultVo forbidden = checkAdmin(isAdmin);
        if (forbidden != null) {
            return forbidden;
        }
        try {
            rosterTeamService.removeMember(id, memberId);
            return ResultUtils.success("已移出社团");
        } catch (IllegalArgumentException e) {
            return ResultUtils.error(e.getMessage());
        }
    }

    private Long parseLong(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return Long.parseLong(value.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /**
     * 角色：0 普通成员 / 2 社长
     *
     * <p>v1.11：花名册是<b>学生</b>名单，学生不能被设成「指导教师」（role=3）。
     * 以前这里接受 0/2/3，管理员在下拉里选「指导教师」就把一个学生写成了指导教师，
     * 于是花名册里出现「指导教师」这种明显不对的录入。
     * 指导教师管理社团走「教师管理 → 绑定社团」，与花名册无关。
     */
    private int parseStudentRole(String value) {
        Long role = parseLong(value);
        if (role == null) {
            return 0;
        }
        int code = role.intValue();
        if (code == 3) {
            throw new IllegalArgumentException("学生不能被设为指导教师；指导教师请在「教师管理」里绑定社团");
        }
        return code == 2 ? 2 : 0;
    }

    private String resolveSemester(String semester) {
        if (StringUtils.isNotEmpty(semester)) {
            return semester.trim();
        }
        QueryWrapper<StudentRoster> query = new QueryWrapper<>();
        query.select("MAX(semester)");
        List<Object> values = studentRosterMapper.selectObjs(query);
        if (!values.isEmpty() && values.get(0) != null) {
            return String.valueOf(values.get(0));
        }
        return RosterUtils.currentGrade();
    }

    /**
     * v1.10 班级校验：年级下已维护班级名单时，只允许从名单里选；
     * 年级下还没有名单（首次使用）时自动把该班登记进名单，避免卡住补录。
     *
     * @param grade     年级（如 23级）
     * @param className 班级全称
     * @return 中文错误说明，合法返回 null
     */
    private String checkClassInList(String grade, String className) {
        if (StringUtils.isEmpty(grade) || StringUtils.isEmpty(className)) {
            return null;
        }
        if (!schoolClassService.hasClasses(grade)) {
            schoolClassService.ensureRegistered(grade, className);
            return null;
        }
        if (!schoolClassService.isRegistered(grade, className)) {
            return "班级「" + className + "」不在班级名单里，请先在「班级名单」中导入或新增该班级";
        }
        return null;
    }

    private long countByPhone(String semester, String phone, Long excludeId) {
        QueryWrapper<StudentRoster> query = new QueryWrapper<>();
        query.lambda()
                .eq(StudentRoster::getSemester, semester)
                .eq(StudentRoster::getPhone, phone)
                .ne(excludeId != null, StudentRoster::getId, excludeId);
        return studentRosterMapper.selectCount(query);
    }

    /**
     * 身份证号校验：允许留空（真实名单里常有缺失，留空即“未录入”）
     */
    private String checkIdCard(String idCard) {
        if (idCard.isEmpty()) {
            return null;
        }
        if (!idCard.matches("^\\d{17}[\\dXx]$")) {
            return "身份证号格式不正确（应为 18 位，末位可为 X）";
        }
        return null;
    }

    private String checkPhone(String phone) {
        if (phone.isEmpty()) {
            return null;
        }
        return phone.matches("^1\\d{10}$") ? null : "手机号格式不正确";
    }

    private String normalizeGender(String gender) {
        String value = trim(gender);
        if (value.isEmpty()) {
            return null;
        }
        if (value.contains("男")) {
            return "男";
        }
        if (value.contains("女")) {
            return "女";
        }
        return value.length() > 10 ? value.substring(0, 10) : value;
    }

    private String trim(String value) {
        return value == null ? "" : value.trim();
    }

    private String cell(String value) {
        if (value == null) {
            return "";
        }
        // v2.1.2 S-15：防止 Excel 把单元格当公式执行
        if (!value.isEmpty() && "=+-@\t\r".indexOf(value.charAt(0)) >= 0) {
            value = "'" + value;
        }
        if (value.contains(",") || value.contains("\"") || value.contains("\n")) {
            return "\"" + value.replace("\"", "\"\"") + "\"";
        }
        return value;
    }

    /**
     * 供其它模块复用：把某学期的学生姓名按班级分组
     *
     * @param semester 学期
     * @return {班级: [姓名...]}
     */
    public Map<String, List<String>> groupByClass(String semester) {
        QueryWrapper<StudentRoster> query = new QueryWrapper<>();
        query.lambda().eq(StudentRoster::getSemester, semester).eq(StudentRoster::getStatus, 1);
        List<StudentRoster> list = studentRosterMapper.selectList(query);
        Map<String, List<String>> result = new LinkedHashMap<>();
        for (StudentRoster roster : list) {
            result.computeIfAbsent(roster.getClassName(), k -> new ArrayList<>()).add(roster.getRealName());
        }
        return result;
    }

    /**
     * 统计某学期各班级人数
     *
     * @param semester 学期
     * @return [{className, total, enabled}]
     */
    public List<Map<String, Object>> classStats(String semester) {
        List<StudentRoster> list = studentRosterMapper.selectList(new QueryWrapper<StudentRoster>()
                .lambda().eq(StudentRoster::getSemester, semester));
        Map<String, List<StudentRoster>> grouped = list.stream()
                .collect(Collectors.groupingBy(StudentRoster::getClassName, LinkedHashMap::new, Collectors.toList()));
        List<Map<String, Object>> result = new ArrayList<>();
        for (Map.Entry<String, List<StudentRoster>> entry : grouped.entrySet()) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("className", entry.getKey());
            item.put("total", entry.getValue().size());
            item.put("enabled", entry.getValue().stream()
                    .filter(r -> r.getStatus() != null && r.getStatus() == 1).count());
            result.add(item);
        }
        return result;
    }
}
