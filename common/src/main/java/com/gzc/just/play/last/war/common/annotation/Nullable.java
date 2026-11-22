package com.gzc.just.play.last.war.common.annotation;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 标记可空（去 Spring Boot 后替代 Spring 的可空注解）。
 *
 * <p>Dagger 按简单名识别 {@code Nullable}，允许 {@code @BindsInstance} 参数不设置；
 * 各服务器根组件的 {@code springHandlers} 过渡态参数依赖此语义。
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.PARAMETER, ElementType.METHOD, ElementType.FIELD, ElementType.TYPE_USE})
public @interface Nullable {
}
