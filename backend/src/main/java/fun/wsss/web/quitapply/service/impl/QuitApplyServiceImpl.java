package fun.wsss.web.quitapply.service.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import fun.wsss.web.quitapply.entity.QuitApply;
import fun.wsss.web.quitapply.mapper.QuitApplyMapper;
import fun.wsss.web.quitapply.service.QuitApplyService;
import org.springframework.stereotype.Service;

/**
 * 退出社团申请服务实现
 *
 * @author backend-dev（jxty-club-app v1.3）
 */
@Service
public class QuitApplyServiceImpl extends ServiceImpl<QuitApplyMapper, QuitApply>
        implements QuitApplyService {
}
