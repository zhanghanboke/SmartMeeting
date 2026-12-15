package com.wbu.smartmeeting.media.capture;

import com.wbu.smartmeeting.media.record.FfmpegCommandBuilder;

import java.util.List;

/** 麦克风采集（dshow 音频 → s16le 16k 单声道 → stdout → 640B PCM 帧）。 */
public class MicCapture extends AbstractFfmpegCapture {

    private final PcmFrameSlicer slicer = new PcmFrameSlicer();

    public MicCapture(String deviceName) {
        super(deviceName);
    }

    @Override
    protected List<String> buildCommand() {
        return FfmpegCommandBuilder.micCapture(getDeviceName());
    }

    @Override
    protected void parseStdout(byte[] buf, int len) {
        for (byte[] pcm : slicer.feed(buf, len)) {
            listener().onPcmFrame(pcm);
        }
    }
}
