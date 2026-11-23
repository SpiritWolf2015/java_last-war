package com.gzc.just.play.last.war.allinone.listener;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.allinone.orchestration.ServerDependencyGraph;
import com.gzc.just.play.last.war.allinone.orchestration.ServerStateManager;
import com.gzc.just.play.last.war.allinone.orchestration.ServerType;

/**
 * 批次 8.2c-8a 启动壳编排顺序回归：拓扑序覆盖五服、依赖先就绪、bean 缺失显式失败。
 *
 * <p>子批 3 去掉 all-in-one surefire 的 {@code skipTests=true} 后，本测试随全量
 * {@code mvn test} 执行，SHALL NOT 再声称「默认跳过」。
 */
@DisplayName("All-in-One 启动壳：按拓扑顺序校验五服就绪")
class AllInOneStartupListenerTest {

    @Test
    @DisplayName("依赖图拓扑序 SHALL 覆盖全部 5 个 ServerType 且依赖在前")
    void startupOrderShallCoverAllServerTypesWithDependenciesFirst() {
        ServerDependencyGraph graph = new ServerDependencyGraph();
        List<ServerType> order = graph.getStartupOrder();
        assertEquals(ServerType.values().length, order.size());
        Set<ServerType> seen = Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        for (ServerType type : order) {
            for (ServerType dependency : graph.getDependencies(type)) {
                assertTrue(seen.contains(dependency), dependency + " must precede " + type);
            }
            seen.add(type);
        }
        assertEquals(ServerType.values().length, seen.size());
    }

    @Test
    @DisplayName("五服 bean 均存在且依赖按序先就绪时 SHALL 通过校验")
    void allServersReadyShallPass() {
        ServerStateManager stateManager = mock(ServerStateManager.class);
        when(stateManager.getServerBean(any(ServerType.class))).thenReturn(new Object());
        AllInOneStartupListener listener = new AllInOneStartupListener(new ServerDependencyGraph(), stateManager);
        assertDoesNotThrow(listener::verifyServersInStartupOrder);
    }

    @Test
    @DisplayName("启动顺序不完整 SHALL 显式失败")
    void incompleteStartupOrderShallFail() {
        ServerDependencyGraph graph = mock(ServerDependencyGraph.class);
        when(graph.getStartupOrder()).thenReturn(Arrays.asList(
            ServerType.LOGIN_SERVER, ServerType.GATE_SERVER, ServerType.SCENE_SERVER));
        AllInOneStartupListener listener = new AllInOneStartupListener(graph, mock(ServerStateManager.class));
        IllegalStateException ex = assertThrows(IllegalStateException.class,
            listener::verifyServersInStartupOrder);
        assertTrue(ex.getMessage().contains("Incomplete startup order"));
    }

    @Test
    @DisplayName("依赖未按拓扑序先就绪 SHALL 显式失败")
    void dependencyNotReadyFirstShallFail() {
        ServerDependencyGraph graph = mock(ServerDependencyGraph.class);
        when(graph.getStartupOrder()).thenReturn(List.of(
            ServerType.LOGIN_SERVER, ServerType.BALANCE_SERVER, ServerType.GATE_SERVER,
            ServerType.CENTRAL_SERVER, ServerType.SCENE_SERVER));
        when(graph.getDependencies(ServerType.GATE_SERVER))
            .thenReturn(Set.of(ServerType.CENTRAL_SERVER));
        ServerStateManager stateManager = mock(ServerStateManager.class);
        when(stateManager.getServerBean(any(ServerType.class))).thenReturn(new Object());
        AllInOneStartupListener listener = new AllInOneStartupListener(graph, stateManager);
        IllegalStateException ex = assertThrows(IllegalStateException.class,
            listener::verifyServersInStartupOrder);
        assertTrue(ex.getMessage().contains("Dependency not ready before gate"));
    }

    @Test
    @DisplayName("任一服务器 bean 缺失 SHALL 显式失败而非静默降级")
    void missingServerBeanShallFail() {
        ServerStateManager stateManager = mock(ServerStateManager.class);
        when(stateManager.getServerBean(any(ServerType.class))).thenReturn(new Object());
        when(stateManager.getServerBean(ServerType.CENTRAL_SERVER)).thenReturn(null);
        AllInOneStartupListener listener = new AllInOneStartupListener(new ServerDependencyGraph(), stateManager);
        IllegalStateException ex = assertThrows(IllegalStateException.class,
            listener::verifyServersInStartupOrder);
        assertTrue(ex.getMessage().contains("Server bean missing for central"));
    }
}
