package fun.wsss.web.quitapply.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import fun.wsss.web.quitapply.entity.QuitApply;
import fun.wsss.web.quitapply.entity.QuitApplyVo;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * 退出社团申请 Mapper
 *
 * @author backend-dev（jxty-club-app v1.3）
 */
@Mapper
public interface QuitApplyMapper extends BaseMapper<QuitApply> {

    /**
     * 带社团名/申请人姓名的退出申请列表
     *
     * @param teamId 社团ID（可选）
     * @param userId 申请人（可选）
     * @param status 状态（可选）
     * @return 申请列表
     */
    List<QuitApplyVo> selectQuitApplyList(@Param("teamId") Long teamId,
                                          @Param("userId") Long userId,
                                          @Param("status") Integer status);
}
