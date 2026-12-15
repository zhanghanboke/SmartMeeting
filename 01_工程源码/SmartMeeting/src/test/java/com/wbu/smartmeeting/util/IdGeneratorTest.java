package com.wbu.smartmeeting.util;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * IdGenerator 单元测试（裁决 A1 会议号 9 位纯数字；A6 订单号 SM+yyyyMMddHHmmss+4 位随机）。
 */
class IdGeneratorTest {

    @Test
    @DisplayName("meetingNo：9 位、首位非 0、满足 ^[1-9]\\d{8}$")
    void meetingNoFormat() {
        for (int i = 0; i < 200; i++) {
            String no = IdGenerator.meetingNo();
            assertEquals(9, no.length(), "会议号长度必须为 9：" + no);
            assertTrue(no.matches("^[1-9]\\d{8}$"), "会议号格式不符：" + no);
            assertTrue(IdGenerator.isMeetingNo(no));
            assertTrue(Validator.isMeetingNo(no));
        }
    }

    @Test
    @DisplayName("meetingNo：1000 次生成无重复（随机性冒烟）")
    void meetingNoNoCollisionInSample() {
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < 1000; i++) {
            assertTrue(seen.add(IdGenerator.meetingNo()), "出现了重复会议号（1000 次内不应重复）");
        }
    }

    @Test
    @DisplayName("meetingNo：非法格式判定")
    void meetingNoInvalid() {
        assertFalse(IdGenerator.isMeetingNo(null));
        assertFalse(IdGenerator.isMeetingNo(""));
        assertFalse(IdGenerator.isMeetingNo("12345678"));     // 8 位
        assertFalse(IdGenerator.isMeetingNo("012345678"));    // 首位 0
        assertFalse(IdGenerator.isMeetingNo("12345678a"));    // 含字母
        assertFalse(IdGenerator.isMeetingNo("1234567890"));   // 10 位
    }

    @Test
    @DisplayName("orderNo：SM + 18 位数字 = 20 位，时间片段与入参一致")
    void orderNoFormat() {
        LocalDateTime time = LocalDateTime.of(2026, 12, 16, 14, 25, 30);
        for (int i = 0; i < 100; i++) {
            String orderNo = IdGenerator.orderNo(time);
            assertEquals(20, orderNo.length(), "订单号长度必须为 20：" + orderNo);
            assertTrue(orderNo.matches("^SM\\d{18}$"), "订单号格式不符：" + orderNo);
            assertTrue(orderNo.startsWith("SM20261216142530"), "时间片段不符：" + orderNo);
            assertTrue(IdGenerator.isOrderNo(orderNo));
        }
    }

    @Test
    @DisplayName("orderNo()：默认用当前时间")
    void orderNoNow() {
        String orderNo = IdGenerator.orderNo();
        assertEquals(20, orderNo.length());
        assertTrue(orderNo.startsWith("SM"));
        assertTrue(orderNo.matches("^SM\\d{18}$"));
        assertFalse(IdGenerator.isOrderNo("SM123"));
    }
}
