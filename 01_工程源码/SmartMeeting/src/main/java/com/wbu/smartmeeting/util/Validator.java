package com.wbu.smartmeeting.util;

import com.wbu.smartmeeting.model.dto.RegisterRequest;
import com.wbu.smartmeeting.model.enums.MemberType;

/**
 * 参数校验器（文案严格照 01_需求规格与场景定义.md §3.1 / §3.4 的固定提示文案）。
 *
 * <p>校验失败一律抛 {@code BusinessException(INVALID_PARAM, 中文提示)}，提示可直接展示。</p>
 */
public final class Validator {

    /** 会员名称：字母开头，4~20 位，仅字母/数字/下划线（同时是登录账号）。 */
    public static final String MEMBER_NAME_REGEX = "^[A-Za-z][A-Za-z0-9_]{3,19}$";

    /** 密码：8~20 位，至少 1 个字母 + 1 个数字，不含空格。 */
    public static final String PASSWORD_REGEX = "^(?=.*[A-Za-z])(?=.*\\d)\\S{8,20}$";

    /** 联系方式：11 位手机号。 */
    public static final String CONTACT_REGEX = "^1[3-9]\\d{9}$";

    /** 会议号：9 位纯数字、首位非 0。 */
    public static final String MEETING_NO_REGEX = IdGenerator.MEETING_NO_REGEX;

    /** 会议主题最大长度。 */
    public static final int TITLE_MAX_LENGTH = 50;

    /** 查询关键字最大长度（字符）。 */
    public static final int KEYWORD_MAX_LENGTH = 30;

    /** 查询关键字最多词数。 */
    public static final int KEYWORD_MAX_WORDS = 5;

    public static final String MSG_REGISTER_EMPTY = "请填写完整的注册信息";
    public static final String MSG_MEMBER_NAME_FORMAT = "会员名称为 4~20 位，需以字母开头，仅含字母、数字、下划线";
    public static final String MSG_MEMBER_NAME_DUPLICATE = "该会员名称已被注册，请更换";
    public static final String MSG_PASSWORD_FORMAT = "密码为 8~20 位，需同时包含字母和数字";
    public static final String MSG_PASSWORD_NOT_MATCH = "两次输入的密码不一致";
    public static final String MSG_CONTACT_FORMAT = "请输入正确的 11 位手机号";
    public static final String MSG_LOGIN_EMPTY = "请输入会员名称和密码";
    public static final String MSG_TITLE = "请填写 1~50 个字符的会议主题";
    public static final String MSG_MEETING_NO_FORMAT = "请输入 9 位数字会议号";
    public static final String MSG_MEMBER_TYPE_EMPTY = "请选择充值套餐";
    public static final String MSG_PAY_METHOD_INVALID = "请选择支付方式（支付宝模拟 / 微信模拟）";

    private Validator() {
    }

    // ------------------------------------------------------------------ 注册

    /**
     * 注册校验，顺序固定：非空 -> 格式（名称/密码/手机号）-> 两次密码一致。
     * 会员名称查重在 Service 里做（需要查库）。
     */
    public static void validateRegister(RegisterRequest req) {
        if (req == null) {
            throw invalid(MSG_REGISTER_EMPTY);
        }
        String memberName = trim(req.memberName());
        String password = req.password() == null ? "" : req.password();
        String confirm = req.confirmPassword() == null ? "" : req.confirmPassword();
        String contact = trim(req.contact());

        if (memberName.isEmpty() || password.isEmpty() || confirm.isEmpty() || contact.isEmpty()) {
            throw invalid(MSG_REGISTER_EMPTY);
        }
        if (!isMemberName(memberName)) {
            throw invalid(MSG_MEMBER_NAME_FORMAT);
        }
        if (!isPassword(password)) {
            throw invalid(MSG_PASSWORD_FORMAT);
        }
        if (!isContact(contact)) {
            throw invalid(MSG_CONTACT_FORMAT);
        }
        if (!password.equals(confirm)) {
            throw invalid(MSG_PASSWORD_NOT_MATCH);
        }
    }

    /** 登录入参非空校验。 */
    public static void validateLogin(String memberName, String password) {
        if (trim(memberName).isEmpty() || password == null || password.isEmpty()) {
            throw invalid(MSG_LOGIN_EMPTY);
        }
    }

    // ------------------------------------------------------------------ 充值

    /** 充值入参校验：套餐非空 + 支付方式只能是 ALIPAY_SIM / WECHAT_SIM。 */
    public static void validateRecharge(MemberType type, String payMethod) {
        if (type == null) {
            throw invalid(MSG_MEMBER_TYPE_EMPTY);
        }
        if (!isValidPayMethod(payMethod)) {
            throw invalid(MSG_PAY_METHOD_INVALID);
        }
    }

    public static boolean isValidPayMethod(String payMethod) {
        return "ALIPAY_SIM".equals(payMethod) || "WECHAT_SIM".equals(payMethod);
    }

    // ------------------------------------------------------------------ 会议

    /** 会议主题校验：去首尾空格后 1~50 字符，返回去空格后的标题。 */
    public static String validateTitle(String title) {
        String t = trim(title);
        if (t.isEmpty() || t.length() > TITLE_MAX_LENGTH) {
            throw invalid(MSG_TITLE);
        }
        return t;
    }

    /** 会议号格式校验（不查库）。 */
    public static void validateMeetingNo(String meetingNo) {
        if (!isMeetingNo(trim(meetingNo))) {
            throw invalid(MSG_MEETING_NO_FORMAT);
        }
    }

    // ------------------------------------------------------------------ 纯函数判定

    public static boolean isMemberName(String memberName) {
        return memberName != null && memberName.matches(MEMBER_NAME_REGEX);
    }

    public static boolean isPassword(String password) {
        return password != null && password.matches(PASSWORD_REGEX);
    }

    public static boolean isContact(String contact) {
        return contact != null && contact.matches(CONTACT_REGEX);
    }

    public static boolean isMeetingNo(String meetingNo) {
        return meetingNo != null && meetingNo.matches(MEETING_NO_REGEX);
    }

    /** null 安全 trim。 */
    public static String trim(String s) {
        return s == null ? "" : s.trim();
    }

    private static BusinessException invalid(String message) {
        return new BusinessException(ErrorCode.INVALID_PARAM, message);
    }
}
