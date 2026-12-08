package fun.wsss.web.v1212;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import fun.wsss.web.roster.entity.GraduatedArchive;
import fun.wsss.web.roster.mapper.GraduatedArchiveMapper;
import fun.wsss.web.roster.service.GraduationArchiveService;
import fun.wsss.web.support.AbstractIntegrationTest;
import fun.wsss.web.team.entity.Team;
import fun.wsss.web.team.service.TeamService;
import fun.wsss.web.team_category.entity.TeamCategory;
import fun.wsss.web.team_category.service.TeamCategoryService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;

import java.util.Date;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

/**
 * v1.12.2 回归：分类自由增删、毕业归档年级动态识别。
 */
class ServerPolishTest extends AbstractIntegrationTest {

    private String admin() {
        return token(990122L, 1);
    }

    @Autowired
    private TeamCategoryService categoryService;
    @Autowired
    private TeamService teamService;
    @Autowired
    private GraduatedArchiveMapper archiveMapper;
    @Autowired
    private GraduationArchiveService archiveService;

    @Test
    @DisplayName("分类可新增/重命名/删除，删除后社团回落未分类")
    void categoryCanBeAddedRenamedAndRemoved() throws Exception {
        mockMvc.perform(post("/api/category").header("token", admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"  科技创新  \"}"))
                .andExpect(jsonPath("$.code").value(200));

        List<TeamCategory> categories = categoryService.list(new QueryWrapper<TeamCategory>()
                .lambda().eq(TeamCategory::getName, "科技创新"));
        assertEquals(1, categories.size());
        assertEquals("科技创新", categories.get(0).getName());
        Long id = categories.get(0).getId();

        mockMvc.perform(post("/api/category").header("token", admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"科技创新\"}"))
                .andExpect(jsonPath("$.msg").value("分类「科技创新」已存在"));

        mockMvc.perform(put("/api/category").header("token", admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"id\":" + id + ",\"name\":\"科技创造\"}"))
                .andExpect(jsonPath("$.code").value(200));
        assertEquals("科技创造", categoryService.getById(id).getName());

        Team team = newTeam("v1.12.2 分类社");
        team.setCategoryId(id);
        teamService.updateById(team);

        mockMvc.perform(delete("/api/category/" + id).header("token", admin()))
                .andExpect(jsonPath("$.code").value(200));
        assertNull(categoryService.getById(id));
        assertNull(teamService.getById(team.getId()).getCategoryId(), "删除分类后社团应回落未分类");
    }

    @Test
    @DisplayName("毕业归档年级从归档数据实时聚合，不再写死 23/24/25")
    void graduateGradesComeFromArchivedData() throws Exception {
        GraduatedArchive archive = new GraduatedArchive();
        archive.setRosterId(900122L);
        archive.setSemester("26级");
        archive.setClassName("26机器人1班");
        archive.setRealName("归档甲");
        archive.setIdCardHash("hash-v1212-" + System.nanoTime());
        archive.setArchivedAt(new Date());
        archiveMapper.insert(archive);

        mockMvc.perform(get("/api/roster/graduate/grades").header("token", admin()))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.grades[?(@.grade == '26级')]").exists());

        Map<String, Object> grade = archiveService.grades().stream()
                .filter(item -> "26级".equals(item.get("grade")))
                .findFirst().orElseThrow();
        assertEquals(1L, ((Number) grade.get("archivedCount")).longValue());

        assertEquals(1, archiveMapper.selectCount(new QueryWrapper<GraduatedArchive>()
                .lambda().eq(GraduatedArchive::getSemester, "26级")));
    }
}
