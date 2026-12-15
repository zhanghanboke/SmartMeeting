package com.wbu.smartmeeting.media.capture;

/**
 * 采集到的一帧数据往哪里送（由 MediaClient 实现）。
 * 用接口而不是直接依赖 MediaClient，方便 CaptureManager 单测与替换。
 */
public interface FrameSink {

    void sendScreenFrame(byte[] jpeg);

    void sendCameraFrame(byte[] jpeg);

    void sendAudioFrame(byte[] pcm);

    /** 采集实际状态发生变化（启动成功/失败回退）时上报，用于广播 MEDIA_STATE。 */
    void publishMediaState(boolean screen, boolean camera, boolean mic);
}
