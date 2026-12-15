package com.wbu.smartmeeting.media.client;

/** 房间里一个成员的视图（信令 members[] / MEMBER_JOINED / MEMBER_MEDIA_STATE 都用它）。 */
public record MemberView(int memberId, long userId, String memberName, boolean host,
                         boolean screen, boolean camera, boolean mic) {

    public MemberView withMedia(boolean screen, boolean camera, boolean mic) {
        return new MemberView(memberId, userId, memberName, host, screen, camera, mic);
    }

    /** 列表里显示用：「秦永双（主持人）」 */
    public String displayName() {
        return host ? memberName + "（主持人）" : memberName;
    }
}
