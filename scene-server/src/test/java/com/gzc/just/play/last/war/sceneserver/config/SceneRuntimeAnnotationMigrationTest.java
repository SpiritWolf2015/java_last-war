package com.gzc.just.play.last.war.sceneserver.config;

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

import com.gzc.just.play.last.war.common.di.DeserializerConfigContribution;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotAiConfigManager;
import com.gzc.just.play.last.war.sceneserver.battle.entry.BattleHeroTypeAssigner;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSessionRuntimeFactory;
import com.gzc.just.play.last.war.sceneserver.battle.manager.EnhancedBattleSessionManager;
import com.gzc.just.play.last.war.sceneserver.battle.target.TargetSelectionService;
import com.gzc.just.play.last.war.sceneserver.bootstrap.ProcessGraphEntry;
import com.gzc.just.play.last.war.sceneserver.gs.GateServerManager;
import com.gzc.just.play.last.war.sceneserver.move.astar.NavMapManager;
import com.gzc.just.play.last.war.sceneserver.util.BattleMessageParser;

/**
 * 8.2d-2-3f-3 静态门禁：8 个 scene 运行时散类 SHALL NOT 带构造型注解，且 SHALL 由显式清单覆盖。
 */
@DisplayName("SceneServer：运行时散类构造型注解清除门禁")
class SceneRuntimeAnnotationMigrationTest {

    private static final Class<?>[] BUSINESS = {
        RobotAiConfigManager.class, BattleHeroTypeAssigner.class, BattleSessionRuntimeFactory.class,
        EnhancedBattleSessionManager.class, TargetSelectionService.class, NavMapManager.class,
        BattleMessageParser.class, GateServerManager.class
    };

    @Test
    @DisplayName("8 个运行时散类 SHALL NOT 携带 @Component / @Service")
    void classesShallNotCarryStereotypes() {
        for (Class<?> clazz : BUSINESS) {
            assertNull(clazz.getAnnotation(Component.class), clazz.getSimpleName() + " still @Component");
            assertNull(clazz.getAnnotation(Service.class), clazz.getSimpleName() + " still @Service");
        }
    }

    @Test
    @DisplayName("显式清单 SHALL 覆盖全部 8 个运行时散类")
    void shellConfigurationShallDeclareAllClasses() {
        Set<Class<?>> declared = Arrays.stream(SceneRuntimeConfiguration.class.getDeclaredMethods())
            .filter(method -> method.isAnnotationPresent(Bean.class))
            .map(Method::getReturnType)
            .collect(Collectors.toSet());
        assertEquals(BUSINESS.length, declared.size());
        for (Class<?> clazz : BUSINESS) {
            assertTrue(declared.contains(clazz), clazz.getSimpleName() + " missing @Bean");
        }
    }

    @Test
    @DisplayName("8.2d-2-4c：SceneServerDeserializerConfig SHALL NOT 带 @Component，entry SHALL 提供 contribution")
    void deserializerConfigShallBeContributedExplicitly() {
        assertNull(SceneServerDeserializerConfig.class.getAnnotation(Component.class),
            "SceneServerDeserializerConfig still @Component");
        assertTrue(DeserializerConfigContribution.class.isAssignableFrom(ProcessGraphEntry.class),
            "ProcessGraphEntry must implement DeserializerConfigContribution");
        assertNull(ProcessGraphEntry.class.getAnnotation(Component.class),
            "ProcessGraphEntry still @Component");
    }
}
