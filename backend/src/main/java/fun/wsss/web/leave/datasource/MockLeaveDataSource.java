package fun.wsss.web.leave.datasource;

import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;

/**
 * Mock 请假数据源（v1 默认实现，返回空列表）
 *
 * <p>云知校数据源（YunzhixiaoLeaveDataSource）接入后通过配置切换实现 Bean，
 * 报表统计优先使用 leave_request 内置审批数据，本接口用于外部系统补充。
 *
 * @author backend-dev（jxty-club-app 阶段2）
 */
@Component
public class MockLeaveDataSource implements LeaveDataSource {

    @Override
    public List<LeaveRange> getLeaves(Long userId, LocalDateTime start, LocalDateTime end) {
        return Collections.emptyList();
    }
}
