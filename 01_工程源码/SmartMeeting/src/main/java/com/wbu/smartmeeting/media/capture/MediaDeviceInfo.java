package com.wbu.smartmeeting.media.capture;

import java.util.List;

/**
 * 设备探测结果（dshow 视频/音频设备名，来自 ffmpeg -list_devices，或 config 覆盖）。
 *
 * @param cameraName    选定的摄像头设备名；不可用为 null
 * @param micName       选定的麦克风设备名；不可用为 null
 * @param cameraUsable  是否可用（有名字即认为可用；真正能不能出画面由采集失败回调发现）
 * @param micUsable     同上
 * @param cameraNames   探测到（或被配置覆盖）的全部摄像头候选
 * @param micNames      全部麦克风候选
 */
public record MediaDeviceInfo(String cameraName, String micName, boolean cameraUsable, boolean micUsable,
                              List<String> cameraNames, List<String> micNames) {

    public static MediaDeviceInfo empty() {
        return new MediaDeviceInfo(null, null, false, false, List.of(), List.of());
    }
}
