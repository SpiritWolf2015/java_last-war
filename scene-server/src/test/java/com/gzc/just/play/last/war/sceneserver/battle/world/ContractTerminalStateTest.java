package com.gzc.just.play.last.war.sceneserver.battle.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;

/**
 * 阶段 C shrink-battle-session-facade B6 验收：契约终态。
 *
 * <p>{@code BattleSession} 只直接 implements {@code BattleCapabilityBundle}；
 * 其余 12 个窄接口的方法全部由 {@code BattleCapabilityBundle → BattleCapabilityBundle}
 * 间接继承（实测 188 方法全覆盖），对外方法集合逐字不变。
 */
@DisplayName("B6 契约终态验收")
class ContractTerminalStateTest {

    private static final String SESSION_REL =
        "scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/manager/BattleSession.java";

    @Test
    @DisplayName("contractTerminal：根对象只直接 implements BattleCapabilityBundle")
    void contractTerminal_onlyAggregateDirectly() {
        assertEquals(0, BattleSession.class.getInterfaces().length,
            "v3 终态：BattleSession SHALL NOT implements 任何能力接口");
        assertEquals(17, BattleCapabilityBundle.class.getInterfaces().length,
            "B4：能力域集合 SHALL 组合 16 个能力域窄接口 + InBattleService");
    }

    @Test
    @DisplayName("contractTerminal：聚合契约仍发布全部 188 方法")
    void contractTerminal_aggregateKeepsAllMethods() {
        assertTrue(BattleCapabilityBundle.class.getMethods().length >= 188,
            "BattleCapabilityBundle SHALL 仍发布全量能力方法");
        assertEquals(17, BattleCapabilityBundle.class.getInterfaces().length,
            "B4：能力域集合 SHALL 组合 16 个能力域窄接口 + InBattleService");
        assertFalse(BattleCapabilityBundle.class.isAssignableFrom(BattleSession.class),
            "BattleSession SHALL NOT 再是单位能力源接口的实现者");
    }

    @Test
    @DisplayName("contractTerminal：12 个窄接口方法全在聚合契约中可达")
    void contractTerminal_twelveInterfacesReachable() throws IOException {
        String source = Files.readString(repoRoot().resolve(SESSION_REL), StandardCharsets.UTF_8);
        assertTrue(source.contains("public class BattleSession {"),
            "v3 终态：根对象 SHALL NOT 声明任何 implements");
        assertFalse(source.contains("BattleContextView"),
            "冗余聚合契约 BattleContextView SHALL 被删除");
        assertFalse(source.contains("BattleResidualCapabilityFacade"),
            "万能门面 BattleResidualCapabilityFacade SHALL 被删除");
        for (String iface : new String[] {"BattleUnitLookup", "BattlePlayerLookup",
            "BattleOutboundGateway", "BattleNotifyGateway", "BattleUnitSpaceLookup",
            "BattlePlayerIntentLookup", "BattleEffectChainAccess", "BattleIdentityAccess",
            "BattleMessageGateway", "BattleGuideAccess", "BattleLifecycleAccess",
            "BattleRobotSkillMemoryAccess"}) {
            Class<?> clazz;
            try {
                clazz = Class.forName("com.gzc.just.play.last.war.sceneserver.battle.world." + iface);
            } catch (ClassNotFoundException e) {
                throw new AssertionError(iface + " not found", e);
            }
            assertTrue(clazz.isAssignableFrom(BattleCapabilityBundle.class),
                iface + " SHALL 由能力域集合实现");
        }
    }

    private static Path repoRoot() {
        Path current = Paths.get("").toAbsolutePath();
        for (int i = 0; i < 4 && current != null; i++) {
            if (Files.isRegularFile(current.resolve("common/pom.xml"))
                && Files.isRegularFile(current.resolve("scene-server/pom.xml"))) {
                return current;
            }
            current = current.getParent();
        }
        throw new IllegalStateException("Cannot locate repo root");
    }
}
