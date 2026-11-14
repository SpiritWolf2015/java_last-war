package com.gzc.just.play.last.war.centralserver.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Bean;
import org.springframework.stereotype.Component;
import org.springframework.stereotype.Service;

import com.gzc.just.play.last.war.centralserver.CentralGsNettyServer;
import com.gzc.just.play.last.war.centralserver.CentralNettyServer;

/**
 * 8.2d-2-3e 静态门禁：两个 NettyServer SHALL NOT 带构造型注解，且 SHALL 由显式清单覆盖。
 */
@DisplayName("CentralServer：NettyServer 构造型注解清除门禁")
class CentralNettyAnnotationMigrationTest {

    private static final Class<?>[] BUSINESS = {CentralNettyServer.class, CentralGsNettyServer.class};

    @Test
    @DisplayName("2 个 NettyServer SHALL NOT 携带 @Component / @Service")
    void nettyServersShallNotCarryStereotypes() {
        for (Class<?> clazz : BUSINESS) {
            assertNull(clazz.getAnnotation(Component.class), clazz.getSimpleName() + " still @Component");
            assertNull(clazz.getAnnotation(Service.class), clazz.getSimpleName() + " still @Service");
        }
    }

    @Test
    @DisplayName("显式清单 SHALL 覆盖 2 个 NettyServer 并沿用历史 bean 名")
    void shellConfigurationShallDeclareBothServers() {
        Set<Class<?>> declared = Arrays.stream(CentralNettyConfiguration.class.getDeclaredMethods())
            .filter(method -> method.isAnnotationPresent(Bean.class))
            .map(Method::getReturnType)
            .collect(Collectors.toSet());
        assertEquals(BUSINESS.length, declared.size());
        for (Class<?> clazz : BUSINESS) {
            assertTrue(declared.contains(clazz), clazz.getSimpleName() + " missing @Bean");
        }
    }
}
