package com.gzc.just.play.last.war.gateserver.annotation;

import static java.lang.annotation.ElementType.TYPE;
import static java.lang.annotation.RetentionPolicy.RUNTIME;

import java.lang.annotation.Retention;
import java.lang.annotation.Target;

import com.gzc.just.play.last.war.common.connection.ServerConnectionManager;

/**
 * 标记 GC 消息转发目标及消息 ID 列表的注解。
 */
@Retention(RUNTIME)
@Target(TYPE)
public @interface GcForward {
    ServerConnectionManager.ServerType target();

    int[] msgIds();
}
