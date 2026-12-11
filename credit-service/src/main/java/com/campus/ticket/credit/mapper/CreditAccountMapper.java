package com.campus.ticket.credit.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.campus.ticket.credit.entity.CreditAccount;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface CreditAccountMapper extends BaseMapper<CreditAccount> {

    /**
     * 扣减积分（履约保证金）。条件更新：余额不足时影响行数为 0，Seata 分支随之回滚。
     */
    @Update("UPDATE credit_account SET score = score - #{amount}, update_time = NOW() "
            + "WHERE user_id = #{userId} AND score >= #{amount}")
    int deduct(@Param("userId") Long userId, @Param("amount") int amount);

    /**
     * 返还积分，超过上限时封顶。
     */
    @Update("UPDATE credit_account SET score = LEAST(score + #{amount}, #{maxScore}), update_time = NOW() "
            + "WHERE user_id = #{userId}")
    int add(@Param("userId") Long userId, @Param("amount") int amount, @Param("maxScore") int maxScore);

    /**
     * 爽约扣分，允许扣到 0 为止。
     */
    @Update("UPDATE credit_account SET score = GREATEST(score - #{amount}, 0), update_time = NOW() "
            + "WHERE user_id = #{userId}")
    int penalty(@Param("userId") Long userId, @Param("amount") int amount);
}
