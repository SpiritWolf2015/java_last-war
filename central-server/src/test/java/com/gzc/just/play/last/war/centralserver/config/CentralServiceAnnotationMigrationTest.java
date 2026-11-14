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

import com.gzc.just.play.last.war.centralserver.service.MatchmakingService;
import com.gzc.just.play.last.war.centralserver.service.RankingService;
import com.gzc.just.play.last.war.centralserver.service.ServerStatusService;
import com.gzc.just.play.last.war.centralserver.service.UserStatusService;

/**
 * 8.2d-2-3b 静态门禁：central service 包 SHALL NOT 带构造型注解，且 SHALL 由显式清单覆盖。
 */
@DisplayName("CentralServer：service 构造型注解清除与显式清单门禁")
class CentralServiceAnnotationMigrationTest {

    private static final Class<?>[] BUSINESS = {
        MatchmakingService.class, RankingService.class, ServerStatusService.class, UserStatusService.class
    };

    @Test
    @DisplayName("4 个 service SHALL NOT 携带 @Component / @Service")
    void servicesShallNotCarryStereotypes() {
        for (Class<?> clazz : BUSINESS) {
            assertNull(clazz.getAnnotation(Component.class), clazz.getSimpleName() + " still @Component");
            assertNull(clazz.getAnnotation(Service.class), clazz.getSimpleName() + " still @Service");
        }
    }

    @Test
    @DisplayName("显式清单 SHALL 覆盖全部 4 个 service")
    void shellConfigurationShallDeclareAllServices() {
        Set<Class<?>> declared = Arrays.stream(CentralServiceConfiguration.class.getDeclaredMethods())
            .filter(method -> method.isAnnotationPresent(Bean.class))
            .map(Method::getReturnType)
            .collect(Collectors.toSet());
        assertEquals(BUSINESS.length, declared.size());
        for (Class<?> clazz : BUSINESS) {
            assertTrue(declared.contains(clazz), clazz.getSimpleName() + " missing @Bean");
        }
    }
}
