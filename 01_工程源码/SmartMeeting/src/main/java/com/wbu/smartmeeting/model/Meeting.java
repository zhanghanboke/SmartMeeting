package com.wbu.smartmeeting.model;

import com.wbu.smartmeeting.model.enums.MeetingStatus;
import com.wbu.smartmeeting.model.enums.RecordingStatus;

import java.time.LocalDateTime;

/**
 * 会议信息（表 {@code t_meeting}）。
 *
 * <p>会议号 9 位纯数字（{@code ^[1-9]\d{8}$}）；{@code status} 只有 SCHEDULED / ONGOING / ENDED。</p>
 */
public class Meeting {

    private Long id;
    private String meetingNo;
    private String title;
    private Long hostUserId;
    private MeetingStatus status = MeetingStatus.SCHEDULED;
    private LocalDateTime actualStartTime;
    private LocalDateTime actualEndTime;
    private Integer durationSec;
    private String recordingPath;
    private Long recordingSize;
    private RecordingStatus recordingStatus = RecordingStatus.NONE;
    private Integer abnormalFlag = 0;
    private LocalDateTime createTime;

    public Meeting() {
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public long getIdValue() {
        return id == null ? 0L : id;
    }

    public String getMeetingNo() {
        return meetingNo;
    }

    public void setMeetingNo(String meetingNo) {
        this.meetingNo = meetingNo;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public Long getHostUserId() {
        return hostUserId;
    }

    public void setHostUserId(Long hostUserId) {
        this.hostUserId = hostUserId;
    }

    public MeetingStatus getStatus() {
        return status;
    }

    public void setStatus(MeetingStatus status) {
        this.status = status;
    }

    public LocalDateTime getActualStartTime() {
        return actualStartTime;
    }

    public void setActualStartTime(LocalDateTime actualStartTime) {
        this.actualStartTime = actualStartTime;
    }

    public LocalDateTime getActualEndTime() {
        return actualEndTime;
    }

    public void setActualEndTime(LocalDateTime actualEndTime) {
        this.actualEndTime = actualEndTime;
    }

    public Integer getDurationSec() {
        return durationSec;
    }

    public void setDurationSec(Integer durationSec) {
        this.durationSec = durationSec;
    }

    public String getRecordingPath() {
        return recordingPath;
    }

    public void setRecordingPath(String recordingPath) {
        this.recordingPath = recordingPath;
    }

    public Long getRecordingSize() {
        return recordingSize;
    }

    public void setRecordingSize(Long recordingSize) {
        this.recordingSize = recordingSize;
    }

    public RecordingStatus getRecordingStatus() {
        return recordingStatus;
    }

    public void setRecordingStatus(RecordingStatus recordingStatus) {
        this.recordingStatus = recordingStatus;
    }

    public Integer getAbnormalFlag() {
        return abnormalFlag;
    }

    public void setAbnormalFlag(Integer abnormalFlag) {
        this.abnormalFlag = abnormalFlag;
    }

    public boolean isAbnormal() {
        return abnormalFlag != null && abnormalFlag == 1;
    }

    public LocalDateTime getCreateTime() {
        return createTime;
    }

    public void setCreateTime(LocalDateTime createTime) {
        this.createTime = createTime;
    }

    /** 是否已结束（只读态）。 */
    public boolean isEnded() {
        return status == MeetingStatus.ENDED;
    }

    @Override
    public String toString() {
        return "Meeting{id=" + id + ", meetingNo='" + meetingNo + "', title='" + title + "', status=" + status
                + ", hostUserId=" + hostUserId + "}";
    }
}
