package fun.wsss.web.joinapply.controller;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import fun.wsss.status.StatusCode;
import fun.wsss.utils.ResultUtils;
import fun.wsss.utils.ResultVo;
import fun.wsss.web.joinapply.entity.JoinApply;
import fun.wsss.web.joinapply.entity.JoinApplyVo;
import fun.wsss.web.joinapply.mapper.JoinApplyMapper;
import fun.wsss.web.joinapply.service.JoinApplyService;
import fun.wsss.web.member.entity.Member;
import fun.wsss.web.member.service.MemberService;
import fun.wsss.web.notification.service.NotificationService;
import fun.wsss.web.permission.service.PermissionService;
import fun.wsss.web.roster.util.RosterUtils;
import fun.wsss.web.team.entity.Team;
import fun.wsss.web.team.service.TeamService;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.Date;
import java.util.List;
import java.util.Map;

/**
 * 申请加入社团（v1.3）
 *
 * <p>学生提交班级/姓名/联系方式/身份证号，等待社长/指导教师/平台管理员审核；
 * 身份证号只存 SHA-256 哈希与脱敏串，任何接口不返回明文。
 *
 * @author backend-dev（jxty-club-app v1.3）
 */
@RestController
@RequestMapping("/api/join-apply")
public class JoinApplyController {

    private static final String ID_CARD_18 = "^\\d{17}[\\dXx]$";
    private static final String PHONE_11 = "^1\\d{10}$";

    private final JoinApplyService joinApplyService;
    private final JoinApplyMapper joinApplyMapper;
    private final MemberService memberService;
    private final TeamService teamService;
    private final PermissionService permissionService;
    private final NotificationService notificationService;
    private final fun.wsss.web.config.service.SysConfigService sysConfigService;

    public JoinApplyController(JoinApplyService joinApplyService,
                               JoinApplyMapper joinApplyMapper,
                               MemberService memberService,
                               TeamService teamService,
                               PermissionService permissionService,
                               NotificationService notificationService,
                               fun.wsss.web.config.service.SysConfigService sysConfigService) {
        this.joinApplyService = joinApplyService;
        this.joinApplyMapper = joinApplyMapper;
        this.memberService = memberService;
        this.teamService = teamService;
        this.permissionService = permissionService;
        this.notificationService = notificationService;
        this.sysConfigService = sysConfigService;
    }

    private static ResultVo forbidden(String msg) {
        return ResultUtils.error(msg, StatusCode.FORBIDDEN);
    }

    /** 身份证号脱敏（前 3 后 4），如 320***********1234 */
    private static String maskIdCard(String idCard) {
        if (idCard == null || idCard.length() < 7) {
            return idCard;
        }
        String head = idCard.substring(0, 3);
        String tail = idCard.substring(idCard.length() - 4);
        int mid = idCard.length() - 7;
        return head + "*".repeat(Math.max(0, mid)) + tail;
    }

    /**
     * 提交加入申请
     *
     * @param body   {teamId, className, realName, phone, idCard}
     * @param userId 当前用户
     * @return 结果
     */
    @PostMapping
    public ResultVo submit(@RequestBody Map<String, String> body,
                           @RequestAttribute(value = "userId", required = false) Long userId) {
        if (userId == null) {
            return ResultUtils.error("未登录，请先登录", StatusCode.UNAUTHORIZED);
        }
        // 后台可关闭「学生自主提交入团申请」，关闭后只能由管理员添加成员
        if (!Boolean.parseBoolean(sysConfigService.getValue("join.apply.enabled", "true"))) {
            return ResultUtils.error("当前未开放自主申请入团，请联系社团管理员",
                    StatusCode.BAD_REQUEST);
        }
        Long teamId = parseLong(body == null ? null : body.get("teamId"));
        String className = body == null ? null : trim(body.get("className"));
        String realName = body == null ? null : trim(body.get("realName"));
        String phone = body == null ? null : trim(body.get("phone"));
        String idCard = body == null ? null : trim(body.get("idCard"));

        if (teamId == null) {
            return ResultUtils.error("请选择社团", StatusCode.BAD_REQUEST);
        }
        if (isEmpty(className) || isEmpty(realName) || isEmpty(phone) || isEmpty(idCard)) {
            return ResultUtils.error("请完整填写班级、姓名、联系方式、身份证号", StatusCode.BAD_REQUEST);
        }
        if (!idCard.matches(ID_CARD_18)) {
            return ResultUtils.error("身份证号格式不正确", StatusCode.BAD_REQUEST);
        }
        if (!phone.matches(PHONE_11)) {
            return ResultUtils.error("联系方式格式不正确", StatusCode.BAD_REQUEST);
        }
        Team team = teamService.getById(teamId);
        if (team == null) {
            return ResultUtils.error("社团不存在", StatusCode.BAD_REQUEST);
        }

        // 已是成员
        QueryWrapper<Member> memberCheck = new QueryWrapper<>();
        memberCheck.lambda().eq(Member::getTeamId, teamId).eq(Member::getUserId, userId)
                .eq(Member::getStatus, 1);
        if (memberService.count(memberCheck) > 0) {
            return ResultUtils.error("你已是该社团成员", StatusCode.BAD_REQUEST);
        }
        // 重复待审
        QueryWrapper<JoinApply> pending = new QueryWrapper<>();
        pending.lambda().eq(JoinApply::getTeamId, teamId).eq(JoinApply::getUserId, userId)
                .eq(JoinApply::getStatus, 0);
        if (joinApplyService.count(pending) > 0) {
            return ResultUtils.error("你已提交过该社团的申请，请等待审核", StatusCode.BAD_REQUEST);
        }

        JoinApply apply = new JoinApply();
        apply.setTeamId(teamId);
        apply.setUserId(userId);
        apply.setClassName(className);
        apply.setRealName(realName);
        apply.setPhone(phone);
        apply.setIdCardHash(RosterUtils.hashIdCard(idCard));
        apply.setIdCardMask(maskIdCard(idCard));
        apply.setStatus(0);
        apply.setApplyTime(new Date());
        return joinApplyService.save(apply)
                ? ResultUtils.success("申请已提交，等待社长审核")
                : ResultUtils.error("提交失败");
    }

    /**
     * 我的申请记录
     *
     * @param userId 当前用户
     * @return 申请列表
     */
    @GetMapping("/my")
    public ResultVo my(@RequestAttribute(value = "userId", required = false) Long userId) {
        if (userId == null) {
            return ResultUtils.error("未登录，请先登录", StatusCode.UNAUTHORIZED);
        }
        List<JoinApplyVo> list = joinApplyMapper.selectJoinApplyList(null, userId, null);
        return ResultUtils.success("查询成功", list);
    }

    /**
     * 申请列表（社长/指导教师/平台管理员看本社团）
     *
     * @param teamId  社团ID（管理员可空=全部）
     * @param status  状态（可选）
     * @param userId  当前用户
     * @param isAdmin 是否管理员
     * @return 申请列表
     */
    @GetMapping("/list")
    public ResultVo list(@RequestParam(required = false) Long teamId,
                         @RequestParam(required = false) Integer status,
                         @RequestAttribute(value = "userId", required = false) Long userId,
                         @RequestAttribute(value = "isAdmin", required = false) Integer isAdmin) {
        if (userId == null) {
            return ResultUtils.error("未登录，请先登录", StatusCode.UNAUTHORIZED);
        }
        boolean admin = isAdmin != null && isAdmin == 1;
        Long effectiveTeam = teamId;
        if (!admin) {
            if (teamId == null) {
                return ResultUtils.error("请指定社团", StatusCode.FORBIDDEN);
            }
            if (!permissionService.isClubManager(userId, teamId)) {
                return forbidden("没有该社团的管理权限");
            }
        }
        List<JoinApplyVo> list = joinApplyMapper.selectJoinApplyList(effectiveTeam, null, status);
        return ResultUtils.success("查询成功", list);
    }

    /**
     * 通过申请（成为普通成员）
     *
     * @param id     申请ID
     * @param userId 当前审批人
     * @param isAdmin 是否管理员
     * @return 结果
     */
    @Transactional(rollbackFor = Exception.class)
    @PutMapping("/{id}/approve")
    public ResultVo approve(@PathVariable("id") Long id,
                            @RequestAttribute(value = "userId", required = false) Long userId,
                            @RequestAttribute(value = "isAdmin", required = false) Integer isAdmin) {
        JoinApply apply = joinApplyService.getById(id);
        if (apply == null) {
            return ResultUtils.error("申请不存在");
        }
        if (!canReview(apply, userId, isAdmin)) {
            return forbidden("没有该社团的管理权限");
        }
        // v2.1.3 P1-01：原子抢占 status=0，防止并发重复审批；同事务保证成员写入与审批一致
        com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<JoinApply> claim =
                new com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<>();
        claim.set(JoinApply::getStatus, 1)
                .set(JoinApply::getReviewerId, userId)
                .set(JoinApply::getReviewTime, new Date())
                .eq(JoinApply::getId, id)
                .eq(JoinApply::getStatus, 0);
        if (!joinApplyService.update(claim)) {
            return ResultUtils.error("该申请已处理");
        }

        // 已是成员则不再重复加
        QueryWrapper<Member> memberCheck = new QueryWrapper<>();
        memberCheck.lambda().eq(Member::getTeamId, apply.getTeamId())
                .eq(Member::getUserId, apply.getUserId()).eq(Member::getStatus, 1);
        if (memberService.count(memberCheck) == 0) {
            Member member = new Member();
            member.setTeamId(apply.getTeamId());
            member.setUserId(apply.getUserId());
            member.setRole(0);
            member.setStatus(1);
            member.setJoinTime(new Date());
            memberService.save(member);
        }

        notificationService.push(apply.getUserId(), "join", "入团申请已通过",
                "你加入社团的申请已通过", "/me/clubs");
        return ResultUtils.success("已通过");
    }

    /**
     * 驳回申请
     *
     * @param id     申请ID
     * @param body   {comment}
     * @param userId 审批人
     * @param isAdmin 是否管理员
     * @return 结果
     */
    @Transactional(rollbackFor = Exception.class)
    @PutMapping("/{id}/reject")
    public ResultVo reject(@PathVariable("id") Long id,
                           @RequestBody(required = false) Map<String, String> body,
                           @RequestAttribute(value = "userId", required = false) Long userId,
                           @RequestAttribute(value = "isAdmin", required = false) Integer isAdmin) {
        JoinApply apply = joinApplyService.getById(id);
        if (apply == null) {
            return ResultUtils.error("申请不存在");
        }
        if (!canReview(apply, userId, isAdmin)) {
            return forbidden("没有该社团的管理权限");
        }
        com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<JoinApply> claim =
                new com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<>();
        claim.set(JoinApply::getStatus, 2)
                .set(JoinApply::getReviewerId, userId)
                .set(JoinApply::getReviewTime, new Date())
                .set(JoinApply::getReviewComment, body == null ? null : body.get("comment"))
                .eq(JoinApply::getId, id)
                .eq(JoinApply::getStatus, 0);
        if (!joinApplyService.update(claim)) {
            return ResultUtils.error("该申请已处理");
        }
        notificationService.push(apply.getUserId(), "join", "入团申请被驳回",
                body == null || body.get("comment") == null ? "申请未通过" : "申请未通过：" + body.get("comment"),
                "/me/clubs");
        return ResultUtils.success("已驳回");
    }

    private boolean canReview(JoinApply apply, Long userId, Integer isAdmin) {
        if (isAdmin != null && isAdmin == 1) {
            return true;
        }
        return userId != null && permissionService.isClubManager(userId, apply.getTeamId());
    }

    private static boolean isEmpty(String s) {
        return s == null || s.isBlank();
    }

    private static String trim(String s) {
        return s == null ? null : s.trim();
    }

    private static Long parseLong(String s) {
        if (s == null || s.isBlank()) {
            return null;
        }
        try {
            return Long.valueOf(s.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
