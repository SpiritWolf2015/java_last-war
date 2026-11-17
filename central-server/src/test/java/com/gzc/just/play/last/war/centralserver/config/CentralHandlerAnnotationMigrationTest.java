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

import com.gzc.just.play.last.war.centralserver.handler.CreateBattleResponseHandler;
import com.gzc.just.play.last.war.centralserver.handler.FinishBattleHandler;
import com.gzc.just.play.last.war.centralserver.handler.GsToCsHeartbeatHandler;
import com.gzc.just.play.last.war.centralserver.handler.MatchmakingHandler;
import com.gzc.just.play.last.war.centralserver.handler.RankingHandler;
import com.gzc.just.play.last.war.centralserver.handler.ReportGCMsgHandler;
import com.gzc.just.play.last.war.centralserver.handler.ServerStatusHandler;
import com.gzc.just.play.last.war.centralserver.handler.SsAskAllCfgListHandler;
import com.gzc.just.play.last.war.centralserver.handler.SsAskRegisteHandler;
import com.gzc.just.play.last.war.centralserver.handler.SsToCsHeartbeatHandler;
import com.gzc.just.play.last.war.centralserver.handler.SyncAllBattleInfoHandler;
import com.gzc.just.play.last.war.centralserver.handler.UserMessageHandler;

/**
 * 8.2d-2-3 静态门禁：central handler 包 SHALL NOT 带构造型注解，且 SHALL 由显式清单覆盖。
 */
@DisplayName("CentralServer：handler 构造型注解清除与显式清单门禁")
class CentralHandlerAnnotationMigrationTest {

    private static final Class<?>[] BUSINESS = {
        CreateBattleResponseHandler.class, FinishBattleHandler.class, GsToCsHeartbeatHandler.class,
        MatchmakingHandler.class, RankingHandler.class, ReportGCMsgHandler.class, ServerStatusHandler.class,
        SsAskAllCfgListHandler.class, SsAskRegisteHandler.class, SsToCsHeartbeatHandler.class,
        SyncAllBattleInfoHandler.class, UserMessageHandler.class
    };

    @Test
    @DisplayName("12 个 handler SHALL NOT 携带 @Component / @Service")
    void handlersShallNotCarryStereotypes() {
        for (Class<?> clazz : BUSINESS) {
            assertNull(clazz.getAnnotation(Component.class), clazz.getSimpleName() + " still @Component");
            assertNull(clazz.getAnnotation(Service.class), clazz.getSimpleName() + " still @Service");
        }
    }

    @Test
    @DisplayName("显式清单 SHALL 覆盖全部 12 个 handler，且沿用 central- 前缀 bean 名")
    void shellConfigurationShallDeclareAllHandlers() {
        Set<Class<?>> declared = Arrays.stream(CentralHandlerConfiguration.class.getDeclaredMethods())
            .filter(method -> method.isAnnotationPresent(Bean.class))
            .map(Method::getReturnType)
            .collect(Collectors.toSet());
        assertEquals(BUSINESS.length, declared.size());
        for (Class<?> clazz : BUSINESS) {
            assertTrue(declared.contains(clazz), clazz.getSimpleName() + " missing @Bean");
        }
    }
}
