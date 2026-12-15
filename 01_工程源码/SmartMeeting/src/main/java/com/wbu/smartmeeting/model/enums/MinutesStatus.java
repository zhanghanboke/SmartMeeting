package com.wbu.smartmeeting.model.enums;

/**
 * 会议纪要生成状态（裁决 A10：PENDING / DONE / FAILED；PENDING 期间界面显示“生成中…”）。
 */
public enum MinutesStatus {

    PENDING("生成中"),
    DONE("已完成"),
    FAILED("生成失败");

    private final String label;

    MinutesStatus(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }

    public static MinutesStatus fromString(String text) {
        if (text == null) {
            return null;
        }
        for (MinutesStatus s : values()) {
            if (s.name().equalsIgnoreCase(text.trim())) {
                return s;
            }
        }
        return null;
    }
}
