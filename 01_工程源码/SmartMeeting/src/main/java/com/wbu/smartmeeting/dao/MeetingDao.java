package com.wbu.smartmeeting.dao;

import com.wbu.smartmeeting.model.Meeting;
import com.wbu.smartmeeting.model.enums.MeetingStatus;
import com.wbu.smartmeeting.model.enums.RecordingStatus;

import java.time.LocalDateTime;
import java.util.List;

/**
 * {@code t_meeting} 数据访问接口。
 */
public interface MeetingDao {

    /** 新增会议，返回自增主键并回填 {@code meeting.id}。 */
    long insert(Meeting meeting);

    Meeting findById(long meetingId);

    /** 按会议号查（不存在返回 null）。 */
    Meeting findByNo(String meetingNo);

    boolean existsByNo(String meetingNo);

    void updateStatus(long meetingId, MeetingStatus status);

    void updateTitle(long meetingId, String title);

    /** 开始会议：写 actual_start_time（status 由 {@link #updateStatus} 单独更新）。 */
    void updateStart(long meetingId, LocalDateTime startTime);

    /** 结束会议：写 actual_end_time 与 duration_sec（status 由 {@link #updateStatus} 单独更新）。 */
    void updateEnd(long meetingId, LocalDateTime endTime, int durationSec);

    /** 录制落盘回调：写 recording_path / recording_size / recording_status / duration_sec（允许 null）。 */
    void updateRecording(long meetingId, String recordingPath, Long recordingSize, RecordingStatus recordingStatus,
                         Integer durationSec);

    /**
     * 启动兜底：异常中断的会议置 ENDED + abnormal_flag=1 + 结束时间/时长 + 录制状态。
     * {@code recordingPath}/{@code recordingSize} 传 null 表示保留原值（COALESCE）。
     */
    void markAbnormalFinished(long meetingId, LocalDateTime endTime, int durationSec, RecordingStatus recordingStatus,
                              Long recordingSize, String recordingPath);

    /** 我主持的 + 我参加的会议（按创建时间倒序）。 */
    List<Meeting> listByUser(long userId);

    /** 状态为 ONGOING 的全部会议（启动兜底扫描）。 */
    List<Meeting> listOngoing();
}
