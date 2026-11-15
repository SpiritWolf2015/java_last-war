package com.gzc.just.play.last.war.balanceserver.bootstrap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Component;
import org.springframework.stereotype.Service;

import com.gzc.just.play.last.war.balanceserver.BalanceNettyServer;
import com.gzc.just.play.last.war.balanceserver.config.BalanceServerConfiguration;
import com.gzc.just.play.last.war.balanceserver.handler.BalanceLoginHandler;
import com.gzc.just.play.last.war.balanceserver.handler.HealthCheckHandler;
import com.gzc.just.play.last.war.balanceserver.handler.LoadBalanceHandler;
import com.gzc.just.play.last.war.balanceserver.handler.ServerListHandler;
import com.gzc.just.play.last.war.balanceserver.handler.ServerStatusHandler;
import com.gzc.just.play.last.war.balanceserver.manager.ServerManager;

/**
 * 8.2d-1 静态门禁：balance 业务类 SHALL NOT 携带 Spring 构造型 / 注入注解，
 * 且 SHALL 由启动壳显式清单构造，保证清注解后 handler 注册链不断。
 */
@DisplayName("BalanceServer：业务类注解清除与显式清单门禁")
class BalanceAnnotationMigrationTest {

    private static final Class<?>[] BUSINESS_CLASSES = {
        BalanceNettyServer.class, ServerManager.class, BalanceLoginHandler.class,
        HealthCheckHandler.class, LoadBalanceHandler.class, ServerListHandler.class, ServerStatusHandler.class
    };

    @Test
    @DisplayName("业务类 SHALL NOT 携带 @Component / @Service / 字段 @Autowired / @Value")
    void businessClassesShallNotCarrySpringAnnotations() {
        for (Class<?> clazz : BUSINESS_CLASSES) {
            assertNull(clazz.getAnnotation(Component.class), clazz.getSimpleName() + " still @Component");
            assertNull(clazz.getAnnotation(Service.class), clazz.getSimpleName() + " still @Service");
            for (Field field : clazz.getDeclaredFields()) {
                assertNull(field.getAnnotation(Autowired.class),
                    clazz.getSimpleName() + "." + field.getName() + " still @Autowired");
                assertNull(field.getAnnotation(Value.class),
                    clazz.getSimpleName() + "." + field.getName() + " still @Value");
            }
        }
    }

    @Test
    @DisplayName("启动壳显式清单 SHALL 覆盖全部 7 个业务类")
    void shellConfigurationShallDeclareAllBusinessBeans() {
        Set<Class<?>> declared = Arrays.stream(BalanceServerConfiguration.class.getDeclaredMethods())
            .filter(method -> method.isAnnotationPresent(Bean.class))
            .map(Method::getReturnType)
            .collect(Collectors.toSet());
        for (Class<?> clazz : BUSINESS_CLASSES) {
            assertTrue(declared.contains(clazz), clazz.getSimpleName() + " missing @Bean in shell config");
        }
        assertEquals(BUSINESS_CLASSES.length, declared.size());
    }

    @Test
    @DisplayName("图入口 SHALL 暴露由图持有的 ServerManager 供显式清单登记")
    void graphEntryShallExposeGraphOwnedManager() throws Exception {
        Method getter = BalanceProcessGraphEntry.class.getMethod("getServerManager");
        assertNotNull(getter);
        assertEquals(ServerManager.class, getter.getReturnType());
    }

    @Test
    @DisplayName("4 个依赖 ServerManager 的 handler @Bean 参数 SHALL 带 @Lazy（断开启动循环依赖）")
    void serverManagerDependentHandlersShallUseLazyInjection() throws Exception {
        String[] names = {"healthCheckHandler", "loadBalanceHandler",
            "serverListHandler", "serverStatusHandler"};
        for (String name : names) {
            Method method = BalanceServerConfiguration.class.getMethod(name, ServerManager.class);
            assertTrue(method.getParameters()[0].isAnnotationPresent(Lazy.class),
                name + " must inject @Lazy ServerManager");
        }
    }
}
