package com.gzc.just.play.last.war.common.config.cs;

/**
 * 配置 payload 格式错误（payload 为空、格式版本不匹配或 msgpack 反序列化失败）。
 *
 * 调用方（SS 侧各配置 Manager）应捕获本异常：记录 error 日志并跳过该条配置，
 * 而不是用默认值填充后继续入库。
 */
public class ConfigPayloadFormatException extends RuntimeException {

    public ConfigPayloadFormatException(String message) {
        super(message);
    }

    public ConfigPayloadFormatException(String message, Throwable cause) {
        super(message, cause);
    }
}
