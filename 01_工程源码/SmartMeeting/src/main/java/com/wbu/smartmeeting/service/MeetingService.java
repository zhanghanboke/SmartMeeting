package com.wbu.smartmeeting.service;

import com.wbu.smartmeeting.model.Meeting;
import com.wbu.smartmeeting.model.MeetingMember;
import com.wbu.smartmeeting.model.dto.CreateMeetingRequest;
import com.wbu.smartmeeting.model.enums.RecordingStatus;

import java.util.List;

/**
 * 会议服务（会议模块：创建 / 加入 / 开始 / 结束 / 离开 / 成员 / 录制落盘 / 启动兜底）。
 *
 * <p>状态机：{@code SCHEDULED -> ONGOING -> ENDED}；实际起止时间与时长由本服务写库，媒体层只负责采集与录制。</p>
 */
public interface MeetingService {

    /** 创建会议（仅有效会员；否则 {@code MEMBER_REQUIRED}）。 */
    Meeting createMeeting(String title, long hostUserId);

    /** 创建会议（DTO 版，等价于 {@code createMeeting(req.title(), hostUserId)}）。 */
    Meeting createMeeting(CreateMeetingRequest request, long hostUserId);

    /**
     * 按会议号加入：格式不对 {@code INVALID_PARAM("请输入 9 位数字会议号")}；不存在 {@code MEETING_NOT_FOUND}；
     * 已结束 {@code MEETING_STATE_INVALID("该会议已结束，无法加入")}；同账号重复加入幂等（只清 leave_time）。
     */
    Meeting joinByNo(String meetingNo, long userId);

    /** 主持人开始会议：仅 host（{@code FORBIDDEN}）+ 状态机（仅 SCHEDULED）+ 写 actual_start_time。 */
    Meeting start(String meetingNo, long operatorId);

    /** 主持人结束会议：仅 host + 状态机（仅 ONGOING）+ 写 actual_end_time 与 duration_sec。 */
    Meeting end(String meetingNo, long operatorId);

    /** 离开会议（写 leave_time）；返回会议当前状态。 */
    Meeting leave(String meetingNo, long userId);

    /** 参会人列表（联表带 member_name / user_type，主持人置顶）。 */
    List<MeetingMember> listMembers(String meetingNo);

    /** 按会议号查（不存在抛 MEETING_NOT_FOUND）。 */
    Meeting findByNo(String meetingNo);

    /** 按主键查（不存在抛 MEETING_NOT_FOUND）。 */
    Meeting findById(long meetingId);

    /** 我主持的 + 我参加的会议（按创建时间倒序）。 */
    List<Meeting> listByUser(long userId);

    /**
     * 启动补生成用：已结束（ENDED）、录制有效（SAVED）且 {@code t_minutes} 中<b>没有</b>该 meeting_no 记录的会议号，
     * 按 id 升序。已有 FAILED/DONE 纪要行的会议不返回（FAILED 走 {@code MinutesService.retry}）。
     */
    List<String> listEndedSavedWithoutMinutes();

    /**
     * 录制落盘回写（由 RecordingService 调用）：写 recording_path / recording_size / recording_status / duration_sec。
     * 传 null / 负数表示“本次不修改该列”。
     */
    void markRecording(String meetingNo, RecordingStatus status, String relPath, long sizeBytes, int durationSec);

    /**
     * 启动兜底（裁决 A15）：把遗留的 ONGOING 会议置 ENDED + abnormal_flag=1 + actual_end_time=启动时刻；
     * 录制文件存在且 > 50KB 则 recording_status=SAVED 并补 size/duration，否则 FAILED；记 RECOVERED 事件。
     *
     * @return 处理的会议场数（供启动提示「检测到 N 场会议异常中断…」）
     */
    int recoverAbnormalMeetings();

    /** 断言某用户是该会议主持人，否则 {@code FORBIDDEN("仅会议主持人可执行该操作")}。 */
    void assertHost(String meetingNo, long userId);
}
