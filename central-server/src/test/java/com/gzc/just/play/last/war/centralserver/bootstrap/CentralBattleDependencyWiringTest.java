package com.gzc.just.play.last.war.centralserver.bootstrap;

import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.Mockito.mock;

import java.lang.reflect.Field;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.centralserver.battle.BattleReconciliationService;
import com.gzc.just.play.last.war.centralserver.handler.CreateBattleResponseHandler;
import com.gzc.just.play.last.war.centralserver.handler.FinishBattleHandler;
import com.gzc.just.play.last.war.centralserver.handler.SyncAllBattleInfoHandler;
import com.gzc.just.play.last.war.centralserver.service.MatchmakingService;
import com.gzc.just.play.last.war.common.config.DeploymentMode;
import com.gzc.just.play.last.war.common.config.ServerConfig;
import com.gzc.just.play.last.war.common.handler.SimpleMessageHandler;
import com.gzc.just.play.last.war.common.registry.ServiceDiscovery;
import com.gzc.just.play.last.war.common.registry.ServiceRegistry;

/**
 * BattleManager 依赖接线门禁：start() 真实装配后，四个持有方与命令通道 SHALL 全部非 null。
 *
 * <p>沿用 CentralRuntimeWiringTest 的可控配置（关闭网络自动启动、SQLite 走 target 目录），
 * 不真连 Nacos、不绑定端口，属可控门禁。</p>
 */
@DisplayName("CentralServer：BattleManager 依赖接线门禁")
class CentralBattleDependencyWiringTest {

    @Test
    @DisplayName("start() 后三个 battle handler / 匹配服务 / 对账服务 SHALL 完成显式注入")
    void allBattleManagerHoldersAreWired() {
        CentralRuntimeBootstrap bootstrap = new CentralRuntimeBootstrap(
            mock(ServiceDiscovery.class), mock(ServiceRegistry.class));
        bootstrap.start(new ServerConfig(Map.of(
            "lastwar.netty.auto-start", "false",
            "sqlite.database.path", "target/central-battle-wiring.db")),
            DeploymentMode.ALL_IN_ONE);
        try {
            Set<SimpleMessageHandler> handlers = bootstrap.getGraphEntry().handlers();
            FinishBattleHandler finish = find(handlers, FinishBattleHandler.class);
            CreateBattleResponseHandler create = find(handlers, CreateBattleResponseHandler.class);
            SyncAllBattleInfoHandler sync = find(handlers, SyncAllBattleInfoHandler.class);

            assertNotNull(read(finish, "battleManager"), "FinishBattleHandler.battleManager must be injected");
            assertInstanceOf(ActorCommandSink.class, read(finish, "commandSink"));
            assertNotNull(read(create, "battleManager"), "CreateBattleResponseHandler.battleManager must be injected");
            assertInstanceOf(ActorCommandSink.class, read(create, "commandSink"));
            assertInstanceOf(ActorCommandSink.class, read(sync, "commandSink"));

            Object reconciliation = read(sync, "battleReconciliationService");
            assertInstanceOf(BattleReconciliationService.class, reconciliation);
            assertNotNull(read(reconciliation, "battleManager"), "reconciliation battleManager must be injected");
            assertNotNull(read(reconciliation, "battleIdGenerator"), "reconciliation generator must be injected");

            MatchmakingService matchmaking = (MatchmakingService) read(bootstrap.getGraphEntry(), "matchmakingService");
            assertNotNull(read(matchmaking, "battleManager"), "MatchmakingService.battleManager must be injected");
            assertNotNull(bootstrap.getGraphEntry().getActorCommandSink(), "command sink must be exposed");
        } finally {
            bootstrap.close();
        }
    }

    private static <T> T find(Set<SimpleMessageHandler> handlers, Class<T> type) {
        for (SimpleMessageHandler handler : handlers) {
            if (type.isInstance(handler)) {
                return type.cast(handler);
            }
        }
        throw new AssertionError("handler not registered: " + type.getSimpleName());
    }

    private static Object read(Object target, String fieldName) {
        try {
            Field field = target.getClass().getDeclaredField(fieldName);
            field.setAccessible(true);
            return field.get(target);
        } catch (Exception e) {
            throw new AssertionError("Failed to read field: " + fieldName, e);
        }
    }
}
