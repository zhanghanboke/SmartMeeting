package com.wbu.smartmeeting.event;

/**
 * 进程内事件：会议状态/成员/录制发生变化，提醒界面刷新（成员列表、状态徽标、我的会议列表）。
 *
 * @param meetingNo 会议号
 * @param action    动作标识，取值见本类常量（{@link #CREATED}、{@link #JOIN}、{@link #LEAVE}、
 *                  {@link #START}、{@link #END}、{@link #RECORDING}、{@link #RECOVERED}）
 */
public record MeetingChangedEvent(String meetingNo, String action) {

    /** 创建会议（t_meeting + 主持人成员）。 */
    public static final String CREATED = "CREATED";
    /** 有人加入会议（含主持人首次进入）。 */
    public static final String JOIN = "JOIN";
    /** 有人离开会议。 */
    public static final String LEAVE = "LEAVE";
    /** 会议开始（SCHEDULED -> ONGOING）。 */
    public static final String START = "START";
    /** 会议结束（ONGOING -> ENDED）。 */
    public static final String END = "END";
    /** 录制状态/文件落盘信息变化。 */
    public static final String RECORDING = "RECORDING";
    /** 启动兜底把异常中断的会议置为 ENDED。 */
    public static final String RECOVERED = "RECOVERED";
}
