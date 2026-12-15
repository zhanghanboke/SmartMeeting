package com.wbu.smartmeeting.media.capture;

/** 采集事件回调（观察者）。全部带默认空实现，UI/控制器用匿名类只重写关心的那个即可。 */
public interface MediaCaptureListener {

    /** 一帧完整 JPEG（屏幕或摄像头）。 */
    default void onJpegFrame(byte[] jpeg) {
    }

    /** 一帧 640B PCM（20ms）。 */
    default void onPcmFrame(byte[] pcm) {
    }

    /** 设备不可用 / 被占用 / 进程异常退出。message 是可展示的中文原因。 */
    default void onCaptureFailed(String deviceName, String message) {
    }

    /** 正常停止（主动 stop 或进程退出）。 */
    default void onCaptureStopped(String deviceName) {
    }
}
