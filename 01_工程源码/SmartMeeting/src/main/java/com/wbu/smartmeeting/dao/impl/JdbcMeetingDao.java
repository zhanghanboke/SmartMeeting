package com.wbu.smartmeeting.dao.impl;

import com.wbu.smartmeeting.dao.MeetingDao;
import com.wbu.smartmeeting.model.Meeting;
import com.wbu.smartmeeting.model.enums.MeetingStatus;
import com.wbu.smartmeeting.model.enums.RecordingStatus;
import com.wbu.smartmeeting.util.AppLogger;
import com.wbu.smartmeeting.util.BusinessException;
import com.wbu.smartmeeting.util.DbUtil;
import com.wbu.smartmeeting.util.ErrorCode;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;

import static com.wbu.smartmeeting.dao.impl.JdbcUserDao.setTimestamp;
import static com.wbu.smartmeeting.dao.impl.JdbcUserDao.toLocal;

/**
 * {@code t_meeting} 的 JDBC 实现。
 */
public class JdbcMeetingDao implements MeetingDao {

    private static final Logger LOG = AppLogger.getLogger("dao");

    private static final String COLUMNS = "id, meeting_no, title, host_user_id, status, actual_start_time, "
            + "actual_end_time, duration_sec, recording_path, recording_size, recording_status, abnormal_flag, create_time";

    private static final String SQL_INSERT = "INSERT INTO t_meeting (meeting_no, title, host_user_id, status, "
            + "actual_start_time, actual_end_time, duration_sec, recording_path, recording_size, recording_status, "
            + "abnormal_flag, create_time) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";

    @Override
    public long insert(Meeting m) {
        try (Connection conn = DbUtil.getConnection();
             PreparedStatement ps = conn.prepareStatement(SQL_INSERT, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, m.getMeetingNo());
            ps.setString(2, m.getTitle());
            ps.setLong(3, m.getHostUserId());
            ps.setString(4, m.getStatus() == null ? MeetingStatus.SCHEDULED.name() : m.getStatus().name());
            setTimestamp(ps, 5, m.getActualStartTime());
            setTimestamp(ps, 6, m.getActualEndTime());
            if (m.getDurationSec() == null) {
                ps.setNull(7, Types.INTEGER);
            } else {
                ps.setInt(7, m.getDurationSec());
            }
            ps.setString(8, m.getRecordingPath());
            if (m.getRecordingSize() == null) {
                ps.setNull(9, Types.BIGINT);
            } else {
                ps.setLong(9, m.getRecordingSize());
            }
            ps.setString(10, m.getRecordingStatus() == null ? RecordingStatus.NONE.name() : m.getRecordingStatus().name());
            ps.setInt(11, m.getAbnormalFlag() == null ? 0 : m.getAbnormalFlag());
            setTimestamp(ps, 12, m.getCreateTime());
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) {
                    long id = keys.getLong(1);
                    m.setId(id);
                    return id;
                }
            }
            throw new BusinessException(ErrorCode.DB_ERROR, "新增会议后未取到自增主键");
        } catch (SQLException e) {
            throw dbError("insert", e);
        }
    }

    @Override
    public boolean insertIfAbsent(Meeting m) {
        try (Connection conn = DbUtil.getConnection();
             PreparedStatement ps = conn.prepareStatement(SQL_INSERT, Statement.RETURN_GENERATED_KEYS)) {
            bindInsert(ps, m);
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) {
                    m.setId(keys.getLong(1));
                }
            }
            return true;
        } catch (SQLException e) {
            if (DbUtil.isDuplicateKey(e)) {
                // 会议号撞号：不抛异常，交给 Service 换号重试（并发下也不会出现“先查后插”的竞态）
                LOG.warning("t_meeting 会议号冲突，换号重试：" + m.getMeetingNo());
                m.setId(null);
                return false;
            }
            throw dbError("insertIfAbsent", e);
        }
    }

    private void bindInsert(PreparedStatement ps, Meeting m) throws SQLException {
        ps.setString(1, m.getMeetingNo());
        ps.setString(2, m.getTitle());
        ps.setLong(3, m.getHostUserId());
        ps.setString(4, m.getStatus() == null ? MeetingStatus.SCHEDULED.name() : m.getStatus().name());
        setTimestamp(ps, 5, m.getActualStartTime());
        setTimestamp(ps, 6, m.getActualEndTime());
        if (m.getDurationSec() == null) {
            ps.setNull(7, Types.INTEGER);
        } else {
            ps.setInt(7, m.getDurationSec());
        }
        ps.setString(8, m.getRecordingPath());
        if (m.getRecordingSize() == null) {
            ps.setNull(9, Types.BIGINT);
        } else {
            ps.setLong(9, m.getRecordingSize());
        }
        ps.setString(10, m.getRecordingStatus() == null ? RecordingStatus.NONE.name() : m.getRecordingStatus().name());
        ps.setInt(11, m.getAbnormalFlag() == null ? 0 : m.getAbnormalFlag());
        setTimestamp(ps, 12, m.getCreateTime());
    }

    @Override
    public int casStart(long meetingId, LocalDateTime startTime) {
        String sql = "UPDATE t_meeting SET status = 'ONGOING', actual_start_time = ? WHERE id = ? AND status = 'SCHEDULED'";
        return updateCount(sql, ps -> {
            setTimestamp(ps, 1, startTime);
            ps.setLong(2, meetingId);
        }, "casStart");
    }

    @Override
    public int casEnd(long meetingId, LocalDateTime endTime, int durationSec) {
        String sql = "UPDATE t_meeting SET status = 'ENDED', actual_end_time = ?, duration_sec = ? "
                + "WHERE id = ? AND status = 'ONGOING'";
        return updateCount(sql, ps -> {
            setTimestamp(ps, 1, endTime);
            ps.setInt(2, durationSec);
            ps.setLong(3, meetingId);
        }, "casEnd");
    }

    @Override
    public List<String> listEndedSavedWithoutMinutes() {
        String sql = "SELECT t.meeting_no FROM t_meeting t WHERE t.status = 'ENDED' AND t.recording_status = 'SAVED' "
                + "AND NOT EXISTS (SELECT 1 FROM t_minutes m WHERE m.meeting_no = t.meeting_no) ORDER BY t.id ASC";
        List<String> list = new ArrayList<>();
        try (Connection conn = DbUtil.getConnection(); PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                list.add(rs.getString(1));
            }
            return list;
        } catch (SQLException e) {
            throw dbError("listEndedSavedWithoutMinutes", e);
        }
    }

    private int updateCount(String sql, Binder binder, String op) {
        try (Connection conn = DbUtil.getConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            binder.bind(ps);
            return ps.executeUpdate();
        } catch (SQLException e) {
            throw dbError(op, e);
        }
    }

    @Override
    public Meeting findById(long meetingId) {
        return queryById("SELECT " + COLUMNS + " FROM t_meeting WHERE id = ?", meetingId);
    }

    @Override
    public Meeting findByNo(String meetingNo) {
        if (meetingNo == null) {
            return null;
        }
        return queryByNo("SELECT " + COLUMNS + " FROM t_meeting WHERE meeting_no = ?", meetingNo.trim());
    }

    private Meeting queryById(String sql, long idParam) {
        try (Connection conn = DbUtil.getConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, idParam);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? map(rs) : null;
            }
        } catch (SQLException e) {
            throw dbError("findById", e);
        }
    }

    private Meeting queryByNo(String sql, String meetingNo) {
        try (Connection conn = DbUtil.getConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, meetingNo);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? map(rs) : null;
            }
        } catch (SQLException e) {
            throw dbError("findByNo", e);
        }
    }

    @Override
    public boolean existsByNo(String meetingNo) {
        String sql = "SELECT 1 FROM t_meeting WHERE meeting_no = ? LIMIT 1";
        try (Connection conn = DbUtil.getConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, meetingNo);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        } catch (SQLException e) {
            throw dbError("existsByNo", e);
        }
    }

    @Override
    public void updateStatus(long meetingId, MeetingStatus status) {
        update("UPDATE t_meeting SET status = ? WHERE id = ?", ps -> {
            ps.setString(1, status.name());
            ps.setLong(2, meetingId);
        }, "updateStatus");
    }

    @Override
    public void updateTitle(long meetingId, String title) {
        update("UPDATE t_meeting SET title = ? WHERE id = ?", ps -> {
            ps.setString(1, title);
            ps.setLong(2, meetingId);
        }, "updateTitle");
    }

    @Override
    public void updateStart(long meetingId, LocalDateTime startTime) {
        update("UPDATE t_meeting SET actual_start_time = ? WHERE id = ?", ps -> {
            setTimestamp(ps, 1, startTime);
            ps.setLong(2, meetingId);
        }, "updateStart");
    }

    @Override
    public void updateEnd(long meetingId, LocalDateTime endTime, int durationSec) {
        update("UPDATE t_meeting SET actual_end_time = ?, duration_sec = ? WHERE id = ?", ps -> {
            setTimestamp(ps, 1, endTime);
            ps.setInt(2, durationSec);
            ps.setLong(3, meetingId);
        }, "updateEnd");
    }

    @Override
    public void updateRecording(long meetingId, String recordingPath, Long recordingSize,
                                RecordingStatus recordingStatus, Integer durationSec) {
        // 用 COALESCE：传 null 表示“本次不修改该列”，避免把已落盘的路径/大小抹掉
        String sql = "UPDATE t_meeting SET recording_path = COALESCE(?, recording_path), "
                + "recording_size = COALESCE(?, recording_size), recording_status = ?, "
                + "duration_sec = COALESCE(?, duration_sec) WHERE id = ?";
        update(sql, ps -> {
            if (recordingPath == null || recordingPath.isBlank()) {
                ps.setNull(1, Types.VARCHAR);
            } else {
                ps.setString(1, recordingPath);
            }
            if (recordingSize == null || recordingSize <= 0) {
                ps.setNull(2, Types.BIGINT);
            } else {
                ps.setLong(2, recordingSize);
            }
            ps.setString(3, (recordingStatus == null ? RecordingStatus.NONE : recordingStatus).name());
            if (durationSec == null || durationSec < 0) {
                ps.setNull(4, Types.INTEGER);
            } else {
                ps.setInt(4, durationSec);
            }
            ps.setLong(5, meetingId);
        }, "updateRecording");
    }

    @Override
    public void markAbnormalFinished(long meetingId, LocalDateTime endTime, int durationSec,
                                     RecordingStatus recordingStatus, Long recordingSize, String recordingPath) {
        String sql = "UPDATE t_meeting SET status = 'ENDED', abnormal_flag = 1, actual_end_time = ?, "
                + "duration_sec = ?, recording_status = ?, recording_size = COALESCE(?, recording_size), "
                + "recording_path = COALESCE(?, recording_path) WHERE id = ?";
        update(sql, ps -> {
            setTimestamp(ps, 1, endTime);
            ps.setInt(2, durationSec);
            ps.setString(3, (recordingStatus == null ? RecordingStatus.FAILED : recordingStatus).name());
            if (recordingSize == null || recordingSize <= 0) {
                ps.setNull(4, Types.BIGINT);
            } else {
                ps.setLong(4, recordingSize);
            }
            if (recordingPath == null || recordingPath.isBlank()) {
                ps.setNull(5, Types.VARCHAR);
            } else {
                ps.setString(5, recordingPath);
            }
            ps.setLong(6, meetingId);
        }, "markAbnormalFinished");
    }

    @Override
    public List<Meeting> listByUser(long userId) {
        String sql = "SELECT DISTINCT t.id, t.meeting_no, t.title, t.host_user_id, t.status, t.actual_start_time, "
                + "t.actual_end_time, t.duration_sec, t.recording_path, t.recording_size, t.recording_status, "
                + "t.abnormal_flag, t.create_time FROM t_meeting t "
                + "LEFT JOIN t_meeting_member m ON m.meeting_id = t.id "
                + "WHERE t.host_user_id = ? OR m.user_id = ? "
                + "ORDER BY t.create_time DESC, t.id DESC";
        List<Meeting> list = new ArrayList<>();
        try (Connection conn = DbUtil.getConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, userId);
            ps.setLong(2, userId);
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
    public List<Meeting> listOngoing() {
        String sql = "SELECT " + COLUMNS + " FROM t_meeting WHERE status = 'ONGOING' ORDER BY id ASC";
        List<Meeting> list = new ArrayList<>();
        try (Connection conn = DbUtil.getConnection(); PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                list.add(map(rs));
            }
            return list;
        } catch (SQLException e) {
            throw dbError("listOngoing", e);
        }
    }

    // ------------------------------------------------------------ 内部辅助

    @FunctionalInterface
    private interface Binder {
        void bind(PreparedStatement ps) throws SQLException;
    }

    private void update(String sql, Binder binder, String op) {
        try (Connection conn = DbUtil.getConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            binder.bind(ps);
            ps.executeUpdate();
        } catch (SQLException e) {
            throw dbError(op, e);
        }
    }

    private Meeting map(ResultSet rs) throws SQLException {
        Meeting m = new Meeting();
        m.setId(rs.getLong("id"));
        m.setMeetingNo(rs.getString("meeting_no"));
        m.setTitle(rs.getString("title"));
        m.setHostUserId(rs.getLong("host_user_id"));
        MeetingStatus st = MeetingStatus.fromString(rs.getString("status"));
        m.setStatus(st == null ? MeetingStatus.SCHEDULED : st);
        m.setActualStartTime(toLocal(rs.getTimestamp("actual_start_time")));
        m.setActualEndTime(toLocal(rs.getTimestamp("actual_end_time")));
        int duration = rs.getInt("duration_sec");
        m.setDurationSec(rs.wasNull() ? null : duration);
        m.setRecordingPath(rs.getString("recording_path"));
        long size = rs.getLong("recording_size");
        m.setRecordingSize(rs.wasNull() ? null : size);
        RecordingStatus rsStatus = RecordingStatus.fromString(rs.getString("recording_status"));
        m.setRecordingStatus(rsStatus == null ? RecordingStatus.NONE : rsStatus);
        m.setAbnormalFlag(rs.getInt("abnormal_flag"));
        m.setCreateTime(toLocal(rs.getTimestamp("create_time")));
        return m;
    }

    private BusinessException dbError(String op, SQLException e) {
        LOG.log(Level.SEVERE, "t_meeting." + op + " 执行失败：" + e.getMessage(), e);
        return new BusinessException(ErrorCode.DB_ERROR, ErrorCode.DB_ERROR.getDefaultMessage(), e);
    }
}
