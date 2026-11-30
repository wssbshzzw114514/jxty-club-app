package fun.wsss.web.leave.controller;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import fun.wsss.status.StatusCode;
import fun.wsss.utils.ResultUtils;
import fun.wsss.utils.ResultVo;
import fun.wsss.web.leave.entity.LeaveRequest;
import fun.wsss.web.leave.mapper.LeaveRequestMapper;
import fun.wsss.web.member.entity.Member;
import fun.wsss.web.member.service.MemberService;
import fun.wsss.web.permission.service.PermissionService;
import org.springframework.web.bind.annotation.*;

import java.util.Date;
import java.util.List;
import java.util.Map;

/**
 * 请假控制器
 *
 * <p>学生申请 → 管理该社团者（社长/指导教师/管理员）审批。
 * 审批结果供考勤报表使用：通过的请假与场次时间重叠时不计缺勤。
 *
 * @author backend-dev（jxty-club-app 阶段2）
 */
@RestController
@RequestMapping("/api/leave")
public class LeaveController {

    private final LeaveRequestMapper leaveRequestMapper;
    private final PermissionService permissionService;
    private final MemberService memberService;

    public LeaveController(LeaveRequestMapper leaveRequestMapper,
                           PermissionService permissionService,
                           MemberService memberService) {
        this.leaveRequestMapper = leaveRequestMapper;
        this.permissionService = permissionService;
        this.memberService = memberService;
    }

    /**
     * 学生申请请假
     *
     * @param body   {teamId, startTime, endTime, reason}
     * @param userId 当前用户
     * @return 结果
     */
    @PostMapping("/apply")
    public ResultVo apply(@RequestBody LeaveRequest body,
                          @RequestAttribute(value = "userId", required = false) Long userId) {
        if (userId == null) {
            return ResultUtils.error("未登录，请先登录", StatusCode.UNAUTHORIZED);
        }
        if (body == null || body.getTeamId() == null
                || body.getStartTime() == null || body.getEndTime() == null) {
            return ResultUtils.error("社团、开始时间、结束时间不能为空");
        }
        if (!body.getEndTime().after(body.getStartTime())) {
            return ResultUtils.error("结束时间必须晚于开始时间");
        }
        // 必须是该社团在册成员才能请假
        QueryWrapper<Member> memberCheck = new QueryWrapper<>();
        memberCheck.lambda()
                .eq(Member::getUserId, userId)
                .eq(Member::getTeamId, body.getTeamId())
                .eq(Member::getStatus, 1)
                .last("LIMIT 1");
        if (memberService.getOne(memberCheck) == null) {
            return ResultUtils.error("你不是该社团成员");
        }

        body.setId(null);
        body.setUserId(userId);
        body.setStatus(0);
        body.setCreateTime(new Date());
        return leaveRequestMapper.insert(body) > 0
                ? ResultUtils.success("申请已提交")
                : ResultUtils.error("提交失败");
    }

    /**
     * 审批列表（管理该社团者）
     *
     * @param teamId 社团ID
     * @param status 状态筛选（0/1/2，可选）
     * @param userId 当前用户
     * @return 请假列表
     */
    @GetMapping("/list")
    public ResultVo list(@RequestParam Long teamId,
                         @RequestParam(required = false) Integer status,
                         @RequestAttribute(value = "userId", required = false) Long userId) {
        if (userId == null) {
            return ResultUtils.error("未登录，请先登录", StatusCode.UNAUTHORIZED);
        }
        if (!permissionService.isClubManager(userId, teamId)) {
            return ResultUtils.error("没有该社团的管理权限", StatusCode.FORBIDDEN);
        }
        QueryWrapper<LeaveRequest> query = new QueryWrapper<>();
        query.lambda()
                .eq(LeaveRequest::getTeamId, teamId)
                .eq(status != null, LeaveRequest::getStatus, status)
                .orderByDesc(LeaveRequest::getId);
        return ResultUtils.success("查询成功", leaveRequestMapper.selectList(query));
    }

    /**
     * 审批（通过/驳回）
     *
     * @param id      请假ID
     * @param approve 是否通过
     * @param body    {comment?}
     * @param userId  当前用户
     * @return 结果
     */
    private ResultVo review(Long id, boolean approve, Map<String, String> body, Long userId) {
        if (userId == null) {
            return ResultUtils.error("未登录，请先登录", StatusCode.UNAUTHORIZED);
        }
        LeaveRequest leave = leaveRequestMapper.selectById(id);
        if (leave == null) {
            return ResultUtils.error("请假记录不存在");
        }
        if (!permissionService.isClubManager(userId, leave.getTeamId())) {
            return ResultUtils.error("没有该社团的管理权限", StatusCode.FORBIDDEN);
        }
        if (leave.getStatus() != null && leave.getStatus() != 0) {
            return ResultUtils.error("该申请已审批");
        }
        leave.setStatus(approve ? 1 : 2);
        leave.setReviewerId(userId);
        leave.setComment(body == null ? null : body.get("comment"));
        return leaveRequestMapper.updateById(leave) > 0
                ? ResultUtils.success(approve ? "已通过" : "已驳回")
                : ResultUtils.error("操作失败");
    }

    @PutMapping("/{id}/approve")
    public ResultVo approve(@PathVariable("id") Long id,
                            @RequestBody(required = false) Map<String, String> body,
                            @RequestAttribute(value = "userId", required = false) Long userId) {
        return review(id, true, body, userId);
    }

    @PutMapping("/{id}/reject")
    public ResultVo reject(@PathVariable("id") Long id,
                           @RequestBody(required = false) Map<String, String> body,
                           @RequestAttribute(value = "userId", required = false) Long userId) {
        return review(id, false, body, userId);
    }

    /**
     * 我的请假记录
     *
     * @param userId 当前用户
     * @return 请假列表
     */
    @GetMapping("/my")
    public ResultVo my(@RequestAttribute(value = "userId", required = false) Long userId) {
        if (userId == null) {
            return ResultUtils.error("未登录，请先登录", StatusCode.UNAUTHORIZED);
        }
        QueryWrapper<LeaveRequest> query = new QueryWrapper<>();
        query.lambda().eq(LeaveRequest::getUserId, userId).orderByDesc(LeaveRequest::getId);
        List<LeaveRequest> list = leaveRequestMapper.selectList(query);
        return ResultUtils.success("查询成功", list);
    }
}
