package com.wbu.smartmeeting.media.capture;

import com.wbu.smartmeeting.media.record.FfmpegCommandBuilder;

import java.util.List;

/** 摄像头采集（dshow 视频 → mjpeg → stdout）。 */
public class CameraCapture extends AbstractFfmpegCapture {

    private final int width;
    private final JpegFrameParser parser = new JpegFrameParser();

    public CameraCapture(String deviceName, int width) {
        super(deviceName);
        this.width = width;
    }

    @Override
    protected List<String> buildCommand() {
        return FfmpegCommandBuilder.cameraCapture(getDeviceName(), width);
    }

    @Override
    protected void parseStdout(byte[] buf, int len) {
        for (byte[] jpeg : parser.feed(buf, len)) {
            listener().onJpegFrame(jpeg);
        }
    }
}
