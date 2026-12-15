package com.wbu.smartmeeting.media.capture;

import com.wbu.smartmeeting.media.record.FfmpegCommandBuilder;

import java.util.List;

/** 屏幕采集（gdigrab → mjpeg → stdout）。 */
public class ScreenCapture extends AbstractFfmpegCapture {

    private final int fps;
    private final int width;
    private final JpegFrameParser parser = new JpegFrameParser();

    public ScreenCapture(int fps, int width) {
        super("desktop");
        this.fps = fps;
        this.width = width;
    }

    @Override
    protected List<String> buildCommand() {
        return FfmpegCommandBuilder.screenCapture(fps, width);
    }

    @Override
    protected void parseStdout(byte[] buf, int len) {
        for (byte[] jpeg : parser.feed(buf, len)) {
            listener().onJpegFrame(jpeg);
        }
    }
}
