package com.wbu.smartmeeting.event;

/**
 * 进程内事件：某场会议的纪要已生成完成（status=DONE）。
 *
 * <p>订阅方：纪要查询页 / 纪要详情页 / 会议室页 —— 收到后刷新列表并 Toast「《会议主题》纪要已生成」。</p>
 *
 * @param meetingNo 会议号（9 位数字）
 */
public record MinutesReadyEvent(String meetingNo) {
}
