package com.gzc.just.play.last.war.sceneserver.battle.manager;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.sceneserver.battle.di.BattleComponent;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleInfo;
import com.gzc.just.play.last.war.sceneserver.battle.model.SceneBattleType;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleIdentityAccess;

/**
 * 阶段 A 第五批：BattleIdentityAccess 入图后的等价性与无状态分裂验证。
 *
 * <p>根对象与 L0 承载者 SHALL 持有同一份 BattleRuntimeState / BattleRuntimeContext，
 * 因此 9 个方法在两条实现路径上逐字等价：运行态写入互见、ID 序列共用同一计数器、
 * 随机源是同一实例，且跨战斗互不共享。
 */
@DisplayName("阶段 A 第五批：身份与 ID 窄接口入图后的等价性")
class BattleIdentityAccessGraphTest {

    private static final String SESSION_REL =
        "scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/manager/BattleSession.java";

    private static final String BUNDLE_REL =
        "scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/world/BattleCapabilityBundle.java";

    private static final String RUNTIME_CONTEXT_REL = "scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/manager/BattleRuntimeContext.java";

    private static final String MODULE_REL =
        "scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/di/BattleContextModule.java";

    @Test
    @DisplayName("窄接口与根对象共享同一份运行态与随机源，不出现两份状态")
    void identityAccessSharesStateWithRoot() {
        BattleComponent component = createComponent(9401L);
        BattleSession session = component.battleSession();
        BattleIdentityAccess identity = component.identityAccess();

        assertNotNull(identity, "窄接口 SHALL 由图提供");
        assertEquals(9401L, identity.getBattleId(), "battleId SHALL 取自本场 seed");
        assertEquals(session.getCapabilityBundle().getBattleId(), identity.getBattleId());
        assertSame(session.getCapabilityBundle().getRandom(), identity.getRandom(), "随机源 SHALL 为同一实例");

        BattleInfo info = new BattleInfo();
        session.setBattleInfo(info);
        assertSame(info, identity.getBattleInfo(), "battleInfo SHALL 共享同一容器");
        session.setMapId(7);
        assertEquals(Integer.valueOf(7), identity.getMapId(), "mapId SHALL 共享同一容器");
        session.setCurrentBattleTimeMillis(1234L);
        assertEquals(1234L, identity.getCurrentBattleTimeMillis(), "actor 时钟 SHALL 共享同一容器");
        assertEquals(session.getCapabilityBundle().getCreationTime(), identity.getCreationTime());
        assertEquals(session.runtimeState().getCreationTime(), identity.getCreationTime());
    }

    @Test
    @DisplayName("ID 序列与随机数由根对象与窄接口共用同一底座")
    void idSequencesAreShared() {
        BattleComponent component = createComponent(9402L);
        BattleSession session = component.battleSession();
        BattleIdentityAccess identity = component.identityAccess();

        long firstGuid = session.getCapabilityBundle().nextSummonObjGuid();
        long secondGuid = identity.nextSummonObjGuid();
        assertEquals(firstGuid + 1L, secondGuid, "两处 SHALL 共用同一 objguid 计数器");
        int firstEffectId = session.getCapabilityBundle().nextUniqueEffectId();
        int secondEffectId = identity.nextUniqueEffectId();
        assertEquals(firstEffectId + 1, secondEffectId, "两处 SHALL 共用同一效果 ID 计数器");
        int rolled = identity.nextRandomInt(1000);
        assertTrue(rolled >= 0 && rolled < 1000, "随机数 SHALL 落在 [0, bound) 内");
        assertEquals(0, identity.nextRandomInt(0), "bound<=0 时 SHALL 返回 0");
    }

    @Test
    @DisplayName("跨战斗隔离：两场的窄接口与 L0 底座互不相同")
    void identityAccessIsPerBattleIsolated() {
        BattleComponent first = createComponent(9403L);
        BattleComponent second = createComponent(9404L);
        assertTrue(first.identityAccess() != second.identityAccess(), "窄接口 SHALL 按战斗隔离");
        assertTrue(first.runtimeContext() != second.runtimeContext(), "ID 序列底座 SHALL 按战斗隔离");
        assertTrue(first.runtimeState() != second.runtimeState(), "运行态容器 SHALL 按战斗隔离");
        assertSame(first.battleSession().getCapabilityBundle().getRandom(), first.runtimeContext().getRandom(),
            "同场根对象与底座 SHALL 复用同一随机源");
    }

    @Test
    @DisplayName("源码锁：3.3d 起根对象委托查询承载者，L0 provider 不含反向依赖")
    void sourceLockRootStillDelegates() throws IOException {
        String bundle = Files.readString(repoRoot().resolve(BUNDLE_REL), StandardCharsets.UTF_8);
        assertTrue(bundle.contains("return identity.getBattleInfo();"),
            "B3 起能力域集合 SHALL 委托到身份承载者");
        assertTrue(bundle.contains("return identity.nextSummonObjGuid();"),
            "B3 起能力域集合 SHALL 委托到身份承载者");

        String module = Files.readString(repoRoot().resolve(MODULE_REL), StandardCharsets.UTF_8);
        assertTrue(Files.readString(repoRoot().resolve(RUNTIME_CONTEXT_REL), StandardCharsets.UTF_8)
            .contains("@Inject"),
            "运行时上下文 SHALL 由 @Inject(BattleSeed) 构造器入图");
        assertTrue(module.contains("BattleIdentityAccess provideIdentityAccess(BattleIdentityAccessImpl impl)"),
            "身份窄接口 SHALL 绑定到由图构造的承载者");
        assertFalse(module.contains("BattleIdentityAccess provideIdentityAccess(BattleSession"),
            "身份窄接口 SHALL NOT 反向依赖战斗根对象");
    }

    /** 创建普通战斗组件。 */
    private static BattleComponent createComponent(long battleId) {
        return BattleSessions.createComponent(battleId, "Battle-" + battleId, SceneBattleType.MATCH);
    }

    /** 从当前工作目录向上定位仓库根。 */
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
