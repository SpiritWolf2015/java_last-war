package com.gzc.just.play.last.war.common.config.cs;

import java.io.IOException;
import java.util.Arrays;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.msgpack.jackson.dataformat.MessagePackFactory;
import org.springframework.stereotype.Component;

/**
 * CS→SS 配置下发的 payload 编解码器（msgpack map 模式，即带字段名）。
 *
 * 背景：早期实现复刻 C++ struct 的裸内存布局，CS 侧与 SS 侧各写一份字节 offset 常量，
 * 新增或纠正配置字段时需要多处同步，漏改一处会产生不报错的数值错位。改用 msgpack 后字段
 * 布局由共享 POJO 自身承载，CS 编码与 SS 解码共用本类，布局定义在仓库里只有一份。
 *
 * payload 结构：1 字节格式版本 + msgpack 字节串。版本前缀用于让两端版本错配显式暴露，
 * 而不是把字节解析成错误数值；同时避免为 22 条 Notify*CfgList 逐个修改 proto 定义。
 *
 * 版本约束：jackson-dataformat-msgpack 0.9.9 按 jackson 2.18 编译，与本工程 jackson 2.15.3
 * 组合会在反序列化时抛 NoSuchMethodError（MessagePackParser._updateToken），因此依赖锁定
 * 0.9.8（见 root pom 的 msgpack.version）。将来升级 jackson 时必须重新实测。
 */
@Component
public class ConfigPayloadCodec {

    /** 当前 payload 格式版本：msgpack map 模式（带字段名） */
    public static final byte FORMAT_VERSION_MSGPACK_MAP = 0x01;

    private final ObjectMapper objectMapper;

    public ConfigPayloadCodec() {
        ObjectMapper mapper = new ObjectMapper(new MessagePackFactory());
        // 新增字段不应炸掉尚未升级的解码端，未知字段直接忽略
        mapper.configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
        this.objectMapper = mapper;
    }

    /**
     * 编码单条配置：首字节为格式版本，其后为 msgpack 字节串。
     *
     * @param cfg 共享配置 POJO
     * @return 带版本前缀的 payload
     */
    public byte[] encode(Object cfg) {
        byte[] body;
        try {
            body = objectMapper.writeValueAsBytes(cfg);
        } catch (JsonProcessingException e) {
            throw new ConfigPayloadFormatException(
                    "failed to encode config payload, type=" + cfg.getClass().getSimpleName(), e);
        }
        byte[] payload = new byte[body.length + 1];
        payload[0] = FORMAT_VERSION_MSGPACK_MAP;
        System.arraycopy(body, 0, payload, 1, body.length);
        return payload;
    }

    /**
     * 解码单条配置：先校验格式版本，再反序列化。
     *
     * @param payload 带版本前缀的 payload
     * @param type    目标 POJO 类型
     * @return 解码后的配置对象
     * @throws ConfigPayloadFormatException payload 为空、版本不匹配或反序列化失败
     */
    public <T> T decode(byte[] payload, Class<T> type) {
        if (payload == null || payload.length == 0) {
            throw new ConfigPayloadFormatException(
                    "empty config payload, type=" + type.getSimpleName());
        }
        byte version = payload[0];
        if (version != FORMAT_VERSION_MSGPACK_MAP) {
            throw new ConfigPayloadFormatException("unsupported config payload format version="
                    + version + ", expected=" + FORMAT_VERSION_MSGPACK_MAP
                    + ", type=" + type.getSimpleName());
        }
        byte[] body = Arrays.copyOfRange(payload, 1, payload.length);
        try {
            return objectMapper.readValue(body, type);
        } catch (IOException e) {
            throw new ConfigPayloadFormatException(
                    "failed to decode config payload, type=" + type.getSimpleName(), e);
        }
    }
}
