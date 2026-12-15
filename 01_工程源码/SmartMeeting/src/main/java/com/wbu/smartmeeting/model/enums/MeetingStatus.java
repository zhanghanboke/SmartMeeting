package com.wbu.smartmeeting.model.enums;

/**
 * 会议状态（裁决 A2：只有 SCHEDULED / ONGOING / ENDED，不实现 CANCELLED）。
 */
public enum MeetingStatus {

    SCHEDULED("待开始"),
    ONGOING("进行中"),
    ENDED("已结束");

    private final String label;

    MeetingStatus(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }

    public static MeetingStatus fromString(String text) {
        if (text == null) {
            return null;
        }
        for (MeetingStatus s : values()) {
            if (s.name().equalsIgnoreCase(text.trim())) {
                return s;
            }
        }
        return null;
    }
}
