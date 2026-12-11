package com.campus.ticket.activity.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.campus.ticket.activity.entity.Activity;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface ActivityMapper extends BaseMapper<Activity> {

    /**
     * 扣减名额（Seata 分支事务的本地 SQL）。条件更新保证不会超卖。
     */
    @Update("UPDATE activity SET remaining = remaining - 1, update_time = NOW() "
            + "WHERE id = #{id} AND remaining > 0 AND deleted = 0")
    int deductStock(@Param("id") Long id);

    /**
     * 回补名额，remaining 不会超过 capacity。
     */
    @Update("UPDATE activity SET remaining = remaining + 1, update_time = NOW() "
            + "WHERE id = #{id} AND remaining < capacity AND deleted = 0")
    int restoreStock(@Param("id") Long id);
}
