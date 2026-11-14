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

import com.gzc.just.play.last.war.centralserver.battle.BattleAchievementFacade;
import com.gzc.just.play.last.war.centralserver.battle.BattleIdGenerator;
import com.gzc.just.play.last.war.centralserver.battle.BattleManager;
import com.gzc.just.play.last.war.centralserver.battle.BattleReconciliationService;
import com.gzc.just.play.last.war.centralserver.battle.BattleRewardProperties;
import com.gzc.just.play.last.war.centralserver.battle.BattleSettlementService;

/**
 * 8.2d-2-3c 静态门禁：central battle 包 SHALL NOT 带构造型注解，且 SHALL 由显式清单覆盖。
 */
@DisplayName("CentralServer：battle 构造型注解清除与显式清单门禁")
class CentralBattleAnnotationMigrationTest {

    private static final Class<?>[] BUSINESS = {
        BattleAchievementFacade.class, BattleIdGenerator.class, BattleManager.class,
        BattleReconciliationService.class, BattleRewardProperties.class, BattleSettlementService.class
    };

    @Test
    @DisplayName("6 个 battle 类 SHALL NOT 携带 @Component / @Service")
    void battleClassesShallNotCarryStereotypes() {
        for (Class<?> clazz : BUSINESS) {
            assertNull(clazz.getAnnotation(Component.class), clazz.getSimpleName() + " still @Component");
            assertNull(clazz.getAnnotation(Service.class), clazz.getSimpleName() + " still @Service");
        }
    }

    @Test
    @DisplayName("显式清单 SHALL 覆盖全部 6 个 battle 类")
    void shellConfigurationShallDeclareAllBattleClasses() {
        Set<Class<?>> declared = Arrays.stream(CentralBattleConfiguration.class.getDeclaredMethods())
            .filter(method -> method.isAnnotationPresent(Bean.class))
            .map(Method::getReturnType)
            .collect(Collectors.toSet());
        assertEquals(BUSINESS.length, declared.size());
        for (Class<?> clazz : BUSINESS) {
            assertTrue(declared.contains(clazz), clazz.getSimpleName() + " missing @Bean");
        }
    }
}
