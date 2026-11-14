package com.gzc.just.play.last.war.gateserver.config;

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

import com.gzc.just.play.last.war.gateserver.GateNettyServer;
import com.gzc.just.play.last.war.gateserver.connection.GateServerConnector;
import com.gzc.just.play.last.war.gateserver.handler.AskPingSSHandler;
import com.gzc.just.play.last.war.gateserver.handler.CentralMessageForwarder;
import com.gzc.just.play.last.war.gateserver.handler.OrderPostToGCFromSSHandler;
import com.gzc.just.play.last.war.gateserver.handler.OrderPostToGCHandler;
import com.gzc.just.play.last.war.gateserver.handler.SceneMessageForwarder;
import com.gzc.just.play.last.war.gateserver.handler.SimpleLoginHandler;

/**
 * 8.2d-2-2 静态门禁：gate 业务类 SHALL NOT 带构造型注解，且 SHALL 由显式清单覆盖。
 */
@DisplayName("GateServer：业务类构造型注解清除与显式清单门禁")
class GateAnnotationMigrationTest {

    private static final Class<?>[] BUSINESS = {
        GateNettyServer.class, GateServerConnector.class, AskPingSSHandler.class,
        CentralMessageForwarder.class, OrderPostToGCFromSSHandler.class,
        OrderPostToGCHandler.class, SceneMessageForwarder.class, SimpleLoginHandler.class
    };

    @Test
    @DisplayName("业务类 SHALL NOT 携带 @Component / @Service")
    void businessClassesShallNotCarryStereotypes() {
        for (Class<?> clazz : BUSINESS) {
            assertNull(clazz.getAnnotation(Component.class), clazz.getSimpleName() + " still @Component");
            assertNull(clazz.getAnnotation(Service.class), clazz.getSimpleName() + " still @Service");
        }
    }

    @Test
    @DisplayName("显式清单 SHALL 覆盖全部 8 个业务类")
    void shellConfigurationShallDeclareAllBusinessBeans() {
        Set<Class<?>> declared = Arrays.stream(GateServerConfiguration.class.getDeclaredMethods())
            .filter(method -> method.isAnnotationPresent(Bean.class))
            .map(Method::getReturnType)
            .collect(Collectors.toSet());
        assertEquals(BUSINESS.length, declared.size());
        for (Class<?> clazz : BUSINESS) {
            assertTrue(declared.contains(clazz), clazz.getSimpleName() + " missing @Bean");
        }
    }
}
