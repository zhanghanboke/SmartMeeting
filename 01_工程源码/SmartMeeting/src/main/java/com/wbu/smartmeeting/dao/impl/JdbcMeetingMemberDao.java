package com.wbu.smartmeeting.dao.impl;

import com.wbu.smartmeeting.dao.MeetingMemberDao;
import com.wbu.smartmeeting.model.MeetingMember;
import com.wbu.smartmeeting.model.enums.MeetingRole;
import com.wbu.smartmeeting.model.enums.UserType;
import com.wbu.smartmeeting.util.AppLogger;
import com.wbu.smartmeeting.util.BusinessException;
import com.wbu.smartmeeting.util.DbUtil;
import com.wbu.smartmeeting.util.ErrorCode;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;

import static com.wbu.smartmeeting.dao.impl.JdbcUserDao.setTimestamp;
import static com.wbu.smartmeeting.dao.impl.JdbcUserDao.toLocal;

/**
 * {@code t_meeting_member} 的 JDBC 实现。
 *
 * <p>主持人置顶排序：{@code ORDER BY (role='HOST') DESC, join_time ASC, id ASC}。</p>
 */
public class JdbcMeetingMemberDao implements MeetingMemberDao {

    private static final Logger LOG = AppLogger.getLogger("dao");

    @Override
    public boolean insertOrUpdate(long meetingId, String meetingNo, long userId, MeetingRole role,
                                  LocalDateTime joinTime) {
        // 先查再插（同库唯一键 uk_meeting_user 兜底）：已存在只清 leave_time，保留原角色与加入时间
        MeetingMember existing = findByMeetingAndUser(meetingId, userId);
        if (existing != null) {
            clearLeaveTime(meetingId, userId);
            return false;
        }
        String sql = "INSERT INTO t_meeting_member (meeting_id, meeting_no, user_id, role, join_time, leave_time) "
                + "VALUES (?, ?, ?, ?, ?, NULL)";
        try (Connection conn = DbUtil.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setLong(1, meetingId);
            ps.setString(2, meetingNo);
            ps.setLong(3, userId);
            ps.setString(4, (role == null ? MeetingRole.PARTICIPANT : role).name());
            setTimestamp(ps, 5, joinTime);
            ps.executeUpdate();
            return true;
        } catch (SQLException e) {
            if (DbUtil.isDuplicateKey(e)) {
                // 并发下的重复加入：退回“清 leave_time”，保持幂等
                clearLeaveTime(meetingId, userId);
                return false;
            }
            throw dbError("insertOrUpdate", e);
        }
    }

    private void clearLeaveTime(long meetingId, long userId) {
        String sql = "UPDATE t_meeting_member SET leave_time = NULL WHERE meeting_id = ? AND user_id = ?";
        try (Connection conn = DbUtil.getConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, meetingId);
            ps.setLong(2, userId);
            ps.executeUpdate();
        } catch (SQLException e) {
            throw dbError("clearLeaveTime", e);
        }
    }

    @Override
    public List<MeetingMember> listByMeeting(long meetingId) {
        String sql = "SELECT m.id, m.meeting_id, m.meeting_no, m.user_id, m.role, m.join_time, m.leave_time, "
                + "u.member_name, u.user_type FROM t_meeting_member m JOIN t_user u ON u.id = m.user_id "
                + "WHERE m.meeting_id = ? ORDER BY (m.role = 'HOST') DESC, m.join_time ASC, m.id ASC";
        List<MeetingMember> list = new ArrayList<>();
        try (Connection conn = DbUtil.getConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, meetingId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    MeetingMember mm = new MeetingMember();
                    mm.setId(rs.getLong("id"));
                    mm.setMeetingId(rs.getLong("meeting_id"));
                    mm.setMeetingNo(rs.getString("meeting_no"));
                    mm.setUserId(rs.getLong("user_id"));
                    MeetingRole role = MeetingRole.fromString(rs.getString("role"));
                    mm.setRole(role == null ? MeetingRole.PARTICIPANT : role);
                    mm.setJoinTime(toLocal(rs.getTimestamp("join_time")));
                    mm.setLeaveTime(toLocal(rs.getTimestamp("leave_time")));
                    mm.setMemberName(rs.getString("member_name"));
                    UserType ut = UserType.fromString(rs.getString("user_type"));
                    mm.setUserType(ut == null ? UserType.NORMAL : ut);
                    list.add(mm);
                }
            }
            return list;
        } catch (SQLException e) {
            throw dbError("listByMeeting", e);
        }
    }

    @Override
    public MeetingMember findByMeetingAndUser(long meetingId, long userId) {
        String sql = "SELECT m.id, m.meeting_id, m.meeting_no, m.user_id, m.role, m.join_time, m.leave_time, "
                + "u.member_name, u.user_type FROM t_meeting_member m JOIN t_user u ON u.id = m.user_id "
                + "WHERE m.meeting_id = ? AND m.user_id = ? LIMIT 1";
        try (Connection conn = DbUtil.getConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, meetingId);
            ps.setLong(2, userId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    return null;
                }
                MeetingMember mm = new MeetingMember();
                mm.setId(rs.getLong("id"));
                mm.setMeetingId(rs.getLong("meeting_id"));
                mm.setMeetingNo(rs.getString("meeting_no"));
                mm.setUserId(rs.getLong("user_id"));
                MeetingRole role = MeetingRole.fromString(rs.getString("role"));
                mm.setRole(role == null ? MeetingRole.PARTICIPANT : role);
                mm.setJoinTime(toLocal(rs.getTimestamp("join_time")));
                mm.setLeaveTime(toLocal(rs.getTimestamp("leave_time")));
                mm.setMemberName(rs.getString("member_name"));
                UserType ut = UserType.fromString(rs.getString("user_type"));
                mm.setUserType(ut == null ? UserType.NORMAL : ut);
                return mm;
            }
        } catch (SQLException e) {
            throw dbError("findByMeetingAndUser", e);
        }
    }

    @Override
    public boolean isMember(long meetingId, long userId) {
        String sql = "SELECT 1 FROM t_meeting_member WHERE meeting_id = ? AND user_id = ? LIMIT 1";
        try (Connection conn = DbUtil.getConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, meetingId);
            ps.setLong(2, userId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        } catch (SQLException e) {
            throw dbError("isMember", e);
        }
    }

    @Override
    public void updateLeave(long meetingId, long userId, LocalDateTime leaveTime) {
        String sql = "UPDATE t_meeting_member SET leave_time = ? WHERE meeting_id = ? AND user_id = ?";
        try (Connection conn = DbUtil.getConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            setTimestamp(ps, 1, leaveTime);
            ps.setLong(2, meetingId);
            ps.setLong(3, userId);
            ps.executeUpdate();
        } catch (SQLException e) {
            throw dbError("updateLeave", e);
        }
    }

    @Override
    public List<String> listMemberNames(long meetingId) {
        String sql = "SELECT u.member_name FROM t_meeting_member m JOIN t_user u ON u.id = m.user_id "
                + "WHERE m.meeting_id = ? ORDER BY (m.role = 'HOST') DESC, m.join_time ASC, m.id ASC";
        List<String> names = new ArrayList<>();
        try (Connection conn = DbUtil.getConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, meetingId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    names.add(rs.getString(1));
                }
            }
            return names;
        } catch (SQLException e) {
            throw dbError("listMemberNames", e);
        }
    }

    @Override
    public int countByMeeting(long meetingId) {
        String sql = "SELECT COUNT(*) FROM t_meeting_member WHERE meeting_id = ?";
        try (Connection conn = DbUtil.getConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, meetingId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getInt(1) : 0;
            }
        } catch (SQLException e) {
            throw dbError("countByMeeting", e);
        }
    }

    private BusinessException dbError(String op, SQLException e) {
        LOG.log(Level.SEVERE, "t_meeting_member." + op + " 执行失败：" + e.getMessage(), e);
        return new BusinessException(ErrorCode.DB_ERROR, ErrorCode.DB_ERROR.getDefaultMessage(), e);
    }
}
