package fun.wsss.web.roster.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import fun.wsss.web.member.entity.Member;
import fun.wsss.web.member.mapper.MemberMapper;
import fun.wsss.web.roster.entity.StudentRoster;
import fun.wsss.web.roster.mapper.StudentRosterMapper;
import fun.wsss.web.team.entity.Team;
import fun.wsss.web.team.service.TeamService;
import fun.wsss.web.user.entity.User;
import fun.wsss.web.user.service.UserService;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 花名册学生与社团的归属维护。
 *
 * <p>关系链：花名册行 → 账号 {@code stu_{id}} → {@code member(team_id, user_id, role, status)}。
 * 后台「学生详情」里增删社团、改角色都走这里，保证和学生端登录看到的是同一份数据。
 */
@Service
public class RosterTeamService {

    private final StudentRosterMapper rosterMapper;
    private final MemberMapper memberMapper;
    private final TeamService teamService;
    private final UserService userService;
    private final StudentAccountService studentAccountService;

    public RosterTeamService(StudentRosterMapper rosterMapper,
                             MemberMapper memberMapper,
                             TeamService teamService,
                             UserService userService,
                             StudentAccountService studentAccountService) {
        this.rosterMapper = rosterMapper;
        this.memberMapper = memberMapper;
        this.teamService = teamService;
        this.userService = userService;
        this.studentAccountService = studentAccountService;
    }

    /**
     * 学生当前所属社团（含已退出记录，status=0 表示已退出）
     *
     * @param rosterId 花名册ID
     * @return 社团归属列表
     */
    public List<Map<String, Object>> listTeamsOfRoster(Long rosterId) {
        User user = findAccount(rosterId);
        if (user == null) {
            return new ArrayList<>();
        }
        QueryWrapper<Member> query = new QueryWrapper<>();
        query.lambda().eq(Member::getUserId, user.getUserId())
                .orderByDesc(Member::getStatus)
                .orderByDesc(Member::getId);
        List<Member> members = memberMapper.selectList(query);
        if (members.isEmpty()) {
            return new ArrayList<>();
        }
        List<Long> teamIds = members.stream()
                .map(Member::getTeamId)
                .filter(java.util.Objects::nonNull)
                .distinct()
                .collect(Collectors.toList());
        Map<Long, String> names = teamIds.isEmpty() ? Map.of()
                : teamService.listByIds(teamIds).stream()
                        .collect(Collectors.toMap(Team::getId, Team::getName, (a, b) -> a));

        List<Map<String, Object>> result = new ArrayList<>();
        for (Member member : members) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("memberId", member.getId());
            row.put("teamId", member.getTeamId());
            row.put("teamName", names.getOrDefault(member.getTeamId(), "已删除社团"));
            row.put("role", member.getRole() == null ? 0 : member.getRole());
            row.put("status", member.getStatus() == null ? 1 : member.getStatus());
            row.put("joinTime", member.getJoinTime());
            result.add(row);
        }
        return result;
    }

    /**
     * 把学生加入社团
     *
     * @param rosterId 花名册ID
     * @param teamId   社团ID
     * @param role     角色（0 普通成员 / 2 社长；学生不能是指导教师）
     * @return 新增的成员记录
     */
    public Map<String, Object> addToTeam(Long rosterId, Long teamId, int role) {
        requireStudentRole(role);
        StudentRoster roster = requireRoster(rosterId);
        if (teamService.getById(teamId) == null) {
            throw new IllegalArgumentException("社团不存在");
        }
        User user = studentAccountService.ensureAccount(roster);
        QueryWrapper<Member> exists = new QueryWrapper<>();
        exists.lambda().eq(Member::getTeamId, teamId)
                .eq(Member::getUserId, user.getUserId())
                .eq(Member::getStatus, 1);
        if (memberMapper.selectCount(exists) > 0) {
            throw new IllegalArgumentException("该学生已在此社团中");
        }
        Member member = new Member();
        member.setTeamId(teamId);
        member.setUserId(user.getUserId());
        member.setRole(role);
        member.setStatus(1);
        member.setJoinTime(new Date());
        memberMapper.insert(member);

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("memberId", member.getId());
        data.put("teamId", teamId);
        data.put("role", role);
        return data;
    }

    /**
     * 调整学生在社团里的角色
     *
     * @param rosterId 花名册ID
     * @param memberId 成员记录ID
     * @param role     角色（0 普通成员 / 2 社长；学生不能是指导教师）
     */
    public void updateRole(Long rosterId, Long memberId, int role) {
        requireStudentRole(role);
        Member member = requireMember(rosterId, memberId);
        UpdateWrapper<Member> update = new UpdateWrapper<>();
        update.lambda().eq(Member::getId, member.getId()).set(Member::getRole, role);
        memberMapper.update(null, update);
    }

    /**
     * 移出社团（逻辑删除，保留退出历史）
     *
     * @param rosterId 花名册ID
     * @param memberId 成员记录ID
     */
    public void removeMember(Long rosterId, Long memberId) {
        Member member = requireMember(rosterId, memberId);
        UpdateWrapper<Member> update = new UpdateWrapper<>();
        update.lambda().eq(Member::getId, member.getId()).set(Member::getStatus, 0);
        memberMapper.update(null, update);
    }

    /**
     * 某社团下的花名册ID列表（用于后台按社团筛选花名册）
     *
     * @param teamId 社团ID
     * @return 花名册ID列表
     */
    public List<Long> rosterIdsInTeam(Long teamId) {
        QueryWrapper<Member> query = new QueryWrapper<>();
        query.lambda().eq(Member::getTeamId, teamId).eq(Member::getStatus, 1);
        List<Long> userIds = memberMapper.selectList(query).stream()
                .map(Member::getUserId)
                .filter(java.util.Objects::nonNull)
                .distinct()
                .collect(Collectors.toList());
        if (userIds.isEmpty()) {
            return new ArrayList<>();
        }
        QueryWrapper<User> userQuery = new QueryWrapper<>();
        userQuery.lambda().in(User::getUserId, userIds);
        List<Long> rosterIds = new ArrayList<>();
        for (User user : userService.list(userQuery)) {
            Long rosterId = rosterIdOf(user.getUsername());
            if (rosterId != null) {
                rosterIds.add(rosterId);
            }
        }
        return rosterIds;
    }

    /**
     * 给一页花名册补上"所属社团"展示串（如「吉他社(社长)、篮球社」）
     *
     * @param rosters 当前页数据
     */
    public void fillTeamNames(List<StudentRoster> rosters) {
        if (rosters == null || rosters.isEmpty()) {
            return;
        }
        List<Long> rosterIds = rosters.stream().map(StudentRoster::getId).collect(Collectors.toList());
        List<String> usernames = rosterIds.stream().map(id -> "stu_" + id).collect(Collectors.toList());

        QueryWrapper<User> userQuery = new QueryWrapper<>();
        userQuery.lambda().in(User::getUsername, usernames);
        List<User> users = userService.list(userQuery);
        if (users.isEmpty()) {
            rosters.forEach(r -> r.setTeamNames(""));
            return;
        }
        Map<Long, Long> userToRoster = new LinkedHashMap<>();
        for (User user : users) {
            Long rosterId = rosterIdOf(user.getUsername());
            if (rosterId != null) {
                userToRoster.put(user.getUserId(), rosterId);
            }
        }

        QueryWrapper<Member> memberQuery = new QueryWrapper<>();
        memberQuery.lambda().in(Member::getUserId, userToRoster.keySet()).eq(Member::getStatus, 1);
        List<Member> members = memberMapper.selectList(memberQuery);

        Map<Long, String> teamNames = members.isEmpty() ? Map.of()
                : teamService.listByIds(members.stream().map(Member::getTeamId)
                        .filter(java.util.Objects::nonNull).distinct().collect(Collectors.toList()))
                .stream().collect(Collectors.toMap(Team::getId, Team::getName, (a, b) -> a));

        Map<Long, List<String>> byRoster = new LinkedHashMap<>();
        for (Member member : members) {
            Long rosterId = userToRoster.get(member.getUserId());
            if (rosterId == null) {
                continue;
            }
            String name = teamNames.getOrDefault(member.getTeamId(), "已删除社团");
            int role = member.getRole() == null ? 0 : member.getRole();
            String label = role == 2 ? name + "(社长)" : role == 3 ? name + "(指导教师)" : name;
            byRoster.computeIfAbsent(rosterId, key -> new ArrayList<>()).add(label);
        }
        for (StudentRoster roster : rosters) {
            List<String> names = byRoster.get(roster.getId());
            roster.setTeamNames(names == null ? "" : String.join("、", names));
        }
    }

    private Long rosterIdOf(String username) {
        if (username == null || !username.startsWith("stu_")) {
            return null;
        }
        try {
            return Long.parseLong(username.substring(4));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /**
     * 学生角色校验：学生只能是普通成员(0) 或社长(2)
     *
     * <p>v1.11：花名册是学生名单，role=3「指导教师」是教师账号的身份，
     * 由「教师管理 → 绑定社团」维护，不允许从花名册侧写入。
     *
     * @param role 角色码
     */
    private void requireStudentRole(int role) {
        if (role == 3) {
            throw new IllegalArgumentException("学生不能被设为指导教师；指导教师请在「教师管理」里绑定社团");
        }
    }

    private StudentRoster requireRoster(Long rosterId) {
        StudentRoster roster = rosterMapper.selectById(rosterId);
        if (roster == null) {
            throw new IllegalArgumentException("学生不存在");
        }
        return roster;
    }

    /** 只查账号、不建号，避免看详情时凭空产生 sys_user */
    private User findAccount(Long rosterId) {
        QueryWrapper<User> query = new QueryWrapper<>();
        query.lambda().eq(User::getUsername, "stu_" + rosterId).last("LIMIT 1");
        return userService.getOne(query);
    }

    /** 校验成员记录确实属于该学生 */
    private Member requireMember(Long rosterId, Long memberId) {
        Member member = memberMapper.selectById(memberId);
        if (member == null) {
            throw new IllegalArgumentException("成员记录不存在");
        }
        User user = findAccount(rosterId);
        if (user == null || !user.getUserId().equals(member.getUserId())) {
            throw new IllegalArgumentException("该成员记录不属于此学生");
        }
        return member;
    }
}
