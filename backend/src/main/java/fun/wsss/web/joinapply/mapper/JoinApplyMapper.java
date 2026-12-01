package fun.wsss.web.joinapply.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import fun.wsss.web.joinapply.entity.JoinApply;
import fun.wsss.web.joinapply.entity.JoinApplyVo;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * 加入社团申请 Mapper
 *
 * @author backend-dev（jxty-club-app v1.3）
 */
@Mapper
public interface JoinApplyMapper extends BaseMapper<JoinApply> {

    /**
     * 带社团名的申请记录（VO，不含身份证明文/哈希）
     *
     * @param teamId 社团ID（可选）
     * @param userId 申请人（可选，查我的申请）
     * @param status 状态（可选）
     * @return 申请列表
     */
    List<JoinApplyVo> selectJoinApplyList(@Param("teamId") Long teamId,
                                          @Param("userId") Long userId,
                                          @Param("status") Integer status);

    IPage<JoinApplyVo> selectJoinApplyPage(Page<JoinApplyVo> page,
                                           @Param("teamId") Long teamId,
                                           @Param("status") Integer status);
}
