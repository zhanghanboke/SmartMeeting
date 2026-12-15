package com.wbu.smartmeeting.model;

import com.wbu.smartmeeting.model.enums.MeetingRole;
import com.wbu.smartmeeting.model.enums.UserType;

import java.time.LocalDateTime;

/**
 * 会议成员（表 {@code t_meeting_member}）。
 *
 * <p>{@code memberName} / {@code userType} 不是本表列：由 {@code listByMeeting} 联表 {@code t_user} 带出，
 * 供参会人列表展示「姓名 + 角色 + 身份（会员·普通）」。</p>
 */
public class MeetingMember {

    private Long id;
    private Long meetingId;
    private String meetingNo;
    private Long userId;
    private MeetingRole role = MeetingRole.PARTICIPANT;
    private LocalDateTime joinTime;
    private LocalDateTime leaveTime;

    /** 联表带出的会员名称（非本表列）。 */
    private String memberName;
    /** 联表带出的用户类型（非本表列）。 */
    private UserType userType;

    public MeetingMember() {
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getMeetingId() {
        return meetingId;
    }

    public void setMeetingId(Long meetingId) {
        this.meetingId = meetingId;
    }

    public String getMeetingNo() {
        return meetingNo;
    }

    public void setMeetingNo(String meetingNo) {
        this.meetingNo = meetingNo;
    }

    public Long getUserId() {
        return userId;
    }

    public void setUserId(Long userId) {
        this.userId = userId;
    }

    public MeetingRole getRole() {
        return role;
    }

    public void setRole(MeetingRole role) {
        this.role = role;
    }

    public LocalDateTime getJoinTime() {
        return joinTime;
    }

    public void setJoinTime(LocalDateTime joinTime) {
        this.joinTime = joinTime;
    }

    public LocalDateTime getLeaveTime() {
        return leaveTime;
    }

    public void setLeaveTime(LocalDateTime leaveTime) {
        this.leaveTime = leaveTime;
    }

    public String getMemberName() {
        return memberName;
    }

    public void setMemberName(String memberName) {
        this.memberName = memberName;
    }

    public UserType getUserType() {
        return userType;
    }

    public void setUserType(UserType userType) {
        this.userType = userType;
    }

    public boolean isHost() {
        return role == MeetingRole.HOST;
    }

    /** 展示用身份标签：会员 / 普通。 */
    public String getIdentityLabel() {
        return userType == UserType.VIP ? "会员" : "普通";
    }

    @Override
    public String toString() {
        return "MeetingMember{meetingNo='" + meetingNo + "', userId=" + userId + ", memberName='" + memberName
                + "', role=" + role + "}";
    }
}
