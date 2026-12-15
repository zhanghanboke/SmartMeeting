package com.wbu.smartmeeting.util;

import com.wbu.smartmeeting.model.dto.RegisterRequest;
import com.wbu.smartmeeting.model.enums.MemberType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Validator 单元测试：固定提示文案必须与 01_需求规格与场景定义.md §3.1 / §3.4 一字不差。
 */
class ValidatorTest {

    private static RegisterRequest reg(String name, String pwd, String confirm, String contact) {
        return new RegisterRequest(name, pwd, confirm, contact);
    }

    @Test
    @DisplayName("register：合法入参通过")
    void registerOk() {
        assertDoesNotThrow(() -> Validator.validateRegister(reg("zhanghan01", "Demo1234", "Demo1234", "13500000001")));
        assertDoesNotThrow(() -> Validator.validateRegister(reg("a_b_c", "Abcd1234", "Abcd1234", "19912345678")));
    }

    @Test
    @DisplayName("register：空字段 -> 请填写完整的注册信息")
    void registerEmpty() {
        BusinessException e = assertThrows(BusinessException.class,
                () -> Validator.validateRegister(reg("", "Demo1234", "Demo1234", "13500000001")));
        assertEquals("请填写完整的注册信息", e.getMessage());
        assertEquals(ErrorCode.INVALID_PARAM, e.getErrorCode());

        assertEquals("请填写完整的注册信息", assertThrows(BusinessException.class,
                () -> Validator.validateRegister(reg("zhanghan01", "", "", "13500000001"))).getMessage());
        assertEquals("请填写完整的注册信息", assertThrows(BusinessException.class,
                () -> Validator.validateRegister(reg("zhanghan01", "Demo1234", "Demo1234", "  "))).getMessage());
        assertEquals("请填写完整的注册信息", assertThrows(BusinessException.class,
                () -> Validator.validateRegister(null)).getMessage());
    }

    @Test
    @DisplayName("register：会员名称格式（3 位 / 纯数字 / 中文 / 20 位以上）")
    void registerNameFormat() {
        String expected = "会员名称为 4~20 位，需以字母开头，仅含字母、数字、下划线";
        for (String bad : new String[]{"abc", "1234abcd", "张涵1234", "a b c d", "a12345678901234567890", "_abcd"}) {
            BusinessException e = assertThrows(BusinessException.class,
                    () -> Validator.validateRegister(reg(bad, "Demo1234", "Demo1234", "13500000001")), "应拒绝：" + bad);
            assertEquals(expected, e.getMessage(), "名称='" + bad + "' 的提示文案不符");
        }
        assertTrue(Validator.isMemberName("a1234567890123456789")); // 20 位
        assertFalse(Validator.isMemberName("a12345678901234567890")); // 21 位
    }

    @Test
    @DisplayName("register：密码格式（6 位 / 纯字母 / 纯数字 / 含空格 / 21 位）")
    void registerPasswordFormat() {
        String expected = "密码为 8~20 位，需同时包含字母和数字";
        for (String bad : new String[]{"Ab1234", "abcdefgh", "12345678", "abcd 1234", "a12345678901234567890"}) {
            BusinessException e = assertThrows(BusinessException.class,
                    () -> Validator.validateRegister(reg("zhanghan01", bad, bad, "13500000001")), "应拒绝：" + bad);
            assertEquals(expected, e.getMessage(), "密码='" + bad + "' 的提示文案不符");
        }
        assertTrue(Validator.isPassword("Abcd1234"));
        assertTrue(Validator.isPassword("a1234567890123456789"));
        assertFalse(Validator.isPassword("Abcd123"));
        assertFalse(Validator.isPassword("abcdefgh"));
    }

    @Test
    @DisplayName("register：手机号格式 -> 请输入正确的 11 位手机号")
    void registerContactFormat() {
        String expected = "请输入正确的 11 位手机号";
        for (String bad : new String[]{"1350000000", "135000000012", "12500000001", "1350000000a"}) {
            BusinessException e = assertThrows(BusinessException.class,
                    () -> Validator.validateRegister(reg("zhanghan01", "Demo1234", "Demo1234", bad)), "应拒绝：" + bad);
            assertEquals(expected, e.getMessage());
        }
        assertTrue(Validator.isContact("13500000001"));
        assertTrue(Validator.isContact("19912345678"));
    }

    @Test
    @DisplayName("register：两次密码不一致 -> 两次输入的密码不一致")
    void registerPasswordMismatch() {
        BusinessException e = assertThrows(BusinessException.class,
                () -> Validator.validateRegister(reg("zhanghan01", "Demo1234", "Demo1235", "13500000001")));
        assertEquals("两次输入的密码不一致", e.getMessage());
    }

    @Test
    @DisplayName("register：顺序为 非空 -> 格式 -> 两次一致（格式错时不报不一致）")
    void registerOrder() {
        // 名称格式错 + 密码两次不一致 -> 先报名称格式
        BusinessException e = assertThrows(BusinessException.class,
                () -> Validator.validateRegister(reg("abc", "Demo1234", "Demo12345", "13500000001")));
        assertEquals("会员名称为 4~20 位，需以字母开头，仅含字母、数字、下划线", e.getMessage());
    }

    @Test
    @DisplayName("validateLogin：空值 -> 请输入会员名称和密码")
    void loginEmpty() {
        assertEquals("请输入会员名称和密码",
                assertThrows(BusinessException.class, () -> Validator.validateLogin("", "x")).getMessage());
        assertEquals("请输入会员名称和密码",
                assertThrows(BusinessException.class, () -> Validator.validateLogin("demo01", "")).getMessage());
        assertDoesNotThrow(() -> Validator.validateLogin("demo01", "Demo1234"));
    }

    @Test
    @DisplayName("validateTitle：去空格后 1~50 字符")
    void titleValid() {
        assertEquals("期末答辩准备会", Validator.validateTitle("  期末答辩准备会  "));
        assertEquals("请填写 1~50 个字符的会议主题",
                assertThrows(BusinessException.class, () -> Validator.validateTitle("   ")).getMessage());
        assertEquals("请填写 1~50 个字符的会议主题",
                assertThrows(BusinessException.class, () -> Validator.validateTitle("会".repeat(51))).getMessage());
        assertDoesNotThrow(() -> Validator.validateTitle("会".repeat(50)));
    }

    @Test
    @DisplayName("validateMeetingNo：格式不符 -> 请输入 9 位数字会议号")
    void meetingNoValid() {
        assertEquals("请输入 9 位数字会议号",
                assertThrows(BusinessException.class, () -> Validator.validateMeetingNo("1234")).getMessage());
        assertEquals("请输入 9 位数字会议号",
                assertThrows(BusinessException.class, () -> Validator.validateMeetingNo("012345678")).getMessage());
        assertDoesNotThrow(() -> Validator.validateMeetingNo("482930175"));
    }

    @Test
    @DisplayName("validateRecharge：套餐/支付方式校验")
    void rechargeValid() {
        assertEquals("请选择充值套餐",
                assertThrows(BusinessException.class, () -> Validator.validateRecharge(null, "ALIPAY_SIM")).getMessage());
        assertEquals("请选择支付方式（支付宝模拟 / 微信模拟）",
                assertThrows(BusinessException.class, () -> Validator.validateRecharge(MemberType.MONTH, "MOCK")).getMessage());
        assertDoesNotThrow(() -> Validator.validateRecharge(MemberType.MONTH, "ALIPAY_SIM"));
        assertDoesNotThrow(() -> Validator.validateRecharge(MemberType.YEAR, "WECHAT_SIM"));
    }

    @Test
    @DisplayName("套餐常量：30/90/120 天，30.00/68.00/198.00 元")
    void memberTypeConstants() {
        assertEquals(30, MemberType.MONTH.getDays());
        assertEquals(90, MemberType.QUARTER.getDays());
        assertEquals(120, MemberType.YEAR.getDays());
        assertEquals("30.00", MemberType.MONTH.getAmount().toPlainString());
        assertEquals("68.00", MemberType.QUARTER.getAmount().toPlainString());
        assertEquals("198.00", MemberType.YEAR.getAmount().toPlainString());
        assertEquals("月会员", MemberType.MONTH.getLabel());
        assertEquals("季度会员", MemberType.QUARTER.getLabel());
        assertEquals("年会员", MemberType.YEAR.getLabel());
    }
}
