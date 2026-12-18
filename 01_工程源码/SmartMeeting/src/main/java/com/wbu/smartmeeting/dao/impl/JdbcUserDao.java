package com.wbu.smartmeeting.dao.impl;

import com.wbu.smartmeeting.dao.UserDao;
import com.wbu.smartmeeting.model.User;
import com.wbu.smartmeeting.model.enums.UserType;
import com.wbu.smartmeeting.util.AppLogger;
import com.wbu.smartmeeting.util.BusinessException;
import com.wbu.smartmeeting.util.DbUtil;
import com.wbu.smartmeeting.util.ErrorCode;
import com.wbu.smartmeeting.util.Validator;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * {@code t_user} 的 JDBC 实现（全 PreparedStatement）。
 */
public class JdbcUserDao implements UserDao {

    private static final Logger LOG = AppLogger.getLogger("dao");

    private static final String COLUMNS =
            "id, member_name, password_hash, salt, contact, user_type, member_start_time, member_end_time, "
                    + "create_time, last_login_time, status";

    private static final String SQL_INSERT =
            "INSERT INTO t_user (member_name, password_hash, salt, contact, user_type, member_start_time, "
                    + "member_end_time, create_time, last_login_time, status) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";

    @Override
    public User findById(long userId) {
        try (Connection conn = DbUtil.getConnection()) {
            return findById(userId, conn);
        } catch (SQLException e) {
            throw dbError("findById", e);
        }
    }

    private User findById(long userId, Connection conn) throws SQLException {
        String sql = "SELECT " + COLUMNS + " FROM t_user WHERE id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? map(rs) : null;
            }
        }
    }

    @Override
    public User findByMemberName(String memberName) {
        if (memberName == null) {
            return null;
        }
        String sql = "SELECT " + COLUMNS + " FROM t_user WHERE member_name = ?";
        try (Connection conn = DbUtil.getConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, memberName.trim());
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? map(rs) : null;
            }
        } catch (SQLException e) {
            throw dbError("findByMemberName", e);
        }
    }

    @Override
    public boolean existsByMemberName(String memberName) {
        if (memberName == null) {
            return false;
        }
        String sql = "SELECT 1 FROM t_user WHERE member_name = ? LIMIT 1";
        try (Connection conn = DbUtil.getConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, memberName.trim());
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        } catch (SQLException e) {
            throw dbError("existsByMemberName", e);
        }
    }

    @Override
    public long insert(User user) {
        try (Connection conn = DbUtil.getConnection();
             PreparedStatement ps = conn.prepareStatement(SQL_INSERT, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, user.getMemberName());
            ps.setString(2, user.getPasswordHash());
            ps.setString(3, user.getSalt());
            ps.setString(4, user.getContact());
            ps.setString(5, user.getUserType() == null ? UserType.NORMAL.name() : user.getUserType().name());
            setTimestamp(ps, 6, user.getMemberStartTime());
            setTimestamp(ps, 7, user.getMemberEndTime());
            setTimestamp(ps, 8, user.getCreateTime());
            setTimestamp(ps, 9, user.getLastLoginTime());
            ps.setInt(10, user.getStatus() == null ? 1 : user.getStatus());
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) {
                    long id = keys.getLong(1);
                    user.setId(id);
                    return id;
                }
            }
            throw new BusinessException(ErrorCode.DB_ERROR, "新增用户后未取到自增主键");
        } catch (SQLException e) {
            if (DbUtil.isDuplicateKey(e)) {
                // 并发兜底：唯一键冲突与“重名”同一文案（01 §3.1）
                throw new BusinessException(ErrorCode.DUPLICATE_MEMBER_NAME, Validator.MSG_MEMBER_NAME_DUPLICATE);
            }
            throw dbError("insert", e);
        }
    }

    @Override
    public void updateLoginTime(long userId, LocalDateTime time) {
        String sql = "UPDATE t_user SET last_login_time = ? WHERE id = ?";
        try (Connection conn = DbUtil.getConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            setTimestamp(ps, 1, time);
            ps.setLong(2, userId);
            ps.executeUpdate();
        } catch (SQLException e) {
            throw dbError("updateLoginTime", e);
        }
    }

    @Override
    public void updateAfterRecharge(long userId, UserType userType, LocalDateTime memberStartTime,
                                    LocalDateTime memberEndTime) {
        try (Connection conn = DbUtil.getConnection()) {
            updateAfterRecharge(userId, userType, memberStartTime, memberEndTime, conn);
        } catch (SQLException e) {
            throw dbError("updateAfterRecharge", e);
        }
    }

    @Override
    public void updateAfterRecharge(long userId, UserType userType, LocalDateTime memberStartTime,
                                    LocalDateTime memberEndTime, Connection conn) throws SQLException {
        String sql = "UPDATE t_user SET user_type = ?, member_start_time = ?, member_end_time = ? WHERE id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, userType == null ? UserType.NORMAL.name() : userType.name());
            setTimestamp(ps, 2, memberStartTime);
            setTimestamp(ps, 3, memberEndTime);
            ps.setLong(4, userId);
            ps.executeUpdate();
        }
    }

    @Override
    public void updateContact(long userId, String contact) {
        String sql = "UPDATE t_user SET contact = ? WHERE id = ?";
        try (Connection conn = DbUtil.getConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, contact);
            ps.setLong(2, userId);
            ps.executeUpdate();
        } catch (SQLException e) {
            throw dbError("updateContact", e);
        }
    }

    @Override
    public void updateProfile(long userId, String memberName, String contact) {
        String sql = "UPDATE t_user SET member_name = ?, contact = ? WHERE id = ?";
        try (Connection conn = DbUtil.getConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, memberName);
            ps.setString(2, contact);
            ps.setLong(3, userId);
            ps.executeUpdate();
        } catch (SQLException e) {
            if (DbUtil.isDuplicateKey(e)) {
                throw new BusinessException(ErrorCode.DUPLICATE_MEMBER_NAME, Validator.MSG_MEMBER_NAME_DUPLICATE);
            }
            throw dbError("updateProfile", e);
        }
    }

    @Override
    public void updateMemberName(long userId, String memberName) {
        String sql = "UPDATE t_user SET member_name = ? WHERE id = ?";
        try (Connection conn = DbUtil.getConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, memberName);
            ps.setLong(2, userId);
            ps.executeUpdate();
        } catch (SQLException e) {
            if (DbUtil.isDuplicateKey(e)) {
                throw new BusinessException(ErrorCode.DUPLICATE_MEMBER_NAME, Validator.MSG_MEMBER_NAME_DUPLICATE);
            }
            throw dbError("updateMemberName", e);
        }
    }

    @Override
    public void updatePassword(long userId, String passwordHash, String salt) {
        String sql = "UPDATE t_user SET password_hash = ?, salt = ? WHERE id = ?";
        try (Connection conn = DbUtil.getConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, passwordHash);
            ps.setString(2, salt);
            ps.setLong(3, userId);
            ps.executeUpdate();
        } catch (SQLException e) {
            throw dbError("updatePassword", e);
        }
    }

    @Override
    public List<User> listAll() {
        String sql = "SELECT " + COLUMNS + " FROM t_user ORDER BY id ASC";
        List<User> list = new ArrayList<>();
        try (Connection conn = DbUtil.getConnection(); PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                list.add(map(rs));
            }
            return list;
        } catch (SQLException e) {
            throw dbError("listAll", e);
        }
    }

    @Override
    public User findByIdForUpdate(long userId, Connection conn) throws SQLException {
        String sql = "SELECT " + COLUMNS + " FROM t_user WHERE id = ? FOR UPDATE";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? map(rs) : null;
            }
        }
    }

    // ------------------------------------------------------------ 内部辅助

    static void setTimestamp(PreparedStatement ps, int index, LocalDateTime time) throws SQLException {
        if (time == null) {
            ps.setNull(index, Types.TIMESTAMP);
        } else {
            ps.setTimestamp(index, Timestamp.valueOf(time));
        }
    }

    private User map(ResultSet rs) throws SQLException {
        User u = new User();
        u.setId(rs.getLong("id"));
        u.setMemberName(rs.getString("member_name"));
        u.setPasswordHash(rs.getString("password_hash"));
        u.setSalt(rs.getString("salt"));
        u.setContact(rs.getString("contact"));
        UserType type = UserType.fromString(rs.getString("user_type"));
        u.setUserType(type == null ? UserType.NORMAL : type);
        u.setMemberStartTime(toLocal(rs.getTimestamp("member_start_time")));
        u.setMemberEndTime(toLocal(rs.getTimestamp("member_end_time")));
        u.setCreateTime(toLocal(rs.getTimestamp("create_time")));
        u.setLastLoginTime(toLocal(rs.getTimestamp("last_login_time")));
        u.setStatus(rs.getInt("status"));
        return u;
    }

    static LocalDateTime toLocal(Timestamp ts) {
        return ts == null ? null : ts.toLocalDateTime();
    }

    static BusinessException dbError(String op, SQLException e) {
        LOG.log(Level.SEVERE, "t_user." + op + " 执行失败：" + e.getMessage(), e);
        return new BusinessException(ErrorCode.DB_ERROR, ErrorCode.DB_ERROR.getDefaultMessage(), e);
    }
}
