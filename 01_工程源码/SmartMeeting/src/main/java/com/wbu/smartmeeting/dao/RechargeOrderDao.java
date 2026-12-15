package com.wbu.smartmeeting.dao;

import com.wbu.smartmeeting.model.RechargeOrder;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;

/**
 * {@code t_recharge_order} 数据访问接口。
 */
public interface RechargeOrderDao {

    /**
     * 插入订单；{@code order_no} 唯一键冲突时抛 {@code DUPLICATE_ORDER_NO} 风格的业务异常（code = INVALID_PARAM，
     * message 含“订单号”），由 Service 重试生成新单号。返回自增主键并回填 {@code order.id}。
     */
    long insert(RechargeOrder order);

    /**
     * 事务内插入订单：返回 {@code true} 成功；{@code false} 表示 {@code order_no} 唯一键冲突（调用方可换号重试）；
     * 其他 SQL 异常原样抛 {@code SQLException}。
     */
    boolean insertIfAbsent(RechargeOrder order, Connection conn) throws SQLException;

    /** 某用户的订单列表，按支付时间倒序。 */
    List<RechargeOrder> listByUser(long userId);

    /** 某用户的最近 N 条订单（充值页底部“最近 5 条”）。 */
    List<RechargeOrder> listRecentByUser(long userId, int limit);

    /** 订单号是否已存在。 */
    boolean existsByOrderNo(String orderNo);
}
