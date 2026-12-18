package com.wbu.smartmeeting.service.impl;

import com.wbu.smartmeeting.dao.UserDao;
import com.wbu.smartmeeting.model.User;
import com.wbu.smartmeeting.model.dto.LoginResult;
import com.wbu.smartmeeting.model.dto.RegisterRequest;
import com.wbu.smartmeeting.model.enums.UserType;
import com.wbu.smartmeeting.service.UserService;
import com.wbu.smartmeeting.util.AppLogger;
import com.wbu.smartmeeting.util.BusinessException;
import com.wbu.smartmeeting.util.DateUtil;
import com.wbu.smartmeeting.util.ErrorCode;
import com.wbu.smartmeeting.util.PasswordUtil;
import com.wbu.smartmeeting.util.Validator;

import java.time.LocalDateTime;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * 用户 / 会员服务实现（注册 + 登录 + 个人中心）。
 *
 * <p>固定提示文案全部来自 {@link Validator} 与 01_需求规格与场景定义.md §3.1/§3.2（测试按同一文案断言）。</p>
 */
public class UserServiceImpl implements UserService {

    private static final Logger LOG = AppLogger.getLogger(UserServiceImpl.class);

    private final UserDao userDao;

    public UserServiceImpl(UserDao userDao) {
        this.userDao = userDao;
    }

    @Override
    public User register(RegisterRequest request) {
        // 顺序：非空 -> 格式 -> 两次密码一致（Validator 内）-> 会员名称查重 -> 入库
        Validator.validateRegister(request);
        String memberName = Validator.trim(request.memberName());
        String contact = Validator.trim(request.contact());

        if (userDao.existsByMemberName(memberName)) {
            throw new BusinessException(ErrorCode.DUPLICATE_MEMBER_NAME, Validator.MSG_MEMBER_NAME_DUPLICATE);
        }

        String salt = PasswordUtil.newSalt();
        String hash = PasswordUtil.hash(request.password(), salt);
        LocalDateTime now = DateUtil.now();

        User user = new User();
        user.setMemberName(memberName);
        user.setPasswordHash(hash);
        user.setSalt(salt);
        user.setContact(contact);
        user.setUserType(UserType.NORMAL);
        user.setMemberStartTime(null);
        user.setMemberEndTime(null);
        user.setCreateTime(now);
        user.setLastLoginTime(null);
        user.setStatus(1);

        try {
            userDao.insert(user);
        } catch (BusinessException e) {
            if (e.is(ErrorCode.DUPLICATE_MEMBER_NAME)) {
                // 并发下的唯一键冲突，同样按“已被注册”提示（01 §3.1 并发兜底）
                throw e;
            }
            LOG.log(Level.SEVERE, "注册写库失败：" + memberName + " -> " + e.getMessage(), e);
            throw new BusinessException(ErrorCode.DB_ERROR, "注册失败，请稍后重试", e);
        }
        LOG.info("注册成功：memberName=" + memberName + ", userId=" + user.getId());
        return user;
    }

    @Override
    public LoginResult login(String memberName, String password) {
        Validator.validateLogin(memberName, password);
        String name = Validator.trim(memberName);

        User user = userDao.findByMemberName(name);
        if (user == null) {
            LOG.warning("登录失败（账号不存在）：memberName=" + name);
            throw new BusinessException(ErrorCode.AUTH_FAILED);
        }
        if (!PasswordUtil.verify(password, user.getSalt(), user.getPasswordHash())) {
            LOG.warning("登录失败（密码错误）：memberName=" + name);
            throw new BusinessException(ErrorCode.AUTH_FAILED);
        }

        LocalDateTime now = DateUtil.now();
        boolean expired = false;
        String message;

        boolean vipExpired = user.getUserType() == UserType.VIP
                && user.getMemberEndTime() != null
                && user.getMemberEndTime().isBefore(now);
        if (vipExpired) {
            // 到期降级：允许登录，回写 user_type=NORMAL，会员起止时间保留原值
            LocalDateTime endTime = user.getMemberEndTime();
            userDao.updateAfterRecharge(user.getId(), UserType.NORMAL, user.getMemberStartTime(), endTime);
            user.setUserType(UserType.NORMAL);
            expired = true;
            message = "您的会员已于 " + DateUtil.format(endTime) + " 到期，续费后可创建会议";
            LOG.info("登录成功（会员已到期，已回写为普通用户）：memberName=" + name + ", endTime=" + DateUtil.format(endTime));
        } else if (user.getUserType() == UserType.VIP && user.getMemberEndTime() != null) {
            message = "会员有效期至 " + DateUtil.format(user.getMemberEndTime());
            LOG.info("登录成功（会员）：memberName=" + name + ", endTime=" + DateUtil.format(user.getMemberEndTime()));
        } else {
            message = "普通用户（可加入会议，创建会议需开通会员）";
            LOG.info("登录成功（普通用户）：memberName=" + name);
        }

        userDao.updateLoginTime(user.getId(), now);
        user.setLastLoginTime(now);

        return new LoginResult(user, expired, message);
    }

    @Override
    public User findByMemberName(String memberName) {
        String name = Validator.trim(memberName);
        User user = name.isEmpty() ? null : userDao.findByMemberName(name);
        if (user == null) {
            throw new BusinessException(ErrorCode.USER_NOT_FOUND, "用户不存在：" + name);
        }
        return user;
    }

    @Override
    public User findById(long userId) {
        User user = userDao.findById(userId);
        if (user == null) {
            throw new BusinessException(ErrorCode.USER_NOT_FOUND, "用户不存在");
        }
        return user;
    }

    @Override
    public boolean isValidMember(User user) {
        return user != null
                && user.getUserType() == UserType.VIP
                && user.getMemberEndTime() != null
                && user.getMemberEndTime().isAfter(LocalDateTime.now());
    }

    @Override
    public User updateProfile(long userId, String memberName, String contact) {
        User user = findById(userId);
        String name = Validator.trim(memberName);
        String contactTrim = Validator.trim(contact);

        if (!Validator.isMemberName(name)) {
            throw new BusinessException(ErrorCode.INVALID_PARAM, Validator.MSG_MEMBER_NAME_FORMAT);
        }
        if (!Validator.isContact(contactTrim)) {
            throw new BusinessException(ErrorCode.INVALID_PARAM, Validator.MSG_CONTACT_FORMAT);
        }

        boolean nameChanged = !name.equals(user.getMemberName());
        boolean contactChanged = !contactTrim.equals(user.getContact());
        if (!nameChanged && !contactChanged) {
            return user; // 无变化，不写库
        }

        if (nameChanged) {
            // 注意 MySQL 排序规则大小写不敏感：按新名字查重可能查到“自己”（仅大小写不同），必须按 id 排除，
            // 否则「QaAbc123 -> qaabc123」这种只改大小写会被误报为重复
            User other = userDao.findByMemberName(name);
            if (other != null && !java.util.Objects.equals(other.getId(), user.getId())) {
                throw new BusinessException(ErrorCode.DUPLICATE_MEMBER_NAME, Validator.MSG_MEMBER_NAME_DUPLICATE);
            }
        }

        // 单条 SQL 原子更新（名称 + 联系方式一起生效，不存在半更新）
        userDao.updateProfile(userId, name, contactTrim);
        user.setMemberName(name);
        user.setContact(contactTrim);
        LOG.info("更新个人资料：userId=" + userId + ", memberName=" + name
                + (nameChanged ? "（含改名）" : "") + (contactChanged ? "（含改联系方式）" : ""));
        return user;
    }

    @Override
    public void updateContact(long userId, String contact) {
        String contactTrim = Validator.trim(contact);
        if (!Validator.isContact(contactTrim)) {
            throw new BusinessException(ErrorCode.INVALID_PARAM, Validator.MSG_CONTACT_FORMAT);
        }
        findById(userId);
        userDao.updateContact(userId, contactTrim);
    }

    @Override
    public void changePassword(long userId, String oldPassword, String newPassword) {
        User user = findById(userId);
        if (!PasswordUtil.verify(oldPassword, user.getSalt(), user.getPasswordHash())) {
            throw new BusinessException(ErrorCode.AUTH_FAILED, "原密码不正确");
        }
        if (!Validator.isPassword(newPassword)) {
            throw new BusinessException(ErrorCode.INVALID_PARAM, Validator.MSG_PASSWORD_FORMAT);
        }
        String salt = PasswordUtil.newSalt();
        String hash = PasswordUtil.hash(newPassword, salt);
        userDao.updatePassword(userId, hash, salt);
        LOG.info("修改密码成功：userId=" + userId);
    }
}
