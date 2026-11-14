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

import com.gzc.just.play.last.war.centralserver.character.service.CharacterService;
import com.gzc.just.play.last.war.centralserver.connection.CentralServerConnector;
import com.gzc.just.play.last.war.centralserver.connection.SceneServerRegistry;
import com.gzc.just.play.last.war.centralserver.guild.GuildManager;
import com.gzc.just.play.last.war.centralserver.hero.HeroOwnershipService;
import com.gzc.just.play.last.war.centralserver.inventory.InventoryManager;
import com.gzc.just.play.last.war.centralserver.match.mgr.MatchMgr;
import com.gzc.just.play.last.war.centralserver.message.handler.GuildHandler;
import com.gzc.just.play.last.war.centralserver.quest.QuestBootstrap;
import com.gzc.just.play.last.war.centralserver.quest.QuestManager;
import com.gzc.just.play.last.war.centralserver.service.persistence.AsyncPersistenceManager;

/**
 * 8.2d-2-3d 静态门禁：connection / quest / 散类 SHALL NOT 带构造型注解，且 SHALL 由显式清单覆盖。
 */
@DisplayName("CentralServer：connection/quest/散类构造型注解清除门禁")
class CentralMiscAnnotationMigrationTest {

    private static final Class<?>[] BUSINESS = {
        CentralServerConnector.class, SceneServerRegistry.class, QuestBootstrap.class,
        QuestManager.class, CharacterService.class, GuildManager.class,
        HeroOwnershipService.class, InventoryManager.class, MatchMgr.class,
        GuildHandler.class, AsyncPersistenceManager.class
    };

    @Test
    @DisplayName("11 个类 SHALL NOT 携带 @Component / @Service")
    void classesShallNotCarryStereotypes() {
        for (Class<?> clazz : BUSINESS) {
            assertNull(clazz.getAnnotation(Component.class), clazz.getSimpleName() + " still @Component");
            assertNull(clazz.getAnnotation(Service.class), clazz.getSimpleName() + " still @Service");
        }
    }

    @Test
    @DisplayName("显式清单 SHALL 覆盖全部 11 个类")
    void shellConfigurationShallDeclareAllClasses() {
        Set<Class<?>> declared = Arrays.stream(CentralMiscConfiguration.class.getDeclaredMethods())
            .filter(method -> method.isAnnotationPresent(Bean.class))
            .map(Method::getReturnType)
            .collect(Collectors.toSet());
        assertEquals(BUSINESS.length, declared.size());
        for (Class<?> clazz : BUSINESS) {
            assertTrue(declared.contains(clazz), clazz.getSimpleName() + " missing @Bean");
        }
    }
}
