package com.wbu.smartmeeting.util;

import java.security.SecureRandom;
import java.time.LocalDateTime;

/**
 * 业务编号生成器（00b 裁决 A1 / A6）。
 *
 * <ul>
 *   <li>会议号：9 位纯数字，正则 {@code ^[1-9]\d{8}$}（100000000~999999999），库级唯一由 Service 查重重试</li>
 *   <li>订单号：{@code SM} + yyyyMMddHHmmss + 4 位随机数字，共 20 位，如 {@code SM202612161425300317}</li>
 * </ul>
 */
public final class IdGenerator {

    /** 会议号正则。 */
    public static final String MEETING_NO_REGEX = "^[1-9]\\d{8}$";

    /** 订单号正则（SM + 14 位时间 + 4 位随机数字 = 20 位）。 */
    public static final String ORDER_NO_REGEX = "^SM\\d{18}$";

    private static final int MEETING_NO_MIN = 100_000_000;
    private static final int MEETING_NO_BOUND = 900_000_000; // 100000000 ~ 999999999

    private static final SecureRandom RANDOM = new SecureRandom();

    private IdGenerator() {
    }

    /** 随机 9 位会议号（首位非 0）。 */
    public static String meetingNo() {
        return String.valueOf(MEETING_NO_MIN + RANDOM.nextInt(MEETING_NO_BOUND));
    }

    /** 用当前时间生成订单号。 */
    public static String orderNo() {
        return orderNo(LocalDateTime.now());
    }

    /** 用指定时间生成订单号（测试可注入时间）。 */
    public static String orderNo(LocalDateTime time) {
        LocalDateTime t = time == null ? LocalDateTime.now() : time;
        return "SM" + DateUtil.COMPACT_TIME.format(t) + String.format("%04d", RANDOM.nextInt(10_000));
    }

    /** 是否合法会议号（9 位纯数字、首位非 0）。 */
    public static boolean isMeetingNo(String meetingNo) {
        return meetingNo != null && meetingNo.matches(MEETING_NO_REGEX);
    }

    /** 是否合法订单号（SM + 18 位数字）。 */
    public static boolean isOrderNo(String orderNo) {
        return orderNo != null && orderNo.matches(ORDER_NO_REGEX);
    }
}
