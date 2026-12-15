package com.wbu.smartmeeting.model.dto;

/**
 * 登录请求（会员名称 + 密码）。
 *
 * @param memberName 会员名称（= 登录账号）
 * @param password   密码明文（仅用于本次校验，不落库不打日志）
 */
public record LoginRequest(String memberName, String password) {
}
