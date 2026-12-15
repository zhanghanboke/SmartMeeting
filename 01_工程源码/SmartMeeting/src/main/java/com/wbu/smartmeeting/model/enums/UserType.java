package com.wbu.smartmeeting.model.enums;

/**
 * 用户类型（数据库存字符串，裁决 A4）。
 */
public enum UserType {

    /** 普通用户：可加入会议，创建会议需开通会员 */
    NORMAL("普通用户"),
    /** 会员用户：有效期内可创建会议 */
    VIP("会员用户");

    private final String label;

    UserType(String label) {
        this.label = label;
    }

    /** 中文显示名（界面用）。 */
    public String getLabel() {
        return label;
    }

    /** 宽松解析（找不到返回 null）。 */
    public static UserType fromString(String text) {
        if (text == null) {
            return null;
        }
        for (UserType t : values()) {
            if (t.name().equalsIgnoreCase(text.trim())) {
                return t;
            }
        }
        return null;
    }
}
