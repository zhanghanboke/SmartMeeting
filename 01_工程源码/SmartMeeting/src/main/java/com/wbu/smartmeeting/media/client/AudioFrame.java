package com.wbu.smartmeeting.media.client;

/** 收到的一帧音频（640B = 20ms @16kHz/16bit/mono 小端 PCM）。 */
public record AudioFrame(int senderId, byte[] pcm, long ts) {
}
