package com.gzc.just.play.last.war.common.annotation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 消息反序列化器注解
 * 用于标记实现了MessageDeserializer接口的类，使其能够被自动扫描和注册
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
     * 模块名称，用于区分不同模块的反序列化器
     */
    String module() default "";
    
    /**
     * 反序列化器名称，可选
     */
    String name() default "";
}