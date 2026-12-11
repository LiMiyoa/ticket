package com.campus.ticket.order.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.campus.ticket.order.entity.EnrollmentOrder;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDateTime;

@Mapper
public interface EnrollmentOrderMapper extends BaseMapper<EnrollmentOrder> {

    /**
     * 状态机流转：只有当前状态等于 from 时才会更新成功，天然防并发重复核销/取消。
     */
    @Update("UPDATE enrollment_order SET status = #{to}, update_time = NOW() "
            + "WHERE id = #{id} AND status = #{from} AND deleted = 0")
    int transitStatus(@Param("id") Long id, @Param("from") String from, @Param("to") String to);

    /** 核销：同时记录核销时间与核销员。 */
    @Update("UPDATE enrollment_order SET status = 'CHECKED_IN', checked_at = #{checkedAt}, "
            + "checkin_by = #{checkinBy}, update_time = NOW() "
            + "WHERE id = #{id} AND status = 'PENDING_CHECKIN' AND deleted = 0")
    int checkIn(@Param("id") Long id,
                @Param("checkedAt") LocalDateTime checkedAt,
                @Param("checkinBy") Long checkinBy);

    /** 取消：记录取消时间。 */
    @Update("UPDATE enrollment_order SET status = 'CANCELLED', cancel_time = #{cancelTime}, update_time = NOW() "
            + "WHERE id = #{id} AND status = 'PENDING_CHECKIN' AND deleted = 0")
    int cancel(@Param("id") Long id, @Param("cancelTime") LocalDateTime cancelTime);

    /** 爽约：仅在活动结束后仍处于待核销状态才成立。 */
    @Update("UPDATE enrollment_order SET status = 'NO_SHOW', update_time = NOW() "
            + "WHERE id = #{id} AND status = 'PENDING_CHECKIN' AND activity_end_time < NOW() AND deleted = 0")
    int markNoShow(@Param("id") Long id);

    /**
     * 强制爽约判定（管理端演示/异常补判用）。
     * <p>跳过「活动已结束」条件，但仍要求订单处于待核销状态，保证幂等。</p>
     */
    @Update("UPDATE enrollment_order SET status = 'NO_SHOW', update_time = NOW() "
            + "WHERE id = #{id} AND status = 'PENDING_CHECKIN' AND deleted = 0")
    int forceMarkNoShow(@Param("id") Long id);

    /** 重新报名：取消过的订单复用同一行，刷新票据与快照。 */
    @Update("UPDATE enrollment_order SET status = 'PENDING_CHECKIN', ticket_code = #{ticketCode}, "
            + "activity_title = #{title}, activity_start_time = #{startTime}, activity_end_time = #{endTime}, "
            + "activity_location = #{location}, credit_cost = #{creditCost}, cancel_time = NULL, "
            + "checked_at = NULL, checkin_by = NULL, update_time = NOW() "
            + "WHERE id = #{id} AND status = 'CANCELLED' AND deleted = 0")
    int reactivate(@Param("id") Long id,
                   @Param("ticketCode") String ticketCode,
                   @Param("title") String title,
                   @Param("startTime") LocalDateTime startTime,
                   @Param("endTime") LocalDateTime endTime,
                   @Param("location") String location,
                   @Param("creditCost") Integer creditCost);
}
