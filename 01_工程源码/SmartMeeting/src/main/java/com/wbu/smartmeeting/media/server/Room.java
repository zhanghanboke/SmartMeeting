package com.wbu.smartmeeting.media.server;

import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.wbu.smartmeeting.media.protocol.SignalMessage;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 一场会议的内存房间：会议号 + roomId(4B 包头用) + 主持人 + 状态 + 成员表。 */
public final class Room {

    private final String meetingNo;
    private final int roomId;
    private volatile long hostUserId;
    private volatile String status = "SCHEDULED";
    private final Map<Integer, RoomMember> members = new LinkedHashMap<>();
    private int nextMemberId = 1;

    public Room(String meetingNo, int roomId, long hostUserId) {
        this.meetingNo = meetingNo;
        this.roomId = roomId;
        this.hostUserId = hostUserId;
    }

    public String getMeetingNo() {
        return meetingNo;
    }

    public int getRoomId() {
        return roomId;
    }

    public long getHostUserId() {
        return hostUserId;
    }

    public void setHostUserId(long hostUserId) {
        this.hostUserId = hostUserId;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    /** 幂等加入：同一 userId 已在房间里则复用原 memberId（支持断线重连）。 */
    public synchronized RoomMember addMember(long userId, String memberName, boolean host) {
        for (RoomMember m : members.values()) {
            if (m.getUserId() == userId) {
                if (host) {
                    m.setHost(true);
                }
                return m;
            }
        }
        int id = nextMemberId < 1 || nextMemberId > 9999 ? 1 : nextMemberId;
        while (members.containsKey(id)) {
            id = (id % 9999) + 1;
        }
        RoomMember m = new RoomMember(id, userId, memberName, host);
        members.put(id, m);
        nextMemberId = (id % 9999) + 1;
        return m;
    }

    public synchronized RoomMember member(int memberId) {
        return members.get(memberId);
    }

    public synchronized RoomMember memberByUser(long userId) {
        for (RoomMember m : members.values()) {
            if (m.getUserId() == userId) {
                return m;
            }
        }
        return null;
    }

    public synchronized RoomMember removeMember(int memberId) {
        return members.remove(memberId);
    }

    public synchronized List<RoomMember> snapshot() {
        return new ArrayList<>(members.values());
    }

    public synchronized int memberCount() {
        return members.size();
    }

    /** 成员数组（信令 members[] 用）。 */
    public ArrayNode membersJson() {
        ArrayNode arr = SignalMessage.node().arrayNode();
        for (RoomMember m : snapshot()) {
            arr.add(m.toJson());
        }
        return arr;
    }

    /** 成员列表 + 状态字段的公共响应体（CREATE_OK / JOIN_OK 用）。 */
    public ObjectNode roomJson(int memberId) {
        ObjectNode d = SignalMessage.node();
        d.put("meetingNo", meetingNo);
        d.put("roomId", roomId);
        d.put("hostUserId", hostUserId);
        d.put("memberId", memberId);
        d.put("status", status);
        d.set("members", membersJson());
        return d;
    }
}
