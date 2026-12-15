package com.wbu.smartmeeting.ui;

import com.wbu.smartmeeting.model.User;
import com.wbu.smartmeeting.model.dto.LoginResult;
import com.wbu.smartmeeting.model.enums.UserType;

import java.time.LocalDateTime;
import java.util.logging.Logger;

/**
 * 登录会话上下文（单例）：保存当前登录用户与登录提示文案，供各页面读取。
 *
 * <p>只在界面层使用；退出登录时 {@link #clear()}。任何业务校验仍以数据库为准（本类只是展示缓存）。</p>
 */
public final class SessionContext {

    private static final Logger LOG = Logger.getLogger("ui.session");
    private static final SessionContext INSTANCE = new SessionContext();

    private User currentUser;
    /** 登录时后端给出的提示（有效会员「会员有效期至 …」/ 到期降级「您的会员已于…到期，续费后可创建会议」/ 普通用户）。 */
    private String loginMessage = "";
    /** 是否本次登录时发生「会员到期被降级」。 */
    private boolean expired;
    /** 登录页/注册页之间传递的会员名称回填值。 */
    private String prefillMemberName = "";

    private SessionContext() {
    }

    public static SessionContext get() {
        return INSTANCE;
    }

    /** 登录成功后写入（同时清空回填）。 */
    public void applyLoginResult(LoginResult result) {
        if (result == null) {
            return;
        }
        this.currentUser = result.user();
        this.loginMessage = result.message() == null ? "" : result.message();
        this.expired = result.expired();
        this.prefillMemberName = "";
        LOG.info("登录会话已建立：userId=" + userId() + ", memberName=" + memberName());
    }

    public User getUser() {
        return currentUser;
    }

    /** 资料修改 / 充值后刷新当前用户对象（不动登录提示）。 */
    public void setUser(User user) {
        if (user != null) {
            this.currentUser = user;
        }
    }

    public long userId() {
        return currentUser == null ? 0L : currentUser.getIdValue();
    }

    public String memberName() {
        return currentUser == null ? "" : currentUser.getMemberName();
    }

    public String getLoginMessage() {
        return loginMessage == null ? "" : loginMessage;
    }

    public boolean isExpiredAtLogin() {
        return expired;
    }

    /** 当前是否为有效会员（只看缓存的时间与类型；业务判定仍走 UserService.isValidMember）。 */
    public boolean isVipNow() {
        return currentUser != null && currentUser.getUserType() == UserType.VIP
                && currentUser.getMemberEndTime() != null
                && currentUser.getMemberEndTime().isAfter(LocalDateTime.now());
    }

    public String getPrefillMemberName() {
        return prefillMemberName == null ? "" : prefillMemberName;
    }

    public void setPrefillMemberName(String prefillMemberName) {
        this.prefillMemberName = prefillMemberName == null ? "" : prefillMemberName;
    }

    /** 退出登录：清空用户与提示（保留回填名称，退出后登录页可预填）。 */
    public void clear() {
        String last = memberName();
        this.currentUser = null;
        this.loginMessage = "";
        this.expired = false;
        this.prefillMemberName = last;
    }
}
