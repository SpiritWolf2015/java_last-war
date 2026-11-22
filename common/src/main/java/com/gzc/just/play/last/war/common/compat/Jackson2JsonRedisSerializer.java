package com.gzc.just.play.last.war.common.compat;

import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * JSON 序列化器占位（无 Spring 依赖的自有等价类型）。
 *
 * @param <T> 目标类型
 */
public class Jackson2JsonRedisSerializer<T> {

    private ObjectMapper objectMapper;

    /**
     * 构造序列化器。
     *
     * @param type 目标类型
     */
    public Jackson2JsonRedisSerializer(Class<T> type) {
    }

    /**
     * 设置对象映射器。
     *
     * @param mapper 对象映射器
     */
    public void setObjectMapper(ObjectMapper mapper) {
        this.objectMapper = mapper;
    }

    /** @return 对象映射器 */
    public ObjectMapper getObjectMapper() {
        return objectMapper;
    }
}
