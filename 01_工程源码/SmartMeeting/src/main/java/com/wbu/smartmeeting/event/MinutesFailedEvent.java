package com.wbu.smartmeeting.event;

/**
 * 进程内事件：某场会议的纪要生成失败（status=FAILED）。
 *
 * <p>订阅方：详情页显示红色「纪要生成失败：{errorMsg}，可点击 [重新生成纪要] 重试」。</p>
 *
 * @param meetingNo 会议号
 * @param errorMsg  失败原因（已按 01 §3.5 归类为可直接展示的中文）
 */
public record MinutesFailedEvent(String meetingNo, String errorMsg) {
}
