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

import com.gzc.just.play.last.war.sceneserver.ai.AIManager;
import com.gzc.just.play.last.war.sceneserver.battle.action.BattleSpecialActionAppService;
import com.gzc.just.play.last.war.sceneserver.battle.entry.BattleReconnectAssembler;
import com.gzc.just.play.last.war.sceneserver.battle.goods.BattleGoodsService;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSessionRegistry;
import com.gzc.just.play.last.war.sceneserver.battle.manager.UserNetRegistry;
import com.gzc.just.play.last.war.sceneserver.battle.recovery.BattleRecoveryAppService;
import com.gzc.just.play.last.war.sceneserver.battle.target.DefaultHatePolicy;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillConfigManager;

/**
 * 8.2d-2-3f-1 静态门禁：9 个 scene 散类 SHALL NOT 带构造型注解，且 SHALL 由显式清单覆盖。
 */
@DisplayName("SceneServer：散类构造型注解清除门禁")
class SceneMiscAnnotationMigrationTest {

    private static final Class<?>[] BUSINESS = {
        AIManager.class, BattleSessionRegistry.class, UserNetRegistry.class,
        DefaultHatePolicy.class, BattleReconnectAssembler.class,
        BattleSpecialActionAppService.class, BattleGoodsService.class,
        BattleRecoveryAppService.class, PassiveSkillConfigManager.class
    };

    @Test
    @DisplayName("9 个散类 SHALL NOT 携带 @Component / @Service")
    void classesShallNotCarryStereotypes() {
        for (Class<?> clazz : BUSINESS) {
            assertNull(clazz.getAnnotation(Component.class), clazz.getSimpleName() + " still @Component");
            assertNull(clazz.getAnnotation(Service.class), clazz.getSimpleName() + " still @Service");
        }
    }

    @Test
    @DisplayName("显式清单 SHALL 覆盖全部 9 个散类")
    void shellConfigurationShallDeclareAllClasses() {
        Set<Class<?>> declared = Arrays.stream(SceneMiscConfiguration.class.getDeclaredMethods())
            .filter(method -> method.isAnnotationPresent(Bean.class))
            .map(Method::getReturnType)
            .collect(Collectors.toSet());
        assertEquals(BUSINESS.length, declared.size());
        for (Class<?> clazz : BUSINESS) {
            assertTrue(declared.contains(clazz), clazz.getSimpleName() + " missing @Bean");
        }
    }
}
