package com.wbu.smartmeeting.model.enums;

/**
 * 会议成员角色。
 */
public enum MeetingRole {

    HOST("主持人"),
    PARTICIPANT("参会人");

    private final String label;

    MeetingRole(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }

    public static MeetingRole fromString(String text) {
        if (text == null) {
            return null;
        }
        for (MeetingRole r : values()) {
            if (r.name().equalsIgnoreCase(text.trim())) {
                return r;
            }
        }
        return null;
    }
}
