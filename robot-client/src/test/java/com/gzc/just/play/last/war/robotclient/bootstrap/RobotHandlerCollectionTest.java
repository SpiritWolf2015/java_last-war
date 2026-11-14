package com.gzc.just.play.last.war.robotclient.bootstrap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.Set;
import java.util.stream.Collectors;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.common.annotation.MessageHandler;
import com.gzc.just.play.last.war.common.di.HandlerCollectionContribution;
import com.gzc.just.play.last.war.common.handler.SimpleMessageHandler;
import com.gzc.just.play.last.war.robotclient.NacosServiceWatcher;
import com.gzc.just.play.last.war.robotclient.RobotClientManager;
import com.gzc.just.play.last.war.robotclient.RobotClientProperties;
import com.gzc.just.play.last.war.robotclient.di.DaggerRobotRootComponent;
import com.gzc.just.play.last.war.robotclient.di.RobotProcessSingletonSeed;
import com.gzc.just.play.last.war.robotclient.di.RobotRootComponent;

/**
 * 8.2b-2b 静态门禁：图 SHALL 提供完整的 21 个 robot handler，且图入口 SHALL 把它们贡献给装配点。
 */
@DisplayName("8.2b-2b：robot 图提供显式处理器集合")
class RobotHandlerCollectionTest {

    private static final Set<String> EXPECTED_HANDLERS = Set.of(
        "AskRetHandler", "BSAddrResponseHandler", "BSLoginCheckHandler", "BattleBaseInfoHandler",
        "BattleFinishHandler", "BattleHeroInfoHandler", "BattleSeatInfoHandler",
        "BattleStateChangeHandler", "BattleTryHeroHandler", "GameObjectAppearHandler",
        "GateAddrResponseHandler", "HeartbeatResponseHandler", "HeroListHandler", "HpChangeHandler",
        "LoginResponseHandler", "MoveResponseHandler", "NotifyHPInfoHandler", "NotifyHeroInfoHandler",
        "NotifyMPInfoHandler", "SkillResponseHandler", "UserBaseInfoHandler");

    @Test
    @DisplayName("根组件 SHALL 由图提供恰好 21 个带 @MessageHandler 的处理器")
    void rootComponentShallProvideAllRobotHandlers() {
        RobotProcessSingletonSeed seed = new RobotProcessSingletonSeed(
            mock(RobotClientProperties.class), mock(NacosServiceWatcher.class),
            mock(RobotClientManager.class));
        RobotRootComponent component = DaggerRobotRootComponent.builder()
            .singletonSeed(seed)
            .build();

        Set<SimpleMessageHandler> handlers = component.handlers();
        assertEquals(21, handlers.size());
        assertEquals(EXPECTED_HANDLERS, handlers.stream()
            .map(handler -> handler.getClass().getSimpleName())
            .collect(Collectors.toSet()));
        assertTrue(handlers.stream()
            .allMatch(handler -> handler.getClass().isAnnotationPresent(MessageHandler.class)));
    }

    @Test
    @DisplayName("图入口 SHALL 实现贡献接口并在建图后暴露图集合")
    void graphEntryShallContributeGraphHandlers() {
        assertTrue(HandlerCollectionContribution.class.isAssignableFrom(RobotProcessGraphEntry.class));
        RobotClientProperties properties = mock(RobotClientProperties.class);
        when(properties.isEnabled()).thenReturn(true);
        RobotProcessGraphEntry entry = new RobotProcessGraphEntry(properties,
            mock(NacosServiceWatcher.class), mock(RobotClientManager.class));
        assertEquals(0, entry.handlers().size());
        entry.initializeGraph();
        try {
            assertEquals(21, entry.handlers().size());
        } finally {
            entry.shutdownGraph();
        }
        assertEquals(0, entry.handlers().size());
    }
}
