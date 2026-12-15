package com.wbu.smartmeeting.media.capture;

/**
 * 一路媒体采集的抽象契约（屏幕 / 摄像头 / 麦克风三个实现，多态点之一）。
 */
public interface MediaCapture {

    /** 启动采集（非阻塞，起进程后立即返回）。 */
    void start();

    /** 停止采集并回收进程（幂等）。 */
    void stop();

    boolean isRunning();

    /** 设备名（屏幕为 "desktop"）。 */
    String getDeviceName();

    void setListener(MediaCaptureListener listener);
}
