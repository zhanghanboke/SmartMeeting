package com.wbu.smartmeeting.model.dto;

import com.wbu.smartmeeting.model.User;

/**
 * 登录结果（登录成功后给界面用的三段信息）。
 *
 * @param user    登录成功的用户（已回写 userType / lastLoginTime）
 * @param expired 是否“会员已到期被降级为普通用户”（true 时界面需提示续费）
 * @param message 顶部状态栏/提示用的文案：
 *                <ul>
 *                  <li>到期降级：{@code 您的会员已于 yyyy-MM-dd HH:mm:ss 到期，续费后可创建会议}</li>
 *                  <li>有效会员：{@code 会员有效期至 yyyy-MM-dd HH:mm:ss}</li>
 *                  <li>普通用户：{@code 普通用户（可加入会议，创建会议需开通会员）}</li>
 *                </ul>
 */
public record LoginResult(User user, boolean expired, String message) {
}
