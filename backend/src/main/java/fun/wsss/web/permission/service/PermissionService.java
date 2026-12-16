package fun.wsss.web.permission.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import fun.wsss.web.member.entity.Member;
import fun.wsss.web.member.service.MemberService;
import fun.wsss.web.user.entity.User;
import fun.wsss.web.user.service.UserService;
import org.springframework.stereotype.Service;

/**
 * 统一权限判定
 *
 * <p>社团管理操作的唯一入口：当前用户 is_admin=1（平台管理员），
 * 或在该社团的 member 记录中 role ∈ {2,3} 且 status=1
 * （2-社长 3-指导教师，二者完全同权；历史 role=1 社团管理员已废除）。
 *
 * @author backend-dev（jxty-club-app 阶段2）
 */
@Service
public class PermissionService {

    private final UserService userService;
    private final MemberService memberService;

    public PermissionService(UserService userService, MemberService memberService) {
        this.userService = userService;
        this.memberService = memberService;
    }

    /**
     * 是否可管理指定社团
     *
     * <p>社团管理员仅指社长（role=2）与指导教师（role=3）；
     * 历史 role=1 已废除，不再视为社团管理员。
     *
     * @param userId 当前用户
     * @param teamId 社团ID
     * @return 是否可管理
     */
    public boolean isClubManager(Long userId, Long teamId) {
        if (userId == null || teamId == null) {
            return false;
        }
        User user = userService.getById(userId);
        if (user != null && user.getIsAdmin() != null && user.getIsAdmin() == 1) {
            return true;
        }
        QueryWrapper<Member> query = new QueryWrapper<>();
        query.lambda()
                .eq(Member::getUserId, userId)
                .eq(Member::getTeamId, teamId)
                .eq(Member::getStatus, 1)
                // v1.14 P2-12：同一 (team,user) 可能同时留下 role=0 与 role=2 两行 status=1，
                // LIMIT 1 取到 role=0 会误判无权限。由 DB 过滤管理角色再取任一行。
                .in(Member::getRole, 2, 3)
                .last("LIMIT 1");
        Member member = memberService.getOne(query);
        return member != null && member.getRole() != null
                && (member.getRole() == 2 || member.getRole() == 3);
    }

    /**
     * 是否可发起/管理考勤（v1.3 收紧）
     *
     * <p>仅平台管理员（is_admin=1）、社长（role=2）、指导教师（role=3）可发起签到；
     * 历史角色（role=1，已废除）与普通成员（role=0）不可。
     *
     * @param userId 当前用户
     * @param teamId 社团ID
     * @return 是否可管理考勤
     */
    public boolean isAttendanceManager(Long userId, Long teamId) {
        if (userId == null || teamId == null) {
            return false;
        }
        User user = userService.getById(userId);
        if (user != null && user.getIsAdmin() != null && user.getIsAdmin() == 1) {
            return true;
        }
        QueryWrapper<Member> query = new QueryWrapper<>();
        query.lambda()
                .eq(Member::getUserId, userId)
                .eq(Member::getTeamId, teamId)
                .eq(Member::getStatus, 1)
                .in(Member::getRole, 2, 3)
                .last("LIMIT 1");
        Member member = memberService.getOne(query);
        return member != null && member.getRole() != null
                && (member.getRole() == 2 || member.getRole() == 3);
    }
}
