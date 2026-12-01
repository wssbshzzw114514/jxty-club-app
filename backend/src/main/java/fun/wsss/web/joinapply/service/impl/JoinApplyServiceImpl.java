package fun.wsss.web.joinapply.service.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import fun.wsss.web.joinapply.entity.JoinApply;
import fun.wsss.web.joinapply.mapper.JoinApplyMapper;
import fun.wsss.web.joinapply.service.JoinApplyService;
import org.springframework.stereotype.Service;

/**
 * 加入社团申请服务实现
 *
 * @author backend-dev（jxty-club-app v1.3）
 */
@Service
public class JoinApplyServiceImpl extends ServiceImpl<JoinApplyMapper, JoinApply>
        implements JoinApplyService {
}
