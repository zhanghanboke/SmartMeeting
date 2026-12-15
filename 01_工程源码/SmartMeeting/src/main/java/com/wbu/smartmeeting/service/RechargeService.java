package com.wbu.smartmeeting.service;

import com.wbu.smartmeeting.model.RechargeOrder;
import com.wbu.smartmeeting.model.enums.MemberType;

import java.util.List;

/**
 * 会员充值服务（会议用户会员功能模块，模拟支付）。
 */
public interface RechargeService {

    /**
     * 模拟支付并充值（订单 + 用户会员时间在同一事务里提交/回滚）。
     *
     * <p>算法（T=支付时间，D=套餐天数）：未到期（VIP 且 {@code member_end_time > T}）→ 顺延：start 不变、end = 原 end + D；
     * 首次/已到期 → 重新起算：start = T、end = T + D。两种情形都置 {@code user_type=VIP}。</p>
     *
     * @param userId    用户ID
     * @param type      套餐（MONTH 30 天 / QUARTER 90 天 / YEAR 120 天）
     * @param payMethod 支付方式：{@code ALIPAY_SIM} 或 {@code WECHAT_SIM}
     * @return 已支付订单（含 orderNo / beforeEndTime / afterStartTime / afterEndTime / payTime）
     */
    RechargeOrder recharge(long userId, MemberType type, String payMethod);

    /** 某用户全部订单（按支付时间倒序）。 */
    List<RechargeOrder> listOrders(long userId);

    /** 最近 N 条订单（充值页底部“最近 5 条”）。 */
    List<RechargeOrder> listRecentOrders(long userId, int limit);
}
