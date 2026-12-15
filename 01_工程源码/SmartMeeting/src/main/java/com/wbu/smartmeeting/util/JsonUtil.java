package com.wbu.smartmeeting.util;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonMappingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.module.SimpleModule;
import com.fasterxml.jackson.databind.JsonDeserializer;
import com.fasterxml.jackson.databind.JsonSerializer;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonGenerator;

import java.io.IOException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * Jackson 单例（JSON 工具）。
 *
 * <p>支持：普通 POJO、Java record、枚举（按名），LocalDateTime 按 {@code yyyy-MM-dd HH:mm:ss} 输出/解析。
 * 反序列化忽略未知字段（前后端协议演进不炸）。</p>
 */
public final class JsonUtil {

    private static final ObjectMapper MAPPER = createMapper();

    private JsonUtil() {
    }

    private static ObjectMapper createMapper() {
        ObjectMapper mapper = new ObjectMapper();
        mapper.configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
        mapper.configure(SerializationFeature.FAIL_ON_EMPTY_BEANS, false);
        mapper.configure(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS, false);

        SimpleModule module = new SimpleModule("smartmeeting-time");
        JsonSerializer<LocalDateTime> dtSerializer = new JsonSerializer<>() {
            @Override
            public void serialize(LocalDateTime value, JsonGenerator gen, com.fasterxml.jackson.databind.SerializerProvider serializers) throws IOException {
                if (value == null) {
                    gen.writeNull();
                } else {
                    gen.writeString(DateUtil.DATE_TIME.format(value));
                }
            }
        };
        JsonDeserializer<LocalDateTime> dtDeserializer = new JsonDeserializer<>() {
            @Override
            public LocalDateTime deserialize(JsonParser p, com.fasterxml.jackson.databind.DeserializationContext ctxt) throws IOException {
                String text = p.getValueAsString();
                if (text == null || text.isBlank()) {
                    return null;
                }
                try {
                    return DateUtil.parse(text);
                } catch (RuntimeException e) {
                    throw new JsonMappingException(p, "无法解析时间：" + text, e);
                }
            }
        };
        module.addSerializer(LocalDateTime.class, dtSerializer);
        module.addDeserializer(LocalDateTime.class, dtDeserializer);
        module.addSerializer(LocalDate.class, new JsonSerializer<>() {
            @Override
            public void serialize(LocalDate value, JsonGenerator gen, com.fasterxml.jackson.databind.SerializerProvider serializers) throws IOException {
                gen.writeString(value == null ? null : DateTimeFormatter.ISO_LOCAL_DATE.format(value));
            }
        });
        module.addDeserializer(LocalDate.class, new JsonDeserializer<>() {
            @Override
            public LocalDate deserialize(JsonParser p, com.fasterxml.jackson.databind.DeserializationContext ctxt) throws IOException {
                String text = p.getValueAsString();
                return text == null || text.isBlank() ? null : LocalDate.parse(text);
            }
        });
        mapper.registerModule(module);
        return mapper;
    }

    /** 共享的 ObjectMapper（只读使用，勿再改配置）。 */
    public static ObjectMapper mapper() {
        return MAPPER;
    }

    public static String toJson(Object value) {
        try {
            return MAPPER.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            throw new BusinessException(ErrorCode.INVALID_PARAM, "对象序列化为 JSON 失败：" + value.getClass().getSimpleName(), e);
        }
    }

    public static String toPretty(Object value) {
        try {
            return MAPPER.writerWithDefaultPrettyPrinter().writeValueAsString(value);
        } catch (JsonProcessingException e) {
            throw new BusinessException(ErrorCode.INVALID_PARAM, "对象格式化 JSON 失败：" + value.getClass().getSimpleName(), e);
        }
    }

    public static <T> T fromJson(String json, Class<T> type) {
        try {
            return MAPPER.readValue(json, type);
        } catch (JsonProcessingException e) {
            throw new BusinessException(ErrorCode.INVALID_PARAM, "JSON 解析失败：" + e.getOriginalMessage(), e);
        }
    }

    public static <T> T fromJson(String json, TypeReference<T> type) {
        try {
            return MAPPER.readValue(json, type);
        } catch (JsonProcessingException e) {
            throw new BusinessException(ErrorCode.INVALID_PARAM, "JSON 解析失败：" + e.getOriginalMessage(), e);
        }
    }

    /** 解析失败返回 null（不抛异常，供“宽松读”场景用）。 */
    public static <T> T fromJsonOrNull(String json, Class<T> type) {
        if (json == null || json.isBlank()) {
            return null;
        }
        try {
            return MAPPER.readValue(json, type);
        } catch (JsonProcessingException e) {
            return null;
        }
    }
}
