package fun.wsss.web.roster.controller;

import com.baomidou.mybatisplus.core.metadata.IPage;
import fun.wsss.status.StatusCode;
import fun.wsss.utils.ResultUtils;
import fun.wsss.utils.ResultVo;
import fun.wsss.web.roster.entity.GraduatedArchive;
import fun.wsss.web.roster.service.GraduationArchiveService;
import fun.wsss.web.webui.service.DangerTokenService;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 毕业学生批量清除与归档（v1.11.1）
 *
 * <p>路径挂在 {@code /api/roster/graduate/**} 下，自动沿用花名册模块的管理员与模块权限校验。
 * 所有写操作都先归档再删花名册；归档数据真实入库，可从归档页查看/导出/恢复。
 */
@RestController
@RequestMapping("/api/roster/graduate")
public class GraduationArchiveController {

    private final GraduationArchiveService service;
    private final DangerTokenService dangerTokenService;

    public GraduationArchiveController(GraduationArchiveService service,
                                       DangerTokenService dangerTokenService) {
        this.service = service;
        this.dangerTokenService = dangerTokenService;
    }

    private ResultVo checkAdmin(Integer isAdmin) {
        if (isAdmin == null || isAdmin != 1) {
            return ResultUtils.error("没有权限执行该操作", StatusCode.FORBIDDEN);
        }
        return null;
    }

    /** 上传毕业名单预览：只解析和匹配，不写库 */
    @PostMapping("/preview")
    public ResultVo preview(@RequestParam("file") MultipartFile file,
                            @RequestParam(required = false) String semester,
                            @RequestAttribute(value = "isAdmin", required = false) Integer isAdmin) {
        ResultVo forbidden = checkAdmin(isAdmin);
        if (forbidden != null) {
            return forbidden;
        }
        try {
            return ResultUtils.success("解析完成，请核对后再清除", service.preview(file, semester));
        } catch (IllegalArgumentException e) {
            return ResultUtils.error(e.getMessage(), StatusCode.BAD_REQUEST);
        }
    }

    /** 按上传名单批量毕业归档 */
    @PostMapping("/import")
    public ResultVo importFile(@RequestParam("file") MultipartFile file,
                               @RequestParam(required = false) String semester,
                               @RequestParam(required = false) String reason,
                               @RequestAttribute(value = "userId", required = false) Long userId,
                               @RequestAttribute(value = "username", required = false) String username,
                               @RequestAttribute(value = "isAdmin", required = false) Integer isAdmin) {
        ResultVo forbidden = checkAdmin(isAdmin);
        if (forbidden != null) {
            return forbidden;
        }
        try {
            Map<String, Object> stats = service.importAndArchive(file, semester, reason, userId, username);
            return ResultUtils.success("毕业清除完成：归档 " + stats.get("archived") + " 人", stats);
        } catch (IllegalArgumentException e) {
            return ResultUtils.error(e.getMessage(), StatusCode.BAD_REQUEST);
        }
    }

    /** 从花名册勾选后批量毕业归档：{ids:[rosterId...], reason?} */
    @PostMapping("/batch")
    public ResultVo batch(@RequestBody(required = false) Map<String, Object> body,
                          @RequestAttribute(value = "userId", required = false) Long userId,
                          @RequestAttribute(value = "username", required = false) String username,
                          @RequestAttribute(value = "isAdmin", required = false) Integer isAdmin) {
        ResultVo forbidden = checkAdmin(isAdmin);
        if (forbidden != null) {
            return forbidden;
        }
        List<?> raw = body == null ? null : (List<?>) body.get("ids");
        if (raw == null || raw.isEmpty()) {
            return ResultUtils.error("请先勾选要毕业归档的学生", StatusCode.BAD_REQUEST);
        }
        List<Long> ids = new java.util.ArrayList<>();
        for (Object item : raw) {
            try {
                if (item != null) ids.add(Long.valueOf(String.valueOf(item)));
            } catch (NumberFormatException ignored) {
                // 逐条过滤非法ID，不让一条脏数据毁掉整批
            }
        }
        Object reason = body.get("reason");
        Map<String, Object> stats = service.batchArchive(ids,
                reason == null ? null : String.valueOf(reason), userId, username);
        return ResultUtils.success("毕业清除完成：归档 " + stats.get("archived") + " 人", stats);
    }

    /** 归档分页列表 */
    @GetMapping("/list")
    public ResultVo list(@RequestParam(defaultValue = "1") Integer currentPage,
                         @RequestParam(defaultValue = "20") Integer pageSize,
                         @RequestParam(required = false) String keyword,
                         @RequestParam(required = false) String semester,
                         @RequestParam(required = false) String className,
                         @RequestAttribute(value = "isAdmin", required = false) Integer isAdmin) {
        ResultVo forbidden = checkAdmin(isAdmin);
        if (forbidden != null) {
            return forbidden;
        }
        IPage<GraduatedArchive> page = service.list(currentPage, pageSize, keyword, semester, className);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("records", page.getRecords());
        data.put("total", page.getTotal());
        data.put("current", page.getCurrent());
        data.put("size", page.getSize());
        data.put("pages", page.getPages());
        return ResultUtils.success("查询成功", data);
    }

    /** 归档页年级筛选（v1.12.2：在册 + 已归档年级实时聚合） */
    @GetMapping("/grades")
    public ResultVo grades(@RequestAttribute(value = "isAdmin", required = false) Integer isAdmin) {
        ResultVo forbidden = checkAdmin(isAdmin);
        if (forbidden != null) {
            return forbidden;
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("grades", service.grades());
        return ResultUtils.success("查询成功", data);
    }

    /** 归档批次列表（v1.12：按批次聚合，供「按批次批量恢复」） */
    @GetMapping("/batches")
    public ResultVo batches(@RequestAttribute(value = "isAdmin", required = false) Integer isAdmin) {
        ResultVo forbidden = checkAdmin(isAdmin);
        if (forbidden != null) {
            return forbidden;
        }
        return ResultUtils.success("查询成功", service.listBatches());
    }

    /** 按批次批量恢复（v1.12）：把该批次归档的学生全部恢复到花名册 */
    @PostMapping("/batch/{batchId}/restore")
    public ResultVo restoreBatch(@PathVariable("batchId") String batchId,
                                 @RequestAttribute(value = "isAdmin", required = false) Integer isAdmin) {
        ResultVo forbidden = checkAdmin(isAdmin);
        if (forbidden != null) {
            return forbidden;
        }
        try {
            Map<String, Object> result = service.restoreBatch(batchId);
            return ResultUtils.success("已恢复 " + result.get("restored") + " 名学生", result);
        } catch (IllegalArgumentException e) {
            return ResultUtils.error(e.getMessage(), StatusCode.BAD_REQUEST);
        }
    }

    /** 归档导出 CSV（UTF-8 BOM，Excel 直接打开不乱码） */
    @GetMapping("/export")
    public ResponseEntity<byte[]> export(@RequestParam(required = false) String keyword,
                                         @RequestParam(required = false) String semester,
                                         @RequestParam(required = false) String className,
                                         @RequestAttribute(value = "isAdmin", required = false) Integer isAdmin) {
        if (checkAdmin(isAdmin) != null) {
            return ResponseEntity.status(403).build();
        }
        String[] head = {"归档ID", "原花名册ID", "年级", "班级", "学号", "姓名", "性别", "手机号",
                "原社团", "清除原因", "清除时间", "操作人"};
        StringBuilder sb = new StringBuilder("\uFEFF");
        appendCsv(sb, head);
        for (GraduatedArchive row : service.allForExport(keyword, semester, className)) {
            appendCsv(sb, new String[]{
                    str(row.getId()), str(row.getRosterId()), str(row.getSemester()), str(row.getClassName()),
                    str(row.getStudentNo()), str(row.getRealName()), str(row.getGender()), str(row.getPhone()),
                    str(row.getTeamNames()), str(row.getReason()), str(row.getArchivedAt()), str(row.getArchivedByName())
            });
        }
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.parseMediaType("text/csv;charset=UTF-8"));
        headers.set(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename*=UTF-8''"
                + java.net.URLEncoder.encode("毕业归档.csv", StandardCharsets.UTF_8));
        return new ResponseEntity<>(sb.toString().getBytes(StandardCharsets.UTF_8), headers, 200);
    }

    /** 恢复归档学生到花名册（含社团身份） */
    @PostMapping("/{id}/restore")
    public ResultVo restore(@PathVariable("id") Long id,
                            @RequestAttribute(value = "isAdmin", required = false) Integer isAdmin) {
        ResultVo forbidden = checkAdmin(isAdmin);
        if (forbidden != null) {
            return forbidden;
        }
        try {
            return ResultUtils.success("已恢复到花名册", service.restore(id));
        } catch (IllegalArgumentException e) {
            return ResultUtils.error(e.getMessage(), StatusCode.BAD_REQUEST);
        }
    }

    /** 彻底删除归档记录（不可恢复） */
    @DeleteMapping("/{id}")
    public ResultVo purge(@PathVariable("id") Long id,
                          @RequestAttribute(value = "isAdmin", required = false) Integer isAdmin,
                          @RequestAttribute(value = "userId", required = false) Long userId) {
        ResultVo forbidden = checkAdmin(isAdmin);
        if (forbidden != null) {
            return forbidden;
        }
        // v2.1.2 S-14：彻底删除归档须在 120 秒密码确认窗口内
        if (!dangerTokenService.recentlyPasswordVerified(userId)) {
            return ResultUtils.error("请先输入管理员密码进行二次确认", StatusCode.FORBIDDEN);
        }
        return service.purge(id)
                ? ResultUtils.success("归档记录已彻底删除")
                : ResultUtils.error("归档记录不存在");
    }

    private void appendCsv(StringBuilder sb, String[] cells) {
        for (int i = 0; i < cells.length; i++) {
            if (i > 0) sb.append(',');
            String value = cells[i] == null ? "" : cells[i];
            // v2.1.2 S-15：防止 Excel 把单元格当公式执行
            if (!value.isEmpty() && "=+-@\t\r".indexOf(value.charAt(0)) >= 0) {
                value = "'" + value;
            }
            sb.append('"').append(value.replace("\"", "\"\"")).append('"');
        }
        sb.append('\r').append('\n');
    }

    private String str(Object value) {
        return value == null ? "" : String.valueOf(value);
    }
}
