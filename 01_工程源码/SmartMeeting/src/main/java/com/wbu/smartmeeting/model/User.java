package com.wbu.smartmeeting.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.wbu.smartmeeting.model.enums.UserType;

import java.time.LocalDateTime;

/**
 * 用户 / 会员信息（表 {@code t_user}）。
 *
 * <p>会员名称即登录账号（无独立 username）；{@code passwordHash} / {@code salt} 不参与 JSON 输出。</p>
 */
public class User {

    private Long id;
    private String memberName;
    private String passwordHash;
    private String salt;
    private String contact;
    private UserType userType = UserType.NORMAL;
    private LocalDateTime memberStartTime;
    private LocalDateTime memberEndTime;
    private LocalDateTime createTime;
    private LocalDateTime lastLoginTime;
    private Integer status = 1;

    public User() {
    }

    public User(Long id, String memberName, String passwordHash, String salt, String contact, UserType userType,
                LocalDateTime memberStartTime, LocalDateTime memberEndTime, LocalDateTime createTime,
                LocalDateTime lastLoginTime, Integer status) {
        this.id = id;
        this.memberName = memberName;
        this.passwordHash = passwordHash;
        this.salt = salt;
        this.contact = contact;
        this.userType = userType;
        this.memberStartTime = memberStartTime;
        this.memberEndTime = memberEndTime;
        this.createTime = createTime;
        this.lastLoginTime = lastLoginTime;
        this.status = status;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public long getIdValue() {
        return id == null ? 0L : id;
    }

    public String getMemberName() {
        return memberName;
    }

    public void setMemberName(String memberName) {
        this.memberName = memberName;
    }

    @JsonIgnore
    public String getPasswordHash() {
        return passwordHash;
    }

    public void setPasswordHash(String passwordHash) {
        this.passwordHash = passwordHash;
    }

    @JsonIgnore
    public String getSalt() {
        return salt;
    }

    public void setSalt(String salt) {
        this.salt = salt;
    }

    public String getContact() {
        return contact;
    }

    public void setContact(String contact) {
        this.contact = contact;
    }

    public UserType getUserType() {
        return userType;
    }

    public void setUserType(UserType userType) {
        this.userType = userType;
    }

    public LocalDateTime getMemberStartTime() {
        return memberStartTime;
    }

    public void setMemberStartTime(LocalDateTime memberStartTime) {
        this.memberStartTime = memberStartTime;
    }

    public LocalDateTime getMemberEndTime() {
        return memberEndTime;
    }

    public void setMemberEndTime(LocalDateTime memberEndTime) {
        this.memberEndTime = memberEndTime;
    }

    public LocalDateTime getCreateTime() {
        return createTime;
    }

    public void setCreateTime(LocalDateTime createTime) {
        this.createTime = createTime;
    }

    public LocalDateTime getLastLoginTime() {
        return lastLoginTime;
    }

    public void setLastLoginTime(LocalDateTime lastLoginTime) {
        this.lastLoginTime = lastLoginTime;
    }

    public Integer getStatus() {
        return status;
    }

    public void setStatus(Integer status) {
        this.status = status;
    }

    /** 是否 VIP（不看是否过期——过期判定在 Service）。 */
    public boolean isVipType() {
        return userType == UserType.VIP;
    }

    @Override
    public String toString() {
        return "User{id=" + id + ", memberName='" + memberName + "', userType=" + userType
                + ", memberEndTime=" + memberEndTime + "}";
    }
}
