package com.gzc.just.play.last.war.common.annotation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 消息反序列化器注解
 * 用于标记和注册消息反序列化器
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
public @interface MessageDeserializer {
    /**
     * 消息ID
     */
    int messageId();
    
    /**
     * 消息类型
     */
    Class<?> messageType();
    
    /**
     * 所属模块
     */
    String module() default "";
}