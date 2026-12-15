package com.wbu.smartmeeting.dao.impl;

import com.wbu.smartmeeting.dao.RechargeOrderDao;
import com.wbu.smartmeeting.model.RechargeOrder;
import com.wbu.smartmeeting.model.enums.MemberType;
import com.wbu.smartmeeting.util.AppLogger;
import com.wbu.smartmeeting.util.BusinessException;
import com.wbu.smartmeeting.util.DbUtil;
import com.wbu.smartmeeting.util.ErrorCode;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;

import static com.wbu.smartmeeting.dao.impl.JdbcUserDao.setTimestamp;
import static com.wbu.smartmeeting.dao.impl.JdbcUserDao.toLocal;

/**
 * {@code t_recharge_order} 的 JDBC 实现。
 */
public class JdbcRechargeOrderDao implements RechargeOrderDao {

    private static final Logger LOG = AppLogger.getLogger("dao");

    private static final String COLUMNS = "id, order_no, user_id, member_name, member_type, member_type_name, "
            + "duration_days, amount, pay_method, pay_status, before_end_time, after_start_time, after_end_time, "
            + "create_time, pay_time";

    private static final String SQL_INSERT = "INSERT INTO t_recharge_order (order_no, user_id, member_name, "
            + "member_type, member_type_name, duration_days, amount, pay_method, pay_status, before_end_time, "
            + "after_start_time, after_end_time, create_time, pay_time) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";

    @Override
    public long insert(RechargeOrder order) {
        try (Connection conn = DbUtil.getConnection()) {
            boolean ok = insertIfAbsent(order, conn);
            if (!ok) {
                throw new BusinessException(ErrorCode.INVALID_PARAM, "订单号生成冲突，请重新支付");
            }
            return order.getId() == null ? 0L : order.getId();
        } catch (SQLException e) {
            throw dbError("insert", e);
        }
    }

    @Override
    public boolean insertIfAbsent(RechargeOrder order, Connection conn) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(SQL_INSERT, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, order.getOrderNo());
            ps.setLong(2, order.getUserId());
            ps.setString(3, order.getMemberName());
            ps.setString(4, order.getMemberType() == null ? MemberType.MONTH.name() : order.getMemberType().name());
            ps.setString(5, order.getMemberTypeName());
            ps.setInt(6, order.getDurationDays() == null ? 0 : order.getDurationDays());
            ps.setBigDecimal(7, order.getAmount());
            ps.setString(8, order.getPayMethod());
            ps.setString(9, order.getPayStatus() == null ? "PAID" : order.getPayStatus());
            setTimestamp(ps, 10, order.getBeforeEndTime());
            setTimestamp(ps, 11, order.getAfterStartTime());
            setTimestamp(ps, 12, order.getAfterEndTime());
            setTimestamp(ps, 13, order.getCreateTime());
            setTimestamp(ps, 14, order.getPayTime());
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) {
                    order.setId(keys.getLong(1));
                }
            }
            return true;
        } catch (SQLException e) {
            if (DbUtil.isDuplicateKey(e)) {
                // 订单号撞号：交给 Service 换号重试（事务内不抛，避免整笔回滚）
                LOG.warning("t_recharge_order 订单号冲突：" + order.getOrderNo());
                return false;
            }
            throw e;
        }
    }

    @Override
    public List<RechargeOrder> listByUser(long userId) {
        return queryList("SELECT " + COLUMNS + " FROM t_recharge_order WHERE user_id = ? "
                + "ORDER BY pay_time DESC, id DESC", userId, 0);
    }

    @Override
    public List<RechargeOrder> listRecentByUser(long userId, int limit) {
        return queryList("SELECT " + COLUMNS + " FROM t_recharge_order WHERE user_id = ? "
                + "ORDER BY pay_time DESC, id DESC LIMIT ?", userId, Math.max(1, limit));
    }

    private List<RechargeOrder> queryList(String sql, long userId, int limit) {
        List<RechargeOrder> list = new ArrayList<>();
        try (Connection conn = DbUtil.getConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, userId);
            if (limit > 0) {
                ps.setInt(2, limit);
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(map(rs));
                }
            }
            return list;
        } catch (SQLException e) {
            throw dbError("listByUser", e);
        }
    }

    @Override
    public boolean existsByOrderNo(String orderNo) {
        String sql = "SELECT 1 FROM t_recharge_order WHERE order_no = ? LIMIT 1";
        try (Connection conn = DbUtil.getConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, orderNo);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        } catch (SQLException e) {
            throw dbError("existsByOrderNo", e);
        }
    }

    private RechargeOrder map(ResultSet rs) throws SQLException {
        RechargeOrder o = new RechargeOrder();
        o.setId(rs.getLong("id"));
        o.setOrderNo(rs.getString("order_no"));
        o.setUserId(rs.getLong("user_id"));
        o.setMemberName(rs.getString("member_name"));
        MemberType type = MemberType.fromString(rs.getString("member_type"));
        o.setMemberType(type);
        o.setMemberTypeName(rs.getString("member_type_name"));
        o.setDurationDays(rs.getInt("duration_days"));
        o.setAmount(rs.getBigDecimal("amount"));
        o.setPayMethod(rs.getString("pay_method"));
        o.setPayStatus(rs.getString("pay_status"));
        o.setBeforeEndTime(toLocal(rs.getTimestamp("before_end_time")));
        o.setAfterStartTime(toLocal(rs.getTimestamp("after_start_time")));
        o.setAfterEndTime(toLocal(rs.getTimestamp("after_end_time")));
        o.setCreateTime(toLocal(rs.getTimestamp("create_time")));
        o.setPayTime(toLocal(rs.getTimestamp("pay_time")));
        return o;
    }

    private BusinessException dbError(String op, SQLException e) {
        LOG.log(Level.SEVERE, "t_recharge_order." + op + " 执行失败：" + e.getMessage(), e);
        return new BusinessException(ErrorCode.DB_ERROR, ErrorCode.DB_ERROR.getDefaultMessage(), e);
    }
}
