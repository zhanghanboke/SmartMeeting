package com.wbu.smartmeeting.model.enums;

import java.math.BigDecimal;

/**
 * 会员套餐（00b 裁决 A6 / 03_建表契约 §2.2）。
 *
 * <p>天数照原文：月 30 天 / 季度 90 天 / <b>年 120 天</b>（原文如此，不是 365 天）；
 * 价格：30.00 / 68.00 / 198.00。</p>
 */
public enum MemberType {

    MONTH("月会员", 30, new BigDecimal("30.00")),
    QUARTER("季度会员", 90, new BigDecimal("68.00")),
    YEAR("年会员", 120, new BigDecimal("198.00"));

    private final String label;
    private final int days;
    private final BigDecimal amount;

    MemberType(String label, int days, BigDecimal amount) {
        this.label = label;
        this.days = days;
        this.amount = amount;
    }

    /** 中文套餐名（月会员 / 季度会员 / 年会员）。 */
    public String getLabel() {
        return label;
    }

    /** 套餐天数：30 / 90 / 120。 */
    public int getDays() {
        return days;
    }

    /** 应付金额（元，两位小数）。 */
    public BigDecimal getAmount() {
        return amount;
    }

    /** 宽松解析（找不到返回 null）。 */
    public static MemberType fromString(String text) {
        if (text == null) {
            return null;
        }
        for (MemberType t : values()) {
            if (t.name().equalsIgnoreCase(text.trim())) {
                return t;
            }
        }
        return null;
    }
}
