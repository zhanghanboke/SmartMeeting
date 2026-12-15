package com.wbu.smartmeeting.media.protocol;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

/**
 * 信令信封：{"type":"JOIN","seq":12,"ts":1767000000000,"data":{...}}（一行一条，NDJSON）。
 *
 * <p>seq：客户端自增、服务端响应回带同 seq；服务端主动推送 seq=0。</p>
 */
public final class SignalMessage {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final MessageType type;
    private final long seq;
    private final long ts;
    private final ObjectNode data;

    public SignalMessage(MessageType type, long seq, long ts, ObjectNode data) {
        this.type = type;
        this.seq = seq;
        this.ts = ts;
        this.data = data;
    }

    public MessageType type() {
        return type;
    }

    public long seq() {
        return seq;
    }

    public long ts() {
        return ts;
    }

    public ObjectNode data() {
        return data;
    }

    /** 新建一个空的 data 对象，便于 .put(...) 链式构造。 */
    public static ObjectNode node() {
        return MAPPER.createObjectNode();
    }

    public static SignalMessage of(MessageType type, long seq, ObjectNode data) {
        return new SignalMessage(type, seq, System.currentTimeMillis(), data == null ? node() : data);
    }

    /** 服务端主动推送（seq=0）。 */
    public static SignalMessage push(MessageType type, ObjectNode data) {
        return of(type, 0L, data);
    }

    public String toJson() {
        ObjectNode root = MAPPER.createObjectNode();
        root.put("type", type.name());
        root.put("seq", seq);
        root.put("ts", ts);
        root.set("data", data == null ? MAPPER.createObjectNode() : data);
        try {
            return MAPPER.writeValueAsString(root);
        } catch (Exception e) {
            throw new IllegalStateException("信令序列化失败", e);
        }
    }

    /**
     * 解析一行 JSON；格式不合法返回 null（调用方负责记日志，不要抛异常打断读线程）。
     */
    public static SignalMessage fromJson(String line) {
        if (line == null || line.isBlank()) {
            return null;
        }
        try {
            JsonNode root = MAPPER.readTree(line);
            MessageType type = MessageType.parse(root.path("type").asText(null));
            if (type == null) {
                return null;
            }
            long seq = root.path("seq").asLong(0L);
            long ts = root.path("ts").asLong(0L);
            JsonNode d = root.path("data");
            ObjectNode data = d.isObject() ? (ObjectNode) d : MAPPER.createObjectNode();
            return new SignalMessage(type, seq, ts, data);
        } catch (Exception e) {
            return null;
        }
    }

    // ---- data 取值小工具（缺字段给默认值，不抛 NPE） ----

    public String str(String key, String defaultValue) {
        JsonNode n = data.get(key);
        return n == null || n.isNull() ? defaultValue : n.asText(defaultValue);
    }

    public long num(String key, long defaultValue) {
        JsonNode n = data.get(key);
        return n == null || n.isNull() ? defaultValue : n.asLong(defaultValue);
    }

    public boolean bool(String key, boolean defaultValue) {
        JsonNode n = data.get(key);
        return n == null || n.isNull() ? defaultValue : n.asBoolean(defaultValue);
    }

    public JsonNode raw(String key) {
        return data.get(key);
    }

    @Override
    public String toString() {
        return "SignalMessage{" + type + ", seq=" + seq + '}';
    }
}
