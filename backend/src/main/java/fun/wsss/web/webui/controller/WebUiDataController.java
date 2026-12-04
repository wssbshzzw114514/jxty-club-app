package fun.wsss.web.webui.controller;

import fun.wsss.status.StatusCode;
import fun.wsss.utils.ResultUtils;
import fun.wsss.utils.ResultVo;
import fun.wsss.web.user.entity.User;
import fun.wsss.web.user.service.UserService;
import fun.wsss.web.webui.service.DangerTokenService;
import fun.wsss.web.webui.service.DataManagementService;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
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
     * 当前业务数据概览（管理员）：重置前先看清楚会被清掉什么
     */
    @GetMapping("/data-overview")
    public ResultVo overview(@RequestAttribute(value = "isAdmin", required = false) Integer isAdmin) {
        ResultVo forbidden = checkAdmin(isAdmin);
        if (forbidden != null) {
            return forbidden;
        }
        return ResultUtils.success("查询成功", dataManagementService.overview());
    }

    /**
     * 导出业务数据（管理员）：返回 JSON
     */
    @GetMapping("/data-export")
    public ResultVo export(@RequestAttribute(value = "isAdmin", required = false) Integer isAdmin) {
        ResultVo forbidden = checkAdmin(isAdmin);
        if (forbidden != null) {
            return forbidden;
        }
        return ResultUtils.success("导出成功", dataManagementService.exportData());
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
        ResultVo forbidden = checkAdmin(isAdmin);
        if (forbidden != null) {
            return forbidden;
        }
        String action = body == null ? null : body.get("action");
        String phrase = body == null ? null : body.get("phrase");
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
     * 重置业务数据（管理员，多层确认）
     *
     * <p>清空社团 / 成员 / 考勤 / 请假 / 报表 / 新闻 / 申请 / 归档，
     * <b>保留</b>所有账号、权限与系统配置。重置后重启服务即回到部署初始状态
     * （22 个真实社团 + 2579 名花名册）。
     *
     * @param body {token}
     * @return 统计
     */
    @PostMapping("/data-reset")
    public ResultVo reset(@RequestBody(required = false) Map<String, String> body,
                          @RequestAttribute(value = "isAdmin", required = false) Integer isAdmin,
                          @RequestAttribute(value = "userId", required = false) Long userId) {
        ResultVo forbidden = checkAdmin(isAdmin);
        if (forbidden != null) {
            return forbidden;
        }
        String token = body == null ? null : body.get("token");
        if (!dangerTokenService.consume(token, DangerTokenService.ACTION_RESET_DATA, userId)) {
            return ResultUtils.error("确认令牌无效或已过期，请重新走一遍确认流程", StatusCode.FORBIDDEN);
        }
        try {
            Map<String, Object> stats = dataManagementService.resetBusinessData();
            return ResultUtils.success("业务数据已重置，账号与配置已保留", stats);
        } catch (Exception e) {
            return ResultUtils.error("重置失败：" + e.getMessage());
        }
    }

    /**
     * 导入业务数据（管理员，多层确认）
     *
     * @param body {token, data: 导出的 JSON}
     * @return 统计
     */
    @PostMapping("/data-import")
    public ResultVo importData(@RequestBody(required = false) Map<String, Object> body,
                               @RequestAttribute(value = "isAdmin", required = false) Integer isAdmin,
                               @RequestAttribute(value = "userId", required = false) Long userId) {
        ResultVo forbidden = checkAdmin(isAdmin);
        if (forbidden != null) {
            return forbidden;
        }
        String token = body == null ? null : String.valueOf(body.get("token"));
        if (!dangerTokenService.consume(token, DangerTokenService.ACTION_IMPORT_DATA, userId)) {
            return ResultUtils.error("确认令牌无效或已过期，请重新走一遍确认流程", StatusCode.FORBIDDEN);
        }
        Object raw = body == null ? null : body.get("data");
        if (!(raw instanceof Map)) {
            return ResultUtils.error("导入内容格式不正确", StatusCode.BAD_REQUEST);
        }
        try {
            @SuppressWarnings("unchecked")
            Map<String, Object> data = (Map<String, Object>) raw;
            Map<String, Object> stats = dataManagementService.importData(data);
            return ResultUtils.success("导入完成", stats);
        } catch (IllegalArgumentException e) {
            return ResultUtils.error(e.getMessage());
        } catch (Exception e) {
            return ResultUtils.error("导入失败：" + e.getMessage());
        }
    }

    private ResultVo checkAdmin(Integer isAdmin) {
        if (isAdmin == null || isAdmin != 1) {
            return ResultUtils.error("没有权限执行该操作", StatusCode.FORBIDDEN);
        }
        return null;
    }
}
