package com.wbu.smartmeeting.model.enums;

/**
 * 会议事件类型（证据链，落 {@code t_meeting_event.event_type}）。
 *
 * <p>取值与 03_建表契约 §2.6 的列注释完全一致（含 RECOVERED）。
 * 说明：{@code LOGIN_OK / LOGIN_FAIL / RECHARGE_OK} 不属于某场会议，而 {@code t_meeting_event}
 * 的 {@code meeting_id / meeting_no} 均为 NOT NULL，因此这三类只写应用日志、不写该表（见 _待裁决清单）。</p>
 */
public enum EventType {

    /** 创建会议 */
    CREATED,
    /** 参会人加入 */
    JOIN,
    /** 参会人离开 */
    LEAVE,
    /** 主持人开始会议 */
    START,
    /** 主持人结束会议 */
    END,
    /** 开始录制 */
    RECORD_START,
    /** 停止录制 */
    RECORD_STOP,
    /** 录制失败 */
    RECORD_FAILED,
    /** 采集失败（设备不可用） */
    CAPTURE_FAILED,
    /** 采集降级（设备不可用但会议继续） */
    CAPTURE_DEGRADED,
    /** 开始生成纪要 */
    MINUTES_START,
    /** 纪要生成完成 */
    MINUTES_DONE,
    /** 纪要生成失败 */
    MINUTES_FAILED,
    /** 登录成功（仅应用日志） */
    LOGIN_OK,
    /** 登录失败（仅应用日志） */
    LOGIN_FAIL,
    /** 充值成功（仅应用日志） */
    RECHARGE_OK,
    /** 启动兜底：异常中断的会议被自动结束 */
    RECOVERED;

    public static EventType fromString(String text) {
        if (text == null) {
            return null;
        }
        for (EventType t : values()) {
            if (t.name().equalsIgnoreCase(text.trim())) {
                return t;
            }
        }
        return null;
    }
}
