package com.wbu.smartmeeting.dao;

import com.wbu.smartmeeting.model.MeetingMember;
import com.wbu.smartmeeting.model.enums.MeetingRole;

import java.time.LocalDateTime;
import java.util.List;

/**
 * {@code t_meeting_member} 数据访问接口。
 */
public interface MeetingMemberDao {

    /**
     * 幂等加入（唯一键 {@code uk_meeting_user(meeting_id, user_id)}）：
     * 已存在则只清 {@code leave_time}（保留原 role 与 join_time），返回 {@code false}；不存在则插入，返回 {@code true}。
     */
    boolean insertOrUpdate(long meetingId, String meetingNo, long userId, MeetingRole role, LocalDateTime joinTime);

    /** 参会人列表（联表 {@code t_user} 带出 member_name / user_type；主持人置顶，其余按加入时间）。 */
    List<MeetingMember> listByMeeting(long meetingId);

    MeetingMember findByMeetingAndUser(long meetingId, long userId);

    boolean isMember(long meetingId, long userId);

    /** 写离开时间。 */
    void updateLeave(long meetingId, long userId, LocalDateTime leaveTime);

    /** 只取姓名列表（主持人置顶；纪要用）。 */
    List<String> listMemberNames(long meetingId);

    /** 成员数。 */
    int countByMeeting(long meetingId);
}
