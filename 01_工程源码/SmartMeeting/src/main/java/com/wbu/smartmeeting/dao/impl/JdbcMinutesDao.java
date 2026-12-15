package com.wbu.smartmeeting.dao.impl;

import com.wbu.smartmeeting.dao.MinutesDao;
import com.wbu.smartmeeting.model.Minutes;
import com.wbu.smartmeeting.model.enums.MinutesStatus;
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
 * {@code t_minutes} 的 JDBC 实现（含纪要查询：DONE + 成员隔离 + 多词 AND + LIKE 转义）。
 */
public class JdbcMinutesDao implements MinutesDao {

    private static final Logger LOG = AppLogger.getLogger("dao");

    private static final String COLUMNS = "id, meeting_id, meeting_no, title, content, keywords, file_path, "
            + "word_count, transcribe_ms, model, status, error_msg, retry_count, create_time, update_time";

    private static final String SQL_INSERT = "INSERT INTO t_minutes (meeting_id, meeting_no, title, content, keywords, "
            + "file_path, word_count, transcribe_ms, model, status, error_msg, retry_count, create_time, update_time) "
            + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";

    private static final String SQL_UPDATE = "UPDATE t_minutes SET title = ?, content = ?, keywords = ?, file_path = ?, "
            + "word_count = ?, transcribe_ms = ?, model = ?, status = ?, error_msg = ?, retry_count = ?, "
            + "update_time = ? WHERE id = ?";

    private static final String ESCAPE_CLAUSE = " ESCAPE '\\\\'";

    @Override
    public long upsert(Minutes m) {
        try (Connection conn = DbUtil.getConnection()) {
            conn.setAutoCommit(true);
            Minutes existing = findByMeetingId(m.getMeetingId(), conn);
            if (existing == null) {
                try {
                    long id = insert(m, conn);
                    m.setId(id);
                    return id;
                } catch (SQLException dup) {
                    if (!DbUtil.isDuplicateKey(dup)) {
                        throw dup;
                    }
                    // 并发插入撞唯一键：退化为更新已存在行
                    Minutes again = findByMeetingId(m.getMeetingId(), conn);
                    if (again == null) {
                        throw dup;
                    }
                    m.setId(again.getId());
                    if (m.getCreateTime() == null) {
                        m.setCreateTime(again.getCreateTime());
                    }
                    update(m, conn);
                    return again.getId();
                }
            }
            m.setId(existing.getId());
            if (m.getCreateTime() == null) {
                m.setCreateTime(existing.getCreateTime());
            }
            update(m, conn);
            return existing.getId();
        } catch (SQLException e) {
            throw dbError("upsert", e);
        }
    }

    private long insert(Minutes m, Connection conn) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(SQL_INSERT, Statement.RETURN_GENERATED_KEYS)) {
            ps.setLong(1, m.getMeetingId());
            ps.setString(2, m.getMeetingNo());
            ps.setString(3, m.getTitle());
            ps.setString(4, m.getContent());
            ps.setString(5, m.getKeywords());
            ps.setString(6, m.getFilePath());
            setInteger(ps, 7, m.getWordCount());
            setInteger(ps, 8, m.getTranscribeMs());
            ps.setString(9, m.getModel());
            ps.setString(10, (m.getStatus() == null ? MinutesStatus.PENDING : m.getStatus()).name());
            ps.setString(11, m.getErrorMsg());
            ps.setInt(12, m.getRetryCount() == null ? 0 : m.getRetryCount());
            setTimestamp(ps, 13, m.getCreateTime());
            setTimestamp(ps, 14, m.getUpdateTime());
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) {
                    return keys.getLong(1);
                }
            }
            throw new SQLException("插入 t_minutes 后未取到自增主键");
        }
    }

    private void update(Minutes m, Connection conn) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(SQL_UPDATE)) {
            ps.setString(1, m.getTitle());
            ps.setString(2, m.getContent());
            ps.setString(3, m.getKeywords());
            ps.setString(4, m.getFilePath());
            setInteger(ps, 5, m.getWordCount());
            setInteger(ps, 6, m.getTranscribeMs());
            ps.setString(7, m.getModel());
            ps.setString(8, (m.getStatus() == null ? MinutesStatus.PENDING : m.getStatus()).name());
            ps.setString(9, m.getErrorMsg());
            ps.setInt(10, m.getRetryCount() == null ? 0 : m.getRetryCount());
            setTimestamp(ps, 11, m.getUpdateTime());
            ps.setLong(12, m.getId());
            ps.executeUpdate();
        }
    }

    @Override
    public Minutes findByMeetingNo(String meetingNo) {
        if (meetingNo == null) {
            return null;
        }
        String sql = "SELECT " + COLUMNS + " FROM t_minutes WHERE meeting_no = ?";
        try (Connection conn = DbUtil.getConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, meetingNo.trim());
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? map(rs) : null;
            }
        } catch (SQLException e) {
            throw dbError("findByMeetingNo", e);
        }
    }

    @Override
    public Minutes findById(long minutesId) {
        String sql = "SELECT " + COLUMNS + " FROM t_minutes WHERE id = ?";
        try (Connection conn = DbUtil.getConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, minutesId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? map(rs) : null;
            }
        } catch (SQLException e) {
            throw dbError("findById", e);
        }
    }

    @Override
    public Minutes findByMeetingId(long meetingId) {
        try (Connection conn = DbUtil.getConnection()) {
            return findByMeetingId(meetingId, conn);
        } catch (SQLException e) {
            throw dbError("findByMeetingId", e);
        }
    }

    private Minutes findByMeetingId(long meetingId, Connection conn) throws SQLException {
        String sql = "SELECT " + COLUMNS + " FROM t_minutes WHERE meeting_id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, meetingId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? map(rs) : null;
            }
        }
    }

    @Override
    public List<Minutes> search(long userId, List<String> keywordPatterns) {
        StringBuilder sql = new StringBuilder();
        sql.append("SELECT ").append(COLUMNS).append(" FROM t_minutes t WHERE t.status = 'DONE' ");
        sql.append("AND EXISTS (SELECT 1 FROM t_meeting_member m WHERE m.meeting_id = t.meeting_id AND m.user_id = ?) ");
        int groups = keywordPatterns == null ? 0 : keywordPatterns.size();
        for (int i = 0; i < groups; i++) {
            sql.append("AND (t.title LIKE ?").append(ESCAPE_CLAUSE)
               .append(" OR t.content LIKE ?").append(ESCAPE_CLAUSE)
               .append(" OR t.keywords LIKE ?").append(ESCAPE_CLAUSE).append(") ");
        }
        sql.append("ORDER BY t.create_time DESC, t.id DESC LIMIT 50");

        List<Minutes> list = new ArrayList<>();
        try (Connection conn = DbUtil.getConnection(); PreparedStatement ps = conn.prepareStatement(sql.toString())) {
            int idx = 1;
            ps.setLong(idx++, userId);
            for (int i = 0; i < groups; i++) {
                String pattern = keywordPatterns.get(i);
                ps.setString(idx++, pattern);
                ps.setString(idx++, pattern);
                ps.setString(idx++, pattern);
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(map(rs));
                }
            }
            return list;
        } catch (SQLException e) {
            throw dbError("search", e);
        }
    }

    // ------------------------------------------------------------ 内部辅助

    private static void setInteger(PreparedStatement ps, int index, Integer value) throws SQLException {
        if (value == null) {
            ps.setNull(index, Types.INTEGER);
        } else {
            ps.setInt(index, value);
        }
    }

    private Minutes map(ResultSet rs) throws SQLException {
        Minutes m = new Minutes();
        m.setId(rs.getLong("id"));
        m.setMeetingId(rs.getLong("meeting_id"));
        m.setMeetingNo(rs.getString("meeting_no"));
        m.setTitle(rs.getString("title"));
        m.setContent(rs.getString("content"));
        m.setKeywords(rs.getString("keywords"));
        m.setFilePath(rs.getString("file_path"));
        int wc = rs.getInt("word_count");
        m.setWordCount(rs.wasNull() ? null : wc);
        int ms = rs.getInt("transcribe_ms");
        m.setTranscribeMs(rs.wasNull() ? null : ms);
        m.setModel(rs.getString("model"));
        MinutesStatus st = MinutesStatus.fromString(rs.getString("status"));
        m.setStatus(st == null ? MinutesStatus.PENDING : st);
        m.setErrorMsg(rs.getString("error_msg"));
        m.setRetryCount(rs.getInt("retry_count"));
        m.setCreateTime(toLocal(rs.getTimestamp("create_time")));
        m.setUpdateTime(toLocal(rs.getTimestamp("update_time")));
        return m;
    }

    private BusinessException dbError(String op, SQLException e) {
        LOG.log(Level.SEVERE, "t_minutes." + op + " 执行失败：" + e.getMessage(), e);
        return new BusinessException(ErrorCode.DB_ERROR, ErrorCode.DB_ERROR.getDefaultMessage(), e);
    }
}
