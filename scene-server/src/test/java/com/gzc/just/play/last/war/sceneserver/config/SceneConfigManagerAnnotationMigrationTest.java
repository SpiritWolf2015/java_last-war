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

/**
 * 8.2c-8b-1c-B-2 静态门禁：14 个场景服配置管理器 SHALL NOT 带 {@code @Component}，
 * 且 SHALL 由显式清单覆盖。
 */
@DisplayName("SceneServer：config 包配置管理器构造型注解清除门禁")
class SceneConfigManagerAnnotationMigrationTest {

    private static final Class<?>[] BUSINESS = {
        AltarBornNpcConfigManager.class, BattleFinishProtectConfig.class,
        BattlePhaseDurationConfig.class, CommonWildMonsterConfigManager.class,
        GuideBornNpcConfigManager.class, GuideHurtBuildConfigManager.class,
        HeroBirthConfigManager.class, MapBaseConfigManager.class,
        MapObjConfigManager.class, ShopConfigManager.class,
        SkillConfigManager.class, SsLocalCfgManager.class,
        UnitConfigManager.class, UserHeroConfigManager.class
    };

    @Test
    @DisplayName("14 个配置管理器 SHALL NOT 携带 @Component")
    void classesShallNotCarryStereotypes() {
        for (Class<?> clazz : BUSINESS) {
            assertNull(clazz.getAnnotation(Component.class), clazz.getSimpleName() + " still @Component");
        }
    }

    @Test
    @DisplayName("显式清单 SHALL 覆盖全部 14 个配置管理器")
    void shellConfigurationShallDeclareAllClasses() {
        Set<Class<?>> declared = Arrays.stream(SceneConfigManagerConfiguration.class.getDeclaredMethods())
            .filter(method -> method.isAnnotationPresent(Bean.class))
            .map(Method::getReturnType)
            .collect(Collectors.toSet());
        assertEquals(BUSINESS.length, declared.size());
        for (Class<?> clazz : BUSINESS) {
            assertTrue(declared.contains(clazz), clazz.getSimpleName() + " missing @Bean");
        }
    }
}
