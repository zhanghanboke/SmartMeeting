package com.wbu.smartmeeting.media.client;

import java.util.List;

/**
 * 媒体子系统 → UI 的观察者接口（全部默认空实现，UI 只重写关心的回调）。
 *
 * <p><b>回调线程提醒</b>：这些回调来自信令读线程 / UDP 收包线程 / 采集读线程，
 * 不是 JavaFX 应用线程。UI 实现里请用 {@code Platform.runLater(...)} 切回 UI 线程再动控件。</p>
 */
public interface MediaListener {

    /** 收到一帧远端视频（屏幕或摄像头）。senderId 为发送者 memberId。 */
    default void onVideoFrame(VideoFrame frame) {
    }

    /** 收到一帧远端音频（已同时送进 AudioPlayer，仅做 UI 指示用）。 */
    default void onAudioFrame(AudioFrame frame) {
    }

    /** 成员列表变化（有人加入/离开/媒体开关变化）。列表是快照，可直接遍历。 */
    default void onMembers(List<MemberView> members) {
    }

    /** 会议状态变化。status ∈ {"SCHEDULED","ONGOING","ENDED"}。 */
    default void onMeetingState(String meetingNo, String status) {
    }

    /** 某个成员的媒体开关变化（冗余于 onMembers，方便只更新一行）。 */
    default void onMediaStateChanged(int memberId, boolean screen, boolean camera, boolean mic) {
    }

    /** 信令层错误（连接断开 / 服务端 ERROR 且不属于某次请求 / 解析失败）。code 见 MediaException.code()。 */
    default void onSignalError(String code, String message) {
    }
}
