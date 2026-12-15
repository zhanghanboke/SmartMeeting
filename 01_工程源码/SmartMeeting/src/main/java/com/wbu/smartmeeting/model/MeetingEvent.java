package com.wbu.smartmeeting.model;

import com.wbu.smartmeeting.model.enums.EventType;

import java.time.LocalDateTime;

/**
 * 会议事件（表 {@code t_meeting_event}）：生命周期与异常证据链，测试与报告核对用。
 */
public class MeetingEvent {

    private Long id;
    private Long meetingId;
    private String meetingNo;
    private EventType eventType;
    private Long userId;
    private String detail;
    private LocalDateTime createTime;

    public MeetingEvent() {
    }

    public MeetingEvent(Long meetingId, String meetingNo, EventType eventType, Long userId, String detail,
                        LocalDateTime createTime) {
        this.meetingId = meetingId;
        this.meetingNo = meetingNo;
        this.eventType = eventType;
        this.userId = userId;
        this.detail = detail;
        this.createTime = createTime;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getMeetingId() {
        return meetingId;
    }

    public void setMeetingId(Long meetingId) {
        this.meetingId = meetingId;
    }

    public String getMeetingNo() {
        return meetingNo;
    }

    public void setMeetingNo(String meetingNo) {
        this.meetingNo = meetingNo;
    }

    public EventType getEventType() {
        return eventType;
    }

    public void setEventType(EventType eventType) {
        this.eventType = eventType;
    }

    public Long getUserId() {
        return userId;
    }

    public void setUserId(Long userId) {
        this.userId = userId;
    }

    public String getDetail() {
        return detail;
    }

    public void setDetail(String detail) {
        this.detail = detail;
    }

    public LocalDateTime getCreateTime() {
        return createTime;
    }

    public void setCreateTime(LocalDateTime createTime) {
        this.createTime = createTime;
    }

    @Override
    public String toString() {
        return "MeetingEvent{meetingNo='" + meetingNo + "', eventType=" + eventType + ", detail='" + detail + "'}";
    }
}
