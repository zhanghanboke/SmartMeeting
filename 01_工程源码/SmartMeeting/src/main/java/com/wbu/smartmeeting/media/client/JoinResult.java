package com.wbu.smartmeeting.media.client;

import java.util.List;

/** CREATE_OK / JOIN_OK 的返回（房间号、我的成员号、状态、主持人、成员列表）。 */
public record JoinResult(String meetingNo, int roomId, int memberId, String status, long hostUserId,
                         List<MemberView> members) {
}
