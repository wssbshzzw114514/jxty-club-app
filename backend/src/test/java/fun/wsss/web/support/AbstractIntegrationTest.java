package fun.wsss.web.support;

import fun.wsss.config.jwt.JwtUtils;
import fun.wsss.web.member.entity.Member;
import fun.wsss.web.member.service.MemberService;
import fun.wsss.web.team.entity.Team;
import fun.wsss.web.team.service.TeamService;
import fun.wsss.web.user.entity.User;
import fun.wsss.web.user.service.UserService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.util.Date;

/**
 * 集成测试基类：真实 H2 内存库 + MockMvc + 事务回滚。
 *
 * @author backend-dev（jxty-club-app 阶段2）
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
public abstract class AbstractIntegrationTest {

    @Autowired
    protected MockMvc mockMvc;

    @Autowired
    protected JwtUtils jwtUtils;

    @Autowired
    protected UserService userService;

    @Autowired
    protected TeamService teamService;

    @Autowired
    protected MemberService memberService;

    protected String token(long userId, int isAdmin) {
        return jwtUtils.generateToken(userId, "u" + userId, isAdmin);
    }

    /**
     * 超级管理员 token（v1.14 起数据管理 / 高危接口按 DB 校验 isSuper，
     * 这里确保测试库里真实存在一个超管用户，而不是只靠 token 里的 isAdmin 声明）
     */
    protected String adminToken() {
        User superAdmin = userService.getById(1L);
        if (superAdmin == null) {
            superAdmin = new User();
            superAdmin.setUserId(1L);
            superAdmin.setUsername("admin");
            superAdmin.setNickname("系统管理员");
            superAdmin.setPassword("123456");
            superAdmin.setStatus(1);
            superAdmin.setIsAdmin(1);
            superAdmin.setIsSuper(1);
            superAdmin.setUserKind(2);
            superAdmin.setPermissions("*");
            userService.save(superAdmin);
        } else {
            superAdmin.setIsAdmin(1);
            superAdmin.setIsSuper(1);
            superAdmin.setUserKind(2);
            superAdmin.setStatus(1);
            superAdmin.setPermissions("*");
            userService.updateById(superAdmin);
        }
        return jwtUtils.generateToken(1L, "admin", 1);
    }

    /** v1.14 P1-06：高危删除前先走密码确认（服务端记 120 秒窗口） */
    protected void confirmAdminPassword() {
        try {
            mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                            .post("/api/user/verify-password")
                            .header("token", adminToken())
                            .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                            .content("{\"password\":\"123456\"}"))
                    .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers
                            .jsonPath("$.code").value(200));
        } catch (Exception e) {
            throw new IllegalStateException("确认管理员密码失败", e);
        }
    }

    protected User newUser(String username, String nickname) {
        User user = new User();
        user.setUsername(username);
        user.setPassword("$2a$10$abcdefghijklmnopqrstuv");
        user.setNickname(nickname);
        user.setSex("0");
        user.setStatus(1);
        user.setIsAdmin(0);
        user.setUserKind(0);
        userService.save(user);
        return user;
    }

    protected Team newTeam(String name) {
        Team team = new Team();
        team.setName(name);
        team.setHasTop("0");
        team.setCreateTime(new Date());
        teamService.save(team);
        return team;
    }

    protected Member newMember(Long teamId, Long userId, int role) {
        Member member = new Member();
        member.setTeamId(teamId);
        member.setUserId(userId);
        member.setRole(role);
        member.setStatus(1);
        // 加入时间默认 7 天前：保证"加入期间应到"的统计口径在即时场次上也成立
        member.setJoinTime(new Date(System.currentTimeMillis() - 7L * 24 * 3600 * 1000));
        memberService.save(member);
        return member;
    }
}
