package com.wbu.smartmeeting.util;

import com.wbu.smartmeeting.model.TranscribeResult;
import com.wbu.smartmeeting.model.TranscriptionSegment;
import com.wbu.smartmeeting.model.User;
import com.wbu.smartmeeting.model.enums.UserType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * JsonUtil 单元测试：record / 枚举 / LocalDateTime 往返，以及敏感字段不序列化。
 */
class JsonUtilTest {

    @Test
    @DisplayName("record + 枚举 + LocalDateTime 往返")
    void roundTripTranscribeResult() {
        TranscribeResult src = new TranscribeResult("你好", 1234L, "small",
                List.of(new TranscriptionSegment(0L, 3000L, "你好")));
        String json = JsonUtil.toJson(src);
        assertTrue(json.contains("\"text\":\"你好\""));
        assertTrue(json.contains("\"startMs\":0"));
        TranscribeResult back = JsonUtil.fromJson(json, TranscribeResult.class);
        assertEquals(src.text(), back.text());
        assertEquals(src.elapsedMs(), back.elapsedMs());
        assertEquals(src.model(), back.model());
        assertEquals(1, back.segments().size());
        assertEquals(3000L, back.segments().get(0).endMs());
    }

    @Test
    @DisplayName("LocalDateTime 输出为 yyyy-MM-dd HH:mm:ss 并可解析回来")
    void dateTimeFormat() {
        User u = new User();
        u.setId(1L);
        u.setMemberName("demo01");
        u.setUserType(UserType.VIP);
        u.setCreateTime(LocalDateTime.of(2026, 12, 18, 19, 30, 12));
        String json = JsonUtil.toJson(u);
        assertTrue(json.contains("\"createTime\":\"2026-12-18 19:30:12\""), json);
        assertTrue(json.contains("\"userType\":\"VIP\""), "枚举按名输出：" + json);

        User back = JsonUtil.fromJson(json, User.class);
        assertEquals(LocalDateTime.of(2026, 12, 18, 19, 30, 12), back.getCreateTime());
        assertEquals(UserType.VIP, back.getUserType());
    }

    @Test
    @DisplayName("passwordHash / salt 不参与 JSON 输出（防泄露）")
    void secretsNotSerialized() {
        User u = new User();
        u.setMemberName("demo01");
        u.setPasswordHash("d77a4157cb3b1c497d0d12d4c958e9b4178e41c93a59abaa13d783cb53fb9814");
        u.setSalt("a3f1c9e2b7d44506a8c2e1f0b9d34761");
        String json = JsonUtil.toJson(u);
        assertFalse(json.contains("passwordHash"), json);
        assertFalse(json.contains("salt"), json);
        assertFalse(json.contains("d77a4157"), json);
    }

    @Test
    @DisplayName("未知字段忽略；非法 JSON 抛 BusinessException(INVALID_PARAM)；OrNull 返回 null")
    void lenientParsing() {
        User u = JsonUtil.fromJson("{\"memberName\":\"demo01\",\"未知字段\":123}", User.class);
        assertEquals("demo01", u.getMemberName());
        assertTrue(JsonUtil.fromJsonOrNull("{不是JSON", User.class) == null);
        BusinessException e = org.junit.jupiter.api.Assertions.assertThrows(BusinessException.class,
                () -> JsonUtil.fromJson("{不是JSON", User.class));
        assertEquals(ErrorCode.INVALID_PARAM, e.getErrorCode());
    }

    @Test
    @DisplayName("toPretty 输出带换行缩进")
    void pretty() {
        String pretty = JsonUtil.toPretty(new TranscribeResult("你好", 1L, "mock", List.of()));
        assertTrue(pretty.contains("\n"), pretty);
        assertTrue(pretty.contains("\"text\" : \"你好\""), pretty);
    }
}
