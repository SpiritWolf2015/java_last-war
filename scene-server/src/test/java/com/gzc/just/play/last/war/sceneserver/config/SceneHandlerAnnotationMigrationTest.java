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

import com.gzc.just.play.last.war.sceneserver.handler.AskEnterBattleHandler;
import com.gzc.just.play.last.war.sceneserver.handler.AskSelectHeroHandler;
import com.gzc.just.play.last.war.sceneserver.handler.AskTrySelectHeroHandler;
import com.gzc.just.play.last.war.sceneserver.handler.CreateBattleHandler;
import com.gzc.just.play.last.war.sceneserver.handler.FinishBattleResponseHandler;
import com.gzc.just.play.last.war.sceneserver.handler.GSUserOfflineHandler;
import com.gzc.just.play.last.war.sceneserver.handler.GsToSsHeartbeatHandler;
import com.gzc.just.play.last.war.sceneserver.handler.NotifyGoodsCfgListHandler;
import com.gzc.just.play.last.war.sceneserver.handler.NotifyHeroCfgListHandler;
import com.gzc.just.play.last.war.sceneserver.handler.NotifyNPCCfgListHandler;
import com.gzc.just.play.last.war.sceneserver.handler.NotifyNewSkillCfgListHandler;
import com.gzc.just.play.last.war.sceneserver.handler.NotifyOBUserHandler;
import com.gzc.just.play.last.war.sceneserver.handler.NotifyPassitiveEffectBloodSeekCfgListHandler;
import com.gzc.just.play.last.war.sceneserver.handler.NotifyPassitiveEffectReboundCfgListHandler;
import com.gzc.just.play.last.war.sceneserver.handler.NotifyPassitiveEffectReliveCfgListHandler;
import com.gzc.just.play.last.war.sceneserver.handler.NotifyPassitiveSkillCfgListHandler;
import com.gzc.just.play.last.war.sceneserver.handler.NotifyRobotAICfgListHandler;
import com.gzc.just.play.last.war.sceneserver.handler.NotifyRobotAIPathCfgListHandler;
import com.gzc.just.play.last.war.sceneserver.handler.NotifySSGameSwitchHandler;
import com.gzc.just.play.last.war.sceneserver.handler.NotifyShopCfgListHandler;
import com.gzc.just.play.last.war.sceneserver.handler.NotifySkillModelAccountCfgCfgListHandler;
import com.gzc.just.play.last.war.sceneserver.handler.NotifySkillModelBufCfgListHandler;
import com.gzc.just.play.last.war.sceneserver.handler.NotifySkillModelEmitCfgListHandler;
import com.gzc.just.play.last.war.sceneserver.handler.NotifySkillModelLeadingCfgListHandler;
import com.gzc.just.play.last.war.sceneserver.handler.NotifySkillModelLinkCfgListHandler;
import com.gzc.just.play.last.war.sceneserver.handler.NotifySkillModelMoveCfgListHandler;
import com.gzc.just.play.last.war.sceneserver.handler.NotifySkillModelPurificationCfgListHandler;
import com.gzc.just.play.last.war.sceneserver.handler.NotifySkillModelRangeCfgListHandler;
import com.gzc.just.play.last.war.sceneserver.handler.NotifySkillModelSummonCfgListHandler;
import com.gzc.just.play.last.war.sceneserver.handler.NotifySkillModelSwitchCfgListHandler;
import com.gzc.just.play.last.war.sceneserver.handler.NotifyUserNetInfoChangeHandler;
import com.gzc.just.play.last.war.sceneserver.handler.NotifyUserOfflineHandler;
import com.gzc.just.play.last.war.sceneserver.handler.NotifyUserOnlineHandler;
import com.gzc.just.play.last.war.sceneserver.handler.ReportGCMsgHandler;

/**
 * 8.2d-2-3f-4 静态门禁：34 个 scene handler SHALL NOT 带构造型注解，且 SHALL 由显式清单覆盖。
 */
@DisplayName("SceneServer：handler 构造型注解清除门禁")
class SceneHandlerAnnotationMigrationTest {

    private static final Class<?>[] BUSINESS = {
        AskEnterBattleHandler.class, AskSelectHeroHandler.class, AskTrySelectHeroHandler.class,
        CreateBattleHandler.class, FinishBattleResponseHandler.class, GSUserOfflineHandler.class,
        NotifyGoodsCfgListHandler.class, NotifyHeroCfgListHandler.class, NotifyNPCCfgListHandler.class,
        NotifyNewSkillCfgListHandler.class, NotifyOBUserHandler.class,
        NotifyPassitiveEffectBloodSeekCfgListHandler.class, NotifyPassitiveEffectReboundCfgListHandler.class,
        NotifyPassitiveEffectReliveCfgListHandler.class, NotifyPassitiveSkillCfgListHandler.class,
        NotifyRobotAICfgListHandler.class, NotifyRobotAIPathCfgListHandler.class,
        NotifySSGameSwitchHandler.class, NotifyShopCfgListHandler.class,
        NotifySkillModelAccountCfgCfgListHandler.class, NotifySkillModelBufCfgListHandler.class,
        NotifySkillModelEmitCfgListHandler.class, NotifySkillModelLeadingCfgListHandler.class,
        NotifySkillModelLinkCfgListHandler.class, NotifySkillModelMoveCfgListHandler.class,
        NotifySkillModelPurificationCfgListHandler.class, NotifySkillModelRangeCfgListHandler.class,
        NotifySkillModelSummonCfgListHandler.class, NotifySkillModelSwitchCfgListHandler.class,
        NotifyUserNetInfoChangeHandler.class, NotifyUserOfflineHandler.class,
        NotifyUserOnlineHandler.class, ReportGCMsgHandler.class, GsToSsHeartbeatHandler.class
    };

    @Test
    @DisplayName("34 个 handler SHALL NOT 携带 @Component / @Service")
    void handlersShallNotCarryStereotypes() {
        for (Class<?> clazz : BUSINESS) {
            assertNull(clazz.getAnnotation(Component.class), clazz.getSimpleName() + " still @Component");
            assertNull(clazz.getAnnotation(Service.class), clazz.getSimpleName() + " still @Service");
        }
    }

    @Test
    @DisplayName("显式清单 SHALL 覆盖全部 34 个 handler")
    void shellConfigurationShallDeclareAllHandlers() {
        Set<Class<?>> declared = Arrays.stream(SceneHandlerConfiguration.class.getDeclaredMethods())
            .filter(method -> method.isAnnotationPresent(Bean.class))
            .map(Method::getReturnType)
            .collect(Collectors.toSet());
        assertEquals(BUSINESS.length, declared.size());
        for (Class<?> clazz : BUSINESS) {
            assertTrue(declared.contains(clazz), clazz.getSimpleName() + " missing @Bean");
        }
    }
}
