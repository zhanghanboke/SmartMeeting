package com.wbu.smartmeeting.model.dto;

/**
 * 注册请求（裁决 A3：无 userType 字段，入库固定 NORMAL）。
 *
 * @param memberName      会员名称（= 登录账号）
 * @param password        密码（8~20 位，含字母和数字）
 * @param confirmPassword 确认密码
 * @param contact         联系方式（11 位手机号）
 */
public record RegisterRequest(String memberName, String password, String confirmPassword, String contact) {
}
