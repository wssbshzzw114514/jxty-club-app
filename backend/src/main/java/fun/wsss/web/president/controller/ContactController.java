package fun.wsss.web.president.controller;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import fun.wsss.status.StatusCode;
import fun.wsss.utils.ResultUtils;
import fun.wsss.utils.ResultVo;
import fun.wsss.web.member.entity.Member;
import fun.wsss.web.member.service.MemberService;
import fun.wsss.web.team.entity.Team;
import fun.wsss.web.team.service.TeamService;
import fun.wsss.web.user.entity.User;
import fun.wsss.web.user.entity.UserKindUtils;
import fun.wsss.web.user.service.UserService;
import org.springframework.web.bind.annotation.*;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 联系方式（v1.10）
 *
 * <p>替代原「系统配置 → 管理员手机号」：学生不再直接联系超级管理员，
 * 而是「学生 → 指导教师 / 社长」「教师 / 社长 → 管理员」。
 *
 * @author backend-dev（jxty-club-app v1.10）
 */
@RestController
@RequestMapping("/api/contact")
public class ContactController {

    private final UserService userService;
    private final MemberService memberService;
    private final TeamService teamService;

    public ContactController(UserService userService,
                             MemberService memberService,
                             TeamService teamService) {
        this.userService = userService;
        this.memberService = memberService;
        this.teamService = teamService;
    }

    /**
     * 当前用户应该联系谁
     *
     * <p>学生：优先本社团指导教师（填了手机号的），没有则社长；
     * 教师 / 社长 / 管理员：返回平台管理员，便于上报。
     *
     * @param userId 当前登录用户
     * @return {type, contacts:[{name, phone, role, teamName}], tip}
     */
    @GetMapping("/for-me")
    public ResultVo forMe(@RequestAttribute(value = "userId", required = false) Long userId) {
        if (userId == null) {
            return ResultUtils.error("未登录，请先登录", StatusCode.UNAUTHORIZED);
        }
        User me = userService.getById(userId);
        if (me == null) {
            return ResultUtils.error("账号不存在");
        }

        int kind = UserKindUtils.resolve(me);
        if (kind == UserKindUtils.KIND_STUDENT) {
            List<Map<String, Object>> contacts = contactsOfStudent(userId);
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("type", contacts.isEmpty() ? "none" : "club");
            data.put("contacts", contacts);
            data.put("tip", contacts.isEmpty()
                    ? "你还没有加入社团，或社团还没有填写指导教师的联系方式。可以联系社长或到社团管理办公室咨询。"
                    : "遇到问题请先联系你所在社团的指导教师；指导教师不在时联系社长。");
            return ResultUtils.success("查询成功", data);
        }

        List<Map<String, Object>> admins = adminContacts();
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("type", "admin");
        data.put("contacts", admins);
        data.put("tip", admins.isEmpty()
                ? "平台管理员还没有填写手机号，请联系学校社团管理办公室。"
                : "需要平台协助时联系管理员。");
        return ResultUtils.success("查询成功", data);
    }

    /**
     * 平台管理员联系方式（教师 / 社长 / 管理员可访问）
     *
     * @param userId 当前登录用户
     * @return [{name, phone, role}]
     */
    @GetMapping("/admins")
    public ResultVo admins(@RequestAttribute(value = "userId", required = false) Long userId) {
        if (userId == null) {
            return ResultUtils.error("未登录，请先登录", StatusCode.UNAUTHORIZED);
        }
        return ResultUtils.success("查询成功", adminContacts());
    }

    /** 学生所在社团的指导教师（优先）与社长 */
    private List<Map<String, Object>> contactsOfStudent(Long studentUserId) {
        QueryWrapper<Member> query = new QueryWrapper<>();
        query.lambda().eq(Member::getUserId, studentUserId).eq(Member::getStatus, 1);
        List<Member> mine = memberService.list(query);
        if (mine.isEmpty()) {
            return new ArrayList<>();
        }
        // 学生自己的成员记录 role 是 0，所以不能拿「我这条 member 的 role」去找老师，
        // 必须按「我加入的社团」反查该社团里的指导教师 / 社长。
        Set<Long> teamIds = new LinkedHashSet<>();
        for (Member member : mine) {
            if (member.getTeamId() != null) {
                teamIds.add(member.getTeamId());
            }
        }
        for (int wantedRole : new int[]{3, 2}) {
            List<Map<String, Object>> result = new ArrayList<>();
            for (Long teamId : teamIds) {
                QueryWrapper<Member> staffQuery = new QueryWrapper<>();
                staffQuery.lambda()
                        .eq(Member::getTeamId, teamId)
                        .eq(Member::getRole, wantedRole)
                        .eq(Member::getStatus, 1);
                for (Member staff : memberService.list(staffQuery)) {
                    User user = userService.getById(staff.getUserId());
                    if (user == null || user.getPhone() == null || user.getPhone().isBlank()) {
                        continue;
                    }
                    Team team = teamService.getById(teamId);
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("name", user.getNickname());
                    row.put("phone", user.getPhone());
                    row.put("role", wantedRole == 3 ? "指导教师" : "社长");
                    row.put("teamName", team == null ? "" : team.getName());
                    result.add(row);
                }
            }
            // 有指导教师就不必再给社长；只有社团没配指导教师时才回落到社长
            if (!result.isEmpty()) {
                return result;
            }
        }
        return new ArrayList<>();
    }

    /** 平台管理员（is_admin=1 且状态正常，填了手机号的排在前面） */
    private List<Map<String, Object>> adminContacts() {
        QueryWrapper<User> query = new QueryWrapper<>();
        query.lambda().eq(User::getIsAdmin, 1).eq(User::getStatus, 1);
        List<Map<String, Object>> result = new ArrayList<>();
        for (User user : userService.list(query)) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("name", user.getNickname());
            row.put("phone", user.getPhone());
            row.put("role", "平台管理员");
            row.put("hasPhone", user.getPhone() != null && !user.getPhone().isBlank());
            result.add(row);
        }
        result.sort((a, b) -> Boolean.compare(
                Boolean.TRUE.equals(b.get("hasPhone")), Boolean.TRUE.equals(a.get("hasPhone"))));
        return result;
    }
}
