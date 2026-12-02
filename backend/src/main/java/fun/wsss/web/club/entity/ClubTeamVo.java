package fun.wsss.web.club.entity;

import lombok.Data;

/**
 * 我管理的社团
 *
 * @author Wsssfun
 */
@Data
public class ClubTeamVo {
    private Long teamId;
    private String teamName;
    /** 2-社长 3-指导教师（v1.5 起 role=1 已废除） */
    private Integer role;
}
