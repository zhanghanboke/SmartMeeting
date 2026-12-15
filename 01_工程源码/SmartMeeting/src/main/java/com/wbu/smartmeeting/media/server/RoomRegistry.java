package com.wbu.smartmeeting.media.server;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

/** 房间注册表（内存态）：会议号 ↔ Room，roomId ↔ Room；roomId 由会议号哈希得到，冲突时顺延。 */
public final class RoomRegistry {

    private final ConcurrentHashMap<String, Room> byMeetingNo = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<Integer, Room> byRoomId = new ConcurrentHashMap<>();

    /** 取或建（幂等）：房间已存在直接返回；新建时记录 hostUserId。 */
    public Room getOrCreate(String meetingNo, long hostUserId) {
        Room r = byMeetingNo.get(meetingNo);
        if (r != null) {
            if (r.getHostUserId() == 0 && hostUserId != 0) {
                r.setHostUserId(hostUserId);
            }
            return r;
        }
        synchronized (this) {
            r = byMeetingNo.get(meetingNo);
            if (r == null) {
                int id = allocateRoomId(meetingNo);
                r = new Room(meetingNo, id, hostUserId);
                byMeetingNo.put(meetingNo, r);
                byRoomId.put(id, r);
            }
            return r;
        }
    }

    private int allocateRoomId(String meetingNo) {
        int id = meetingNo == null ? 1 : meetingNo.hashCode();
        if (id == 0) {
            id = 1;
        }
        while (byRoomId.containsKey(id)) {
            id = id == Integer.MAX_VALUE ? 1 : id + 1;
        }
        return id;
    }

    public Room byMeetingNo(String meetingNo) {
        return byMeetingNo.get(meetingNo);
    }

    public Room byRoomId(int roomId) {
        return byRoomId.get(roomId);
    }

    public void remove(String meetingNo) {
        Room r = byMeetingNo.remove(meetingNo);
        if (r != null) {
            byRoomId.remove(r.getRoomId(), r);
        }
    }

    public List<Room> all() {
        return new ArrayList<>(byMeetingNo.values());
    }

    public int size() {
        return byMeetingNo.size();
    }

    public void clear() {
        byMeetingNo.clear();
        byRoomId.clear();
    }
}
