package fun.wsss.web.team.controller;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.StringUtils;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import fun.wsss.utils.ResultUtils;
import fun.wsss.utils.ResultVo;
import fun.wsss.web.club.entity.ClubMemberVo;
import fun.wsss.web.member.mapper.MemberMapper;
import fun.wsss.web.team.entity.Team;
import fun.wsss.web.team.entity.TeamMemberVo;
import fun.wsss.web.team.mapper.TeamMapper;
import fun.wsss.web.team.entity.TeamPage;
import fun.wsss.web.team.service.TeamService;
import org.springframework.web.bind.annotation.*;

import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 社团控制器
 *
 * @author Wsssfun
 * @date 2024/11/1 21:26
 */
@RestController
@RequestMapping("/api/team")
public class TeamController {

    private final TeamService teamService;
    private final TeamMapper teamMapper;
    private final MemberMapper memberMapper;

    public TeamController(TeamService teamService, TeamMapper teamMapper,
                          MemberMapper memberMapper) {
        this.teamService = teamService;
        this.teamMapper = teamMapper;
        this.memberMapper = memberMapper;
    }

    /**
     * 新增社团
     *
     * @param team 社团信息
     * @return 结果
     */
    @PostMapping
    public ResultVo add(@RequestBody Team team) {
        team.setCreateTime(new Date());
        if (teamService.save(team)) {
            return ResultUtils.success("新增成功");
        }
        return ResultUtils.error("新增失败");
    }

    /**
     * 编辑社团
     *
     * @param team 社团信息
     * @return 结果
     */
    @PutMapping
    public ResultVo edit(@RequestBody Team team) {
        if (teamService.updateById(team)) {
            return ResultUtils.success("编辑成功");
        }
        return ResultUtils.error("编辑失败");
    }

    /**
     * 删除社团
     *
     * @param id 社团ID
     * @return 结果
     */
    @DeleteMapping("/{id}")
    public ResultVo delete(@PathVariable("id") Long id) {
        if (teamService.removeById(id)) {
            return ResultUtils.success("删除成功");
        }
        return ResultUtils.error("删除失败");
    }

    /**
     * 批量删除社团（超管/有社团权限的管理员）
     *
     * @param body {ids: [teamId...]}
     * @return 结果
     */
    @PostMapping("/batch-delete")
    public ResultVo batchDelete(@RequestBody Map<String, List<Integer>> body) {
        List<Integer> ids = body == null ? null : body.get("ids");
        if (ids == null || ids.isEmpty()) {
            return ResultUtils.error("请选择要删除的社团");
        }
        int deleted = 0;
        for (Integer rawId : ids) {
            if (rawId == null) {
                continue;
            }
            if (teamService.removeById(rawId.longValue())) {
                deleted++;
            }
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("deleted", deleted);
        return ResultUtils.success("已删除 " + deleted + " 个社团", data);
    }

    /**
     * 批量新增社团
     *
     * @param body {names: ["社团A", "社团B"], categoryId?}
     * @return 结果 {created, skipped}
     */
    @PostMapping("/batch-create")
    public ResultVo batchCreate(@RequestBody Map<String, Object> body) {
        Object namesObj = body == null ? null : body.get("names");
        if (!(namesObj instanceof List) || ((List<?>) namesObj).isEmpty()) {
            return ResultUtils.error("请提供社团名称列表");
        }
        Long categoryId = null;
        Object catObj = body.get("categoryId");
        if (catObj != null && !String.valueOf(catObj).isBlank()) {
            try {
                categoryId = Long.valueOf(String.valueOf(catObj));
            } catch (NumberFormatException ignore) {
                // 忽略非法分类
            }
        }
        int created = 0;
        int skipped = 0;
        for (Object raw : (List<?>) namesObj) {
            String name = raw == null ? "" : String.valueOf(raw).trim();
            if (name.isEmpty() || name.length() > 100) {
                skipped++;
                continue;
            }
            QueryWrapper<Team> same = new QueryWrapper<>();
            same.lambda().eq(Team::getName, name);
            if (teamService.count(same) > 0) {
                skipped++;
                continue;
            }
            Team team = new Team();
            team.setName(name);
            team.setCategoryId(categoryId);
            team.setHasTop("0");
            team.setCreateTime(new Date());
            if (teamService.save(team)) {
                created++;
            } else {
                skipped++;
            }
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("created", created);
        data.put("skipped", skipped);
        return ResultUtils.success("已创建 " + created + " 个社团" + (skipped > 0 ? "，跳过 " + skipped + " 个" : ""), data);
    }

    /**
     * 社团详情（门户/后台共用）
     *
     * @param id 社团ID
     * @return 社团信息
     */
    @GetMapping("/{id}")
    public ResultVo detail(@PathVariable("id") Long id) {
        Team team = teamService.getById(id);
        if (team == null) {
            return ResultUtils.error("社团不存在");
        }
        return ResultUtils.success("查询成功", team);
    }

    /**
     * 社团成员（门户展示，不返回手机号等隐私字段）
     *
     * @param id 社团ID
     * @return 成员列表
     */
    @GetMapping("/{id}/members")
    public ResultVo members(@PathVariable("id") Long id) {
        List<TeamMemberVo> list = teamMapper.selectMembers(id);
        return ResultUtils.success("查询成功", list);
    }

    /**
     * 联系社长（v1.3）：返回社长姓名 + 手机号（可能多位社长）
     *
     * @param id 社团ID
     * @return [{realName, phone}]
     */
    @GetMapping("/{id}/president")
    public ResultVo president(@PathVariable("id") Long id) {
        List<ClubMemberVo> members = memberMapper.selectClubMembers(id);
        List<Map<String, Object>> presidents = members.stream()
                .filter(m -> m.getRole() != null && m.getRole() == 2)
                .map(m -> {
                    Map<String, Object> item = new LinkedHashMap<>();
                    item.put("realName", m.getUserName());
                    item.put("phone", m.getPhone());
                    return item;
                })
                .collect(Collectors.toList());
        return ResultUtils.success("查询成功", presidents);
    }

    /**
     * 查询社团列表
     *
     * @param parm 查询条件
     * @return 结果
     */
    @GetMapping("/list")
    public ResultVo list(TeamPage parm) {
        IPage<Team> page = new Page<>(parm.getCurrentPage(), parm.getPageSize());
        QueryWrapper<Team> query = new QueryWrapper<>();
        query.lambda()
                .like(StringUtils.isNotEmpty(parm.getName()), Team::getName, parm.getName())
                .orderByAsc(Team::getCreateTime);
        IPage<Team> list = teamService.page(page, query);
        return ResultUtils.success("查询成功", list);
    }

    /**
     * 查询置顶社团
     *
     * @return 结果
     */
    @GetMapping("/getTopTeam")
    public ResultVo getTopTeam() {
        QueryWrapper<Team> query = new QueryWrapper<>();
        query.lambda()
                .eq(Team::getHasTop, "1")
                .orderByAsc(Team::getCreateTime);
        return ResultUtils.success("查询成功", teamService.list(query));
    }
}
