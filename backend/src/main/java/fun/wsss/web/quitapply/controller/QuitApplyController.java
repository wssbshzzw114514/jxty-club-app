package fun.wsss.web.quitapply.controller;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import fun.wsss.status.StatusCode;
import fun.wsss.utils.ResultUtils;
import fun.wsss.utils.ResultVo;
import fun.wsss.web.member.entity.Member;
import fun.wsss.web.member.service.MemberService;
import fun.wsss.web.notification.service.NotificationService;
import fun.wsss.web.permission.service.PermissionService;
import fun.wsss.web.quitapply.entity.QuitApply;
import fun.wsss.web.quitapply.entity.QuitApplyVo;
import fun.wsss.web.quitapply.mapper.QuitApplyMapper;
import fun.wsss.web.quitapply.service.QuitApplyService;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.Date;
import java.util.List;
import java.util.Map;

/**
 * 申请退出社团（v1.3）
 *
 * <p>学生提交退出申请，社长/指导教师/平台管理员审核；通过后 member.status=0（逻辑退出）。
 *
 * @author backend-dev（jxty-club-app v1.3）
 */
@RestController
@RequestMapping("/api/quit-apply")
public class QuitApplyController {

    private final QuitApplyService quitApplyService;
    private final QuitApplyMapper quitApplyMapper;
    private final MemberService memberService;
    private final PermissionService permissionService;
    private final NotificationService notificationService;

    public QuitApplyController(QuitApplyService quitApplyService,
                               QuitApplyMapper quitApplyMapper,
                               MemberService memberService,
                               PermissionService permissionService,
                               NotificationService notificationService) {
        this.quitApplyService = quitApplyService;
        this.quitApplyMapper = quitApplyMapper;
        this.memberService = memberService;
        this.permissionService = permissionService;
        this.notificationService = notificationService;
    }

    private static ResultVo forbidden(String msg) {
        return ResultUtils.error(msg, StatusCode.FORBIDDEN);
    }

    /**
     * 提交退出申请
     *
     * @param body   {teamId, reason?}
     * @param userId 当前用户
     * @return 结果
     */
    @PostMapping
    public ResultVo submit(@RequestBody Map<String, String> body,
                           @RequestAttribute(value = "userId", required = false) Long userId) {
        if (userId == null) {
            return ResultUtils.error("未登录，请先登录", StatusCode.UNAUTHORIZED);
        }
        Long teamId = parseLong(body == null ? null : body.get("teamId"));
        String reason = body == null ? null : body.get("reason");
        if (teamId == null) {
            return ResultUtils.error("请选择社团", StatusCode.BAD_REQUEST);
        }

        QueryWrapper<Member> memberCheck = new QueryWrapper<>();
        memberCheck.lambda().eq(Member::getTeamId, teamId).eq(Member::getUserId, userId)
                .eq(Member::getStatus, 1);
        Member member = memberService.getOne(memberCheck);
        if (member == null) {
            return ResultUtils.error("你不在该社团中", StatusCode.BAD_REQUEST);
        }

        QueryWrapper<QuitApply> pending = new QueryWrapper<>();
        pending.lambda().eq(QuitApply::getTeamId, teamId).eq(QuitApply::getUserId, userId)
                .eq(QuitApply::getStatus, 0);
        if (quitApplyService.count(pending) > 0) {
            return ResultUtils.error("你已提交过退出申请，请等待审核", StatusCode.BAD_REQUEST);
        }

        QuitApply apply = new QuitApply();
        apply.setMemberId(member.getId());
        apply.setTeamId(teamId);
        apply.setUserId(userId);
        apply.setReason(reason);
        apply.setStatus(0);
        apply.setApplyTime(new Date());
        return quitApplyService.save(apply)
                ? ResultUtils.success("退出申请已提交，等待审核")
                : ResultUtils.error("提交失败");
    }

    /**
     * 退出申请列表（社长/指导教师/管理员看本社团）
     *
     * @param teamId  社团ID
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
        if (!admin) {
            if (teamId == null) {
                return ResultUtils.error("请指定社团", StatusCode.FORBIDDEN);
            }
            if (!permissionService.isClubManager(userId, teamId)) {
                return forbidden("没有该社团的管理权限");
            }
        }
        List<QuitApplyVo> list = quitApplyMapper.selectQuitApplyList(teamId, null, status);
        return ResultUtils.success("查询成功", list);
    }

    /**
     * 通过退出申请
     *
     * @param id      申请ID
     * @param userId  审批人
     * @param isAdmin 是否管理员
     * @return 结果
     */
    @Transactional(rollbackFor = Exception.class)
    @PutMapping("/{id}/approve")
    public ResultVo approve(@PathVariable("id") Long id,
                            @RequestAttribute(value = "userId", required = false) Long userId,
                            @RequestAttribute(value = "isAdmin", required = false) Integer isAdmin) {
        QuitApply apply = quitApplyService.getById(id);
        if (apply == null) {
            return ResultUtils.error("申请不存在");
        }
        if (!canReview(apply, userId, isAdmin)) {
            return forbidden("没有该社团的管理权限");
        }
        // v2.1.3 P1-01：原子抢占 status=0，防止并发重复审批
        com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<QuitApply> claim =
                new com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<>();
        claim.set(QuitApply::getStatus, 1)
                .set(QuitApply::getReviewerId, userId)
                .set(QuitApply::getReviewTime, new Date())
                .eq(QuitApply::getId, id)
                .eq(QuitApply::getStatus, 0);
        if (!quitApplyService.update(claim)) {
            return ResultUtils.error("该申请已处理");
        }

        QueryWrapper<Member> memberCheck = new QueryWrapper<>();
        memberCheck.lambda().eq(Member::getTeamId, apply.getTeamId())
                .eq(Member::getUserId, apply.getUserId()).eq(Member::getStatus, 1);
        for (Member member : memberService.list(memberCheck)) {
            member.setStatus(0);
            memberService.updateById(member);
        }

        notificationService.push(apply.getUserId(), "quit", "退出申请已通过",
                "你退出社团的申请已通过", "/me/clubs");
        return ResultUtils.success("已通过");
    }

    /**
     * 驳回退出申请
     *
     * @param id      申请ID
     * @param userId  审批人
     * @param isAdmin 是否管理员
     * @return 结果
     */
    @Transactional(rollbackFor = Exception.class)
    @PutMapping("/{id}/reject")
    public ResultVo reject(@PathVariable("id") Long id,
                           @RequestAttribute(value = "userId", required = false) Long userId,
                           @RequestAttribute(value = "isAdmin", required = false) Integer isAdmin) {
        QuitApply apply = quitApplyService.getById(id);
        if (apply == null) {
            return ResultUtils.error("申请不存在");
        }
        if (!canReview(apply, userId, isAdmin)) {
            return forbidden("没有该社团的管理权限");
        }
        com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<QuitApply> claim =
                new com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<>();
        claim.set(QuitApply::getStatus, 2)
                .set(QuitApply::getReviewerId, userId)
                .set(QuitApply::getReviewTime, new Date())
                .eq(QuitApply::getId, id)
                .eq(QuitApply::getStatus, 0);
        if (!quitApplyService.update(claim)) {
            return ResultUtils.error("该申请已处理");
        }
        notificationService.push(apply.getUserId(), "quit", "退出申请被驳回",
                "你退出社团的申请未通过", "/me/clubs");
        return ResultUtils.success("已驳回");
    }

    private boolean canReview(QuitApply apply, Long userId, Integer isAdmin) {
        if (isAdmin != null && isAdmin == 1) {
            return true;
        }
        return userId != null && permissionService.isClubManager(userId, apply.getTeamId());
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
