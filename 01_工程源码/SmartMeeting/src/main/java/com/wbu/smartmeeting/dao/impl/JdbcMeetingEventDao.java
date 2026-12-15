package com.wbu.smartmeeting.dao.impl;

import com.wbu.smartmeeting.dao.MeetingEventDao;
import com.wbu.smartmeeting.model.MeetingEvent;
import com.wbu.smartmeeting.model.enums.EventType;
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
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;

import static com.wbu.smartmeeting.dao.impl.JdbcUserDao.setTimestamp;
import static com.wbu.smartmeeting.dao.impl.JdbcUserDao.toLocal;

/**
 * {@code t_meeting_event} 的 JDBC 实现（会议事件证据链）。
 */
public class JdbcMeetingEventDao implements MeetingEventDao {

    private static final Logger LOG = AppLogger.getLogger("dao");

    private static final String COLUMNS = "id, meeting_id, meeting_no, event_type, user_id, detail, create_time";

    private static final String SQL_INSERT = "INSERT INTO t_meeting_event (meeting_id, meeting_no, event_type, "
            + "user_id, detail, create_time) VALUES (?, ?, ?, ?, ?, ?)";

    /** detail 列是 VARCHAR(500)：超长截断，绝不让写事件把主流程带崩。 */
    private static final int DETAIL_MAX = 500;

    @Override
    public long insert(MeetingEvent e) {
        String detail = e.getDetail();
        if (detail != null && detail.length() > DETAIL_MAX) {
            detail = detail.substring(0, DETAIL_MAX);
        }
        try (Connection conn = DbUtil.getConnection();
             PreparedStatement ps = conn.prepareStatement(SQL_INSERT, Statement.RETURN_GENERATED_KEYS)) {
            ps.setLong(1, e.getMeetingId() == null ? 0L : e.getMeetingId());
            ps.setString(2, e.getMeetingNo() == null ? "000000000" : e.getMeetingNo());
            EventType type = e.getEventType();
            ps.setString(3, type == null ? EventType.CREATED.name() : type.name());
            if (e.getUserId() == null) {
                ps.setNull(4, Types.BIGINT);
            } else {
                ps.setLong(4, e.getUserId());
            }
            ps.setString(5, detail);
            setTimestamp(ps, 6, e.getCreateTime());
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) {
                    long id = keys.getLong(1);
                    e.setId(id);
                    return id;
                }
            }
            return 0L;
        } catch (SQLException ex) {
            LOG.log(Level.SEVERE, "t_meeting_event.insert 执行失败：" + ex.getMessage(), ex);
            throw new BusinessException(ErrorCode.DB_ERROR, ErrorCode.DB_ERROR.getDefaultMessage(), ex);
        }
    }

    @Override
    public List<MeetingEvent> listByMeeting(long meetingId) {
        String sql = "SELECT " + COLUMNS + " FROM t_meeting_event WHERE meeting_id = ? ORDER BY create_time ASC, id ASC";
        return query(sql, meetingId, null);
    }

    @Override
    public List<MeetingEvent> listByMeetingAndType(long meetingId, String eventType) {
        String sql = "SELECT " + COLUMNS + " FROM t_meeting_event WHERE meeting_id = ? AND event_type = ? "
                + "ORDER BY create_time ASC, id ASC";
        return query(sql, meetingId, eventType);
    }

    private List<MeetingEvent> query(String sql, long meetingId, String eventType) {
        List<MeetingEvent> list = new ArrayList<>();
        try (Connection conn = DbUtil.getConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, meetingId);
            if (eventType != null) {
                ps.setString(2, eventType);
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    MeetingEvent e = new MeetingEvent();
                    e.setId(rs.getLong("id"));
                    e.setMeetingId(rs.getLong("meeting_id"));
                    e.setMeetingNo(rs.getString("meeting_no"));
                    EventType type = EventType.fromString(rs.getString("event_type"));
                    e.setEventType(type);
                    long uid = rs.getLong("user_id");
                    e.setUserId(rs.wasNull() ? null : uid);
                    e.setDetail(rs.getString("detail"));
                    e.setCreateTime(toLocal(rs.getTimestamp("create_time")));
                    list.add(e);
                }
            }
            return list;
        } catch (SQLException ex) {
            LOG.log(Level.SEVERE, "t_meeting_event.list 执行失败：" + ex.getMessage(), ex);
            throw new BusinessException(ErrorCode.DB_ERROR, ErrorCode.DB_ERROR.getDefaultMessage(), ex);
        }
    }
}
