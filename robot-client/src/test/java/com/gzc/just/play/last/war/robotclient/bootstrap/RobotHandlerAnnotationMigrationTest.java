package com.gzc.just.play.last.war.robotclient.bootstrap;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.stereotype.Component;
import org.springframework.stereotype.Service;

import com.gzc.just.play.last.war.robotclient.di.RobotHandlerModule;
import com.gzc.just.play.last.war.robotclient.handler.AskRetHandler;
import com.gzc.just.play.last.war.robotclient.handler.BSAddrResponseHandler;
import com.gzc.just.play.last.war.robotclient.handler.BSLoginCheckHandler;
import com.gzc.just.play.last.war.robotclient.handler.BattleBaseInfoHandler;
import com.gzc.just.play.last.war.robotclient.handler.BattleFinishHandler;
import com.gzc.just.play.last.war.robotclient.handler.BattleHeroInfoHandler;
import com.gzc.just.play.last.war.robotclient.handler.BattleSeatInfoHandler;
import com.gzc.just.play.last.war.robotclient.handler.BattleStateChangeHandler;
import com.gzc.just.play.last.war.robotclient.handler.BattleTryHeroHandler;
import com.gzc.just.play.last.war.robotclient.handler.GameObjectAppearHandler;
import com.gzc.just.play.last.war.robotclient.handler.GateAddrResponseHandler;
import com.gzc.just.play.last.war.robotclient.handler.HeartbeatResponseHandler;
import com.gzc.just.play.last.war.robotclient.handler.HeroListHandler;
import com.gzc.just.play.last.war.robotclient.handler.HpChangeHandler;
import com.gzc.just.play.last.war.robotclient.handler.LoginResponseHandler;
import com.gzc.just.play.last.war.robotclient.handler.MoveResponseHandler;
import com.gzc.just.play.last.war.robotclient.handler.NotifyHPInfoHandler;
import com.gzc.just.play.last.war.robotclient.handler.NotifyHeroInfoHandler;
import com.gzc.just.play.last.war.robotclient.handler.NotifyMPInfoHandler;
import com.gzc.just.play.last.war.robotclient.handler.SkillResponseHandler;
import com.gzc.just.play.last.war.robotclient.handler.UserBaseInfoHandler;

/**
 * 8.2d-2-2b 静态门禁：robot 21 个 handler SHALL 完全脱离 Spring 构造型注解，
 * 由 {@link RobotHandlerModule} 的编译期显式集合提供。
 */
@DisplayName("RobotClient：handler 脱离 Spring 扫描门禁")
class RobotHandlerAnnotationMigrationTest {

    private static final Class<?>[] HANDLERS = {
        AskRetHandler.class, BSAddrResponseHandler.class, BSLoginCheckHandler.class,
        BattleBaseInfoHandler.class, BattleFinishHandler.class, BattleHeroInfoHandler.class,
        BattleSeatInfoHandler.class, BattleStateChangeHandler.class, BattleTryHeroHandler.class,
        GameObjectAppearHandler.class, GateAddrResponseHandler.class, HeartbeatResponseHandler.class,
        HeroListHandler.class, HpChangeHandler.class, LoginResponseHandler.class,
        MoveResponseHandler.class, NotifyHPInfoHandler.class, NotifyHeroInfoHandler.class,
        NotifyMPInfoHandler.class, SkillResponseHandler.class, UserBaseInfoHandler.class
    };

    @Test
    @DisplayName("21 个 handler SHALL NOT 携带 @Component / @Service")
    void handlersShallNotCarryStereotypes() {
        for (Class<?> clazz : HANDLERS) {
            assertNull(clazz.getAnnotation(Component.class), clazz.getSimpleName() + " still @Component");
            assertNull(clazz.getAnnotation(Service.class), clazz.getSimpleName() + " still @Service");
        }
    }

    @Test
    @DisplayName("RobotHandlerModule SHALL 提供不少于 21 个 provider 方法")
    void handlerModuleShallProvideEachHandler() {
        assertTrue(RobotHandlerModule.class.getDeclaredMethods().length >= HANDLERS.length,
            "RobotHandlerModule SHALL 逐条绑定 21 个 handler");
    }
}
