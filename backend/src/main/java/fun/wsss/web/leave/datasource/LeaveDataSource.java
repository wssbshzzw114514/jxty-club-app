package fun.wsss.web.leave.datasource;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 请假数据源抽象
 *
 * <p>v1 使用内置审批（leave_request 表）+ Mock 数据源；
 * 云知校凭证到位后新增 YunzhixiaoLeaveDataSource 实现并切换，业务层不感知差异。
 * 返回的请假区间用于考勤报表：与场次时间重叠的已批准请假不计缺勤。
 *
 * @author backend-dev（jxty-club-app 阶段2）
 */
public interface LeaveDataSource {

    /**
     * 查询用户在时间范围内的请假区间
     *
     * @param userId 用户ID
     * @param start  开始时间
     * @param end    结束时间
     * @return 请假区间列表（可能为空）
     */
    List<LeaveRange> getLeaves(Long userId, LocalDateTime start, LocalDateTime end);

    /**
     * 请假区间
     */
    class LeaveRange {
        private final LocalDateTime start;
        private final LocalDateTime end;

        public LeaveRange(LocalDateTime start, LocalDateTime end) {
            this.start = start;
            this.end = end;
        }

        public LocalDateTime getStart() {
            return start;
        }

        public LocalDateTime getEnd() {
            return end;
        }
    }
}
