package com.gzc.just.play.last.war.common.share.performance;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 性能监控注解
 * 用于标记需要被监控的方法
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface Monitored {
    
    /**
     * 监控项名称
     */
    String value() default "";
    
    /**
     * 是否记录入参
     */
    boolean logParameters() default false;
    
    /**
     * 是否记录返回值
     */
    boolean logResult() default false;
    
    /**
     * 慢方法阈值（毫秒）
     */
    long thresholdMs() default 1000;
}