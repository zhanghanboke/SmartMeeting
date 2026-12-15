package com.wbu.smartmeeting.media;

/**
 * 一个人在某场会议里的"我在发什么"三开关（屏幕/摄像头/麦克风）。
 * 可热改（volatile），CaptureManager 与 MediaClient 共用同一语义。
 */
public final class MediaState {

    private volatile boolean screen;
    private volatile boolean camera;
    private volatile boolean mic;

    public MediaState() {
    }

    public MediaState(boolean screen, boolean camera, boolean mic) {
        this.screen = screen;
        this.camera = camera;
        this.mic = mic;
    }

    public boolean isScreen() {
        return screen;
    }

    public boolean isCamera() {
        return camera;
    }

    public boolean isMic() {
        return mic;
    }

    public void setScreen(boolean v) {
        this.screen = v;
    }

    public void setCamera(boolean v) {
        this.camera = v;
    }

    public void setMic(boolean v) {
        this.mic = v;
    }

    /** 一次更新三个开关（避免分三次读出现半步状态）。 */
    public void set(boolean screen, boolean camera, boolean mic) {
        this.screen = screen;
        this.camera = camera;
        this.mic = mic;
    }

    public MediaState copy() {
        return new MediaState(screen, camera, mic);
    }

    /** 是否有人在发任何一路媒体。 */
    public boolean any() {
        return screen || camera || mic;
    }

    @Override
    public String toString() {
        return "MediaState{screen=" + screen + ", camera=" + camera + ", mic=" + mic + '}';
    }
}
