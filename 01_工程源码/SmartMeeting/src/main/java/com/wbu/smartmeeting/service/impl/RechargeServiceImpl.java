package com.wbu.smartmeeting.service.impl;

import com.wbu.smartmeeting.dao.RechargeOrderDao;
import com.wbu.smartmeeting.dao.UserDao;
import com.wbu.smartmeeting.model.RechargeOrder;
import com.wbu.smartmeeting.model.User;
import com.wbu.smartmeeting.model.enums.MemberType;
import com.wbu.smartmeeting.model.enums.UserType;
import com.wbu.smartmeeting.service.RechargeService;
import com.wbu.smartmeeting.util.AppLogger;
import com.wbu.smartmeeting.util.BusinessException;
import com.wbu.smartmeeting.util.DateUtil;
import com.wbu.smartmeeting.util.DbUtil;
import com.wbu.smartmeeting.util.ErrorCode;
import com.wbu.smartmeeting.util.IdGenerator;
import com.wbu.smartmeeting.util.Validator;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * 会员充值服务实现（模拟支付，单事务）。
 *
 * <p>事务边界：{@code SELECT ... FOR UPDATE} 锁用户行 -> 生成 20 位订单号（撞号重试 ≤5 次）-> 写订单
 * -> 更新 {@code t_user}（user_type=VIP、会员起止）-> commit；任一步失败整体 rollback 并提示「充值失败，请重试」。</p>
 */
public class RechargeServiceImpl implements RechargeService {

    private static final Logger LOG = AppLogger.getLogger(RechargeServiceImpl.class);

    /** 订单号撞号最大重试次数。 */
    private static final int ORDER_NO_MAX_RETRY = 5;

    private final UserDao userDao;
    private final RechargeOrderDao orderDao;

    public RechargeServiceImpl(UserDao userDao, RechargeOrderDao orderDao) {
        this.userDao = userDao;
        this.orderDao = orderDao;
    }

    @Override
    public RechargeOrder recharge(long userId, MemberType type, String payMethod) {
        Validator.validateRecharge(type, payMethod);

        Connection conn = null;
        try {
            conn = DbUtil.getConnection();
            conn.setAutoCommit(false);

            // 行锁：防同一账号并发双击导致“顺延”算两遍
            User user = userDao.findByIdForUpdate(userId, conn);
            if (user == null) {
                rollbackQuietly(conn);
                throw new BusinessException(ErrorCode.USER_NOT_FOUND, "用户不存在，无法充值");
            }

            LocalDateTime payTime = DateUtil.now();
            int days = type.getDays();
            LocalDateTime beforeEnd = user.getMemberEndTime();

            // 裁决 A7：未到期（VIP 且 end > T）顺延；首次/已到期重新起算
            boolean notExpired = user.getUserType() == UserType.VIP && beforeEnd != null && beforeEnd.isAfter(payTime);
            LocalDateTime afterStart;
            LocalDateTime afterEnd;
            if (notExpired) {
                afterStart = user.getMemberStartTime() != null ? user.getMemberStartTime() : payTime;
                afterEnd = beforeEnd.plusDays(days);
            } else {
                afterStart = payTime;
                afterEnd = payTime.plusDays(days);
            }

            RechargeOrder order = new RechargeOrder();
            order.setUserId(userId);
            order.setMemberName(user.getMemberName());
            order.setMemberType(type);
            order.setMemberTypeName(type.getLabel());
            order.setDurationDays(days);
            order.setAmount(type.getAmount());
            order.setPayMethod(payMethod);
            order.setPayStatus("PAID");
            order.setBeforeEndTime(beforeEnd);
            order.setAfterStartTime(afterStart);
            order.setAfterEndTime(afterEnd);
            order.setCreateTime(payTime);
            order.setPayTime(payTime);

            boolean inserted = false;
            for (int attempt = 1; attempt <= ORDER_NO_MAX_RETRY; attempt++) {
                order.setId(null);
                order.setOrderNo(IdGenerator.orderNo(payTime));
                if (orderDao.insertIfAbsent(order, conn)) {
                    inserted = true;
                    break;
                }
                LOG.warning("订单号撞号，重试第 " + attempt + " 次：" + order.getOrderNo());
            }
            if (!inserted) {
                rollbackQuietly(conn);
                throw new BusinessException(ErrorCode.DB_ERROR, "充值失败，请重试");
            }

            userDao.updateAfterRecharge(userId, UserType.VIP, afterStart, afterEnd, conn);
            conn.commit();

            LOG.info("充值成功：userId=" + userId + ", memberName=" + user.getMemberName() + ", type=" + type.name()
                    + ", days=" + days + ", orderNo=" + order.getOrderNo()
                    + ", beforeEnd=" + DateUtil.format(beforeEnd) + ", afterStart=" + DateUtil.format(afterStart)
                    + ", afterEnd=" + DateUtil.format(afterEnd));
            return order;
        } catch (BusinessException e) {
            rollbackQuietly(conn);
            throw e;
        } catch (SQLException e) {
            rollbackQuietly(conn);
            LOG.log(Level.SEVERE, "充值事务失败：" + e.getMessage(), e);
            throw new BusinessException(ErrorCode.DB_ERROR, "充值失败，请重试", e);
        } finally {
            if (conn != null) {
                try {
                    conn.setAutoCommit(true);
                } catch (SQLException ignored) {
                    // 连接即将关闭，忽略
                }
            }
            DbUtil.closeQuietly(conn);
        }
    }

    @Override
    public List<RechargeOrder> listOrders(long userId) {
        return orderDao.listByUser(userId);
    }

    @Override
    public List<RechargeOrder> listRecentOrders(long userId, int limit) {
        return orderDao.listRecentByUser(userId, limit);
    }

    private void rollbackQuietly(Connection conn) {
        if (conn == null) {
            return;
        }
        try {
            conn.rollback();
        } catch (SQLException e) {
            LOG.log(Level.WARNING, "充值事务回滚失败：" + e.getMessage());
        }
    }
}
