package com.wbu.smartmeeting.service;

import com.wbu.smartmeeting.model.User;
import com.wbu.smartmeeting.model.dto.LoginResult;
import com.wbu.smartmeeting.model.dto.RegisterRequest;

/**
 * 用户 / 会员服务（注册模块 + 登录模块 + 个人中心）。
 */
public interface UserService {

    /**
     * 注册：校验顺序 非空 -> 格式 -> 两次密码一致 -> 会员名称查重 -> 入库。
     * 入库固定 {@code user_type=NORMAL}、两会员时间 NULL、{@code create_time=now}。
     *
     * @throws com.wbu.smartmeeting.util.BusinessException INVALID_PARAM（校验失败固定文案）/ DUPLICATE_MEMBER_NAME / DB_ERROR
     */
    User register(RegisterRequest request);

    /**
     * 登录：非空 -> 查账号 -> 校验密码 -> 会员有效期判定 -> 写 last_login_time。
     *
     * <p>账号不存在与密码错误统一 {@code AUTH_FAILED("账号或密码错误")}（防账号枚举）。
     * 若 {@code user_type=VIP} 且 {@code member_end_time < now}：允许登录，回写 {@code user_type=NORMAL}，
     * 返回 {@code LoginResult.expired=true} 与到期提示文案。</p>
     */
    LoginResult login(String memberName, String password);

    /** 按会员名称查，不存在抛 USER_NOT_FOUND。 */
    User findByMemberName(String memberName);

    /** 按主键查，不存在抛 USER_NOT_FOUND。 */
    User findById(long userId);

    /** 有效会员 = {@code user_type=VIP && member_end_time > now}（纯函数，供创建会议校验）。 */
    boolean isValidMember(User user);

    /** 个人中心：改会员名称（= 登录账号，须唯一）与联系方式；返回最新用户。 */
    User updateProfile(long userId, String memberName, String contact);

    /** 只改联系方式。 */
    void updateContact(long userId, String contact);

    /** 修改密码：校验旧密码（错则 AUTH_FAILED）+ 新密码格式（INVALID_PARAM）+ 重新加盐哈希。 */
    void changePassword(long userId, String oldPassword, String newPassword);
}
