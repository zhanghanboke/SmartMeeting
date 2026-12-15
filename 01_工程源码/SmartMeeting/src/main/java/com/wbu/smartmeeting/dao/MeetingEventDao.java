package com.wbu.smartmeeting.dao;

import com.wbu.smartmeeting.model.MeetingEvent;

import java.util.List;

/**
 * {@code t_meeting_event} 数据访问接口（证据链）。
 */
public interface MeetingEventDao {

    long insert(MeetingEvent event);

    /** 某会议的全部事件（按时间、id 升序）。 */
    List<MeetingEvent> listByMeeting(long meetingId);

    /** 某会议某类事件（测试断言用，如“是否有 MINUTES_FAILED”）。 */
    List<MeetingEvent> listByMeetingAndType(long meetingId, String eventType);
}
