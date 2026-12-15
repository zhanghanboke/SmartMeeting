package com.wbu.smartmeeting.media.client;

/** 收到的一帧视频（MJPEG 完整 JPEG 帧，自描述，可直接 ImageView 显示）。 */
public record VideoFrame(int senderId, byte mediaType, byte[] jpeg, long ts) {

    public boolean isScreen() {
        return mediaType == com.wbu.smartmeeting.media.protocol.MediaType.SCREEN.code();
    }

    public boolean isCamera() {
        return mediaType == com.wbu.smartmeeting.media.protocol.MediaType.CAMERA.code();
    }
}
