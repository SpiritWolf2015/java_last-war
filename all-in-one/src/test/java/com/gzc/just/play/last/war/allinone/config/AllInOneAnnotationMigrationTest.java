package com.gzc.just.play.last.war.allinone.config;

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

import com.gzc.just.play.last.war.allinone.listener.AllInOneStartupListener;
import com.gzc.just.play.last.war.allinone.orchestration.ServerDependencyGraph;
import com.gzc.just.play.last.war.allinone.orchestration.ServerHealthChecker;
import com.gzc.just.play.last.war.allinone.orchestration.ServerStateManager;

/**
 * 8.2d-2-4b 静态门禁：4 个 all-in-one 业务类 SHALL NOT 带构造型注解，且 SHALL 由显式清单覆盖。
 *
 * <p>注意：{@code all-in-one/pom.xml} 的 surefire 硬编码 {@code skipTests=true}，
 * 本类 SHALL 只作为编译期与文档门禁，运行时断言由 8.2c-8b 启动冒烟承担。
 */
@DisplayName("AllInOne：业务类构造型注解清除门禁")
class AllInOneAnnotationMigrationTest {

    private static final Class<?>[] BUSINESS = {
        AllInOneStartupListener.class, ServerDependencyGraph.class,
        ServerHealthChecker.class, ServerStateManager.class
    };

    @Test
    @DisplayName("4 个业务类 SHALL NOT 携带 @Component / @Service")
    void classesShallNotCarryStereotypes() {
        for (Class<?> clazz : BUSINESS) {
            assertNull(clazz.getAnnotation(Component.class), clazz.getSimpleName() + " still @Component");
            assertNull(clazz.getAnnotation(Service.class), clazz.getSimpleName() + " still @Service");
        }
    }

    @Test
    @DisplayName("显式清单 SHALL 覆盖全部 4 个业务类")
    void shellConfigurationShallDeclareAllClasses() {
        Set<Class<?>> declared = Arrays.stream(AllInOneConfiguration.class.getDeclaredMethods())
            .filter(method -> method.isAnnotationPresent(Bean.class))
            .map(Method::getReturnType)
            .collect(Collectors.toSet());
        assertEquals(BUSINESS.length, declared.size());
        for (Class<?> clazz : BUSINESS) {
            assertTrue(declared.contains(clazz), clazz.getSimpleName() + " missing @Bean");
        }
    }
}
