package com.wbu.smartmeeting.model.enums;

/**
 * 会议录制状态。
 */
public enum RecordingStatus {

    NONE("未录制"),
    RECORDING("录制中"),
    SAVED("已保存"),
    FAILED("录制失败");

    private final String label;

    RecordingStatus(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }

    public static RecordingStatus fromString(String text) {
        if (text == null) {
            return null;
        }
        for (RecordingStatus s : values()) {
            if (s.name().equalsIgnoreCase(text.trim())) {
                return s;
            }
        }
        return null;
    }
}
