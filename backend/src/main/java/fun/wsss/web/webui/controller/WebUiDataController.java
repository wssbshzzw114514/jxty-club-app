package fun.wsss.web.webui.controller;

import fun.wsss.status.StatusCode;
import fun.wsss.utils.ResultUtils;
import fun.wsss.utils.ResultVo;
import fun.wsss.web.permission.PermissionCatalog;
import fun.wsss.web.user.entity.User;
import fun.wsss.web.user.service.UserService;
import fun.wsss.web.webui.service.DangerTokenService;
import fun.wsss.web.webui.service.DataManagementService;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 数据管理（导出 / 导入 / 重置）—— v1.8 新增
 *
 * <p><b>多层确认</b>：重置与导入属于不可逆的高危操作，接口设计上强制三步：
 * <ol>
 *   <li>先调 {@code POST /api/user/verify-password} 校验当前管理员密码；</li>
 *   <li>再调 {@code POST /api/webui/danger-token}，带上动作名与确认口令，
 *       服务端签发 60 秒有效、一次性的一次性令牌；</li>
 *   <li>执行重置/导入时必须带上该令牌，服务端核对动作名、发起人与有效期后立即作废。</li>
 * </ol>
 * 少了任何一步都会被拒绝，因此「误点一次就清空数据」这种事不会发生。
 *
 * <p>另外还要求输入确认口令（服务端约定，见 {@link #CONFIRM_PHRASE}），
 * 避免手滑或输入法联想把口令填错。
 *
 * @author backend-dev（v1.8）
 */
@RestController
@RequestMapping("/api/webui")
public class WebUiDataController {

    /** 确认口令：前端必须原样输入，粘贴错字就执行不了 */
    public static final String CONFIRM_PHRASE = "重置数据";

    private final DataManagementService dataManagementService;
    private final DangerTokenService dangerTokenService;
    private final UserService userService;

    public WebUiDataController(DataManagementService dataManagementService,
                               DangerTokenService dangerTokenService,
                               UserService userService) {
        this.dataManagementService = dataManagementService;
        this.dangerTokenService = dangerTokenService;
        this.userService = userService;
    }

    /**
     * 数据模块清单（管理员）：前端渲染“要导出/导入/重置哪些数据”的勾选项
     */
    @GetMapping("/data-modules")
    public ResultVo modules(@RequestAttribute(value = "isAdmin", required = false) Integer isAdmin,
                            @RequestAttribute(value = "userId", required = false) Long userId) {
        ResultVo forbidden = checkAdmin(isAdmin, userId);
        if (forbidden != null) {
            return forbidden;
        }
        return ResultUtils.success("查询成功", dataManagementService.moduleCatalog());
    }

    /**
     * 当前业务数据概览（管理员）：重置前先看清楚会被清掉什么
     */
    @GetMapping("/data-overview")
    public ResultVo overview(@RequestAttribute(value = "isAdmin", required = false) Integer isAdmin,
                             @RequestAttribute(value = "userId", required = false) Long userId) {
        ResultVo forbidden = checkAdmin(isAdmin, userId);
        if (forbidden != null) {
            return forbidden;
        }
        return ResultUtils.success("查询成功", dataManagementService.overview());
    }

    /**
     * 导出数据（管理员）
     *
     * @param modules 逗号分隔的模块 key，空表示全部
     */
    @GetMapping("/data-export")
    public ResultVo export(@RequestParam(value = "modules", required = false) String modules,
                           @RequestAttribute(value = "isAdmin", required = false) Integer isAdmin,
                           @RequestAttribute(value = "userId", required = false) Long userId) {
        ResultVo forbidden = checkAdmin(isAdmin, userId);
        if (forbidden != null) {
            return forbidden;
        }
        return ResultUtils.success("导出成功",
                dataManagementService.exportData(splitModules(modules)));
    }

    /**
     * 签发高危操作一次性令牌（管理员）
     *
     * <p>调用前必须已经通过 {@code POST /api/user/verify-password} 校验密码。
     *
     * @param body {action: reset-data|import-data, phrase: 确认口令}
     * @return {token, action, expiresIn}
     */
    @PostMapping("/danger-token")
    public ResultVo dangerToken(@RequestBody(required = false) Map<String, String> body,
                                @RequestAttribute(value = "isAdmin", required = false) Integer isAdmin,
                                @RequestAttribute(value = "userId", required = false) Long userId) {
        ResultVo forbidden = checkAdmin(isAdmin, userId);
        if (forbidden != null) {
            return forbidden;
        }
        String action = body == null ? null : body.get("action");
        String phrase = body == null ? null : body.get("phrase");
        // v1.14 P1-03：必须携带 verify-password 成功后签发的一次性密码凭据。
        // 只有固定口令 + 管理员 token 是不够的（那两者都可被绕过/复用）。
        String proof = body == null ? null : body.get("proof");
        if (proof == null || proof.isBlank()
                || !dangerTokenService.consumePasswordProof(proof.trim(), userId)) {
            return ResultUtils.error("请先在上方完成管理员密码校验", StatusCode.FORBIDDEN);
        }
        if (action == null || action.isBlank()) {
            return ResultUtils.error("缺少操作类型", StatusCode.BAD_REQUEST);
        }
        if (!DangerTokenService.ACTION_RESET_DATA.equals(action)
                && !DangerTokenService.ACTION_IMPORT_DATA.equals(action)) {
            return ResultUtils.error("不支持的操作类型", StatusCode.BAD_REQUEST);
        }
        if (!CONFIRM_PHRASE.equals(phrase == null ? null : phrase.trim())) {
            return ResultUtils.error("确认口令不正确，请输入「" + CONFIRM_PHRASE + "」", StatusCode.BAD_REQUEST);
        }
        String token = dangerTokenService.issue(action, userId);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("token", token);
        data.put("action", action);
        data.put("expiresIn", 60);
        return ResultUtils.success("已签发一次性令牌", data);
    }

    /**
     * 重置所选数据模块（管理员，多层确认）
     *
     * <p>只清空 body.modules 指定的模块；不传则清空全部数据模块。
     * 超管账号无论选择哪些模块都会被完整保留。
     *
     * @param body {token, modules?:["teams","roster"...]}
     * @return 统计
     */
    @PostMapping("/data-reset")
    public ResultVo reset(@RequestBody(required = false) Map<String, Object> body,
                          @RequestAttribute(value = "isAdmin", required = false) Integer isAdmin,
                          @RequestAttribute(value = "userId", required = false) Long userId) {
        ResultVo forbidden = checkAdmin(isAdmin, userId);
        if (forbidden != null) {
            return forbidden;
        }
        String token = body == null ? null : String.valueOf(body.get("token"));
        if (!dangerTokenService.consume(token, DangerTokenService.ACTION_RESET_DATA, userId)) {
            return ResultUtils.error("确认令牌无效或已过期，请重新走一遍确认流程", StatusCode.FORBIDDEN);
        }
        try {
            List<String> modules = asStringList(body == null ? null : body.get("modules"));
            Map<String, Object> stats = dataManagementService.resetData(modules);
            return ResultUtils.success("所选数据已重置，超管账号始终保留", stats);
        } catch (IllegalArgumentException e) {
            return ResultUtils.error(e.getMessage(), StatusCode.BAD_REQUEST);
        } catch (Exception e) {
            return ResultUtils.error("重置失败，请稍后重试或查看服务端日志");
        }
    }

    /**
     * 导入备份（管理员，多层确认）
     *
     * @param body {token, modules?:[...], data: 导出的备份文件内容}
     * @return 各模块重建条数
     */
    @PostMapping("/data-import")
    public ResultVo importData(@RequestBody(required = false) Map<String, Object> body,
                               @RequestAttribute(value = "isAdmin", required = false) Integer isAdmin,
                               @RequestAttribute(value = "userId", required = false) Long userId) {
        ResultVo forbidden = checkAdmin(isAdmin, userId);
        if (forbidden != null) {
            return forbidden;
        }
        String token = body == null ? null : String.valueOf(body.get("token"));
        if (!dangerTokenService.consume(token, DangerTokenService.ACTION_IMPORT_DATA, userId)) {
            return ResultUtils.error("确认令牌无效或已过期，请重新走一遍确认流程", StatusCode.FORBIDDEN);
        }
        Object raw = body == null ? null : body.get("data");
        if (!(raw instanceof Map)) {
            return ResultUtils.error("导入内容格式不正确，请选择本系统导出的 JSON 备份文件",
                    StatusCode.BAD_REQUEST);
        }
        try {
            @SuppressWarnings("unchecked")
            Map<String, Object> payload = (Map<String, Object>) raw;
            if (!payload.containsKey("data")) {
                // 兼容只传 data 节点的旧格式
                Map<String, Object> wrapper = new LinkedHashMap<>();
                wrapper.put("data", payload);
                payload = wrapper;
            }
            List<String> modules = asStringList(body == null ? null : body.get("modules"));
            Map<String, Object> stats = dataManagementService.importData(payload, modules);
            return ResultUtils.success("导入完成，超管账号已保留", stats);
        } catch (IllegalArgumentException e) {
            return ResultUtils.error(e.getMessage(), StatusCode.BAD_REQUEST);
        } catch (Exception e) {
            return ResultUtils.error("导入失败，数据已回滚，请检查备份文件后重试");
        }
    }

    /** 逗号分隔的模块串 → 列表 */
    private List<String> splitModules(String modules) {
        if (modules == null || modules.isBlank()) {
            return List.of();
        }
        List<String> list = new java.util.ArrayList<>();
        for (String part : modules.split(",")) {
            if (!part.isBlank()) {
                list.add(part.trim());
            }
        }
        return list;
    }

    private List<String> asStringList(Object raw) {
        List<String> list = new java.util.ArrayList<>();
        if (raw instanceof List<?> items) {
            for (Object item : items) {
                if (item != null) {
                    list.add(String.valueOf(item));
                }
            }
        }
        return list;
    }

    /**
     * 数据管理接口统一收口到超级管理员：token 里的 isAdmin 只做第一道粗筛，
     * 真正以数据库中的 is_super 为准（普通管理员 isAdmin=1 也必须被拒）。
     */
    private ResultVo checkAdmin(Integer isAdmin, Long userId) {
        if (isAdmin == null || isAdmin != 1 || userId == null) {
            return ResultUtils.error("没有权限执行该操作", StatusCode.FORBIDDEN);
        }
        User current = userService.getById(userId);
        if (current == null || !PermissionCatalog.isSuper(current)) {
            return ResultUtils.error("数据管理仅超级管理员可执行", StatusCode.FORBIDDEN);
        }
        return null;
    }
}
