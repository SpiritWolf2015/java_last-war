package com.gzc.just.play.last.war.sceneserver.battle.manager;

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
import com.gzc.just.play.last.war.sceneserver.battle.model.SceneBattleType;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleRobotSkillMemoryAccess;

/**
 * 阶段 A 第六批：机器人技能态窄接口入图后的等价性与无状态分裂验证。
 *
 * <p>根对象与 L0 承载者 SHALL 持有同一份 {@code RobotSkillMemory}：同一 hero 经两侧
 * 取到容器内同一 {@code Memory} 实例、clear 互见，且按战斗隔离，SHALL NOT 出现两份状态。
 * 断言只用 public 的 {@code of()} / {@code clear()} 与引用同一性，不依赖包级访问器。
 */
@DisplayName("阶段 A 第六批：机器人技能态窄接口入图后的等价性")
class BattleRobotSkillMemoryAccessGraphTest {

    private static final String SESSION_REL =
        "scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/manager/BattleSession.java";

    private static final String BUNDLE_REL =
        "scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/world/BattleCapabilityBundle.java";

    private static final String STORE_REL = "scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/ai/robot/RobotSkillMemory.java";

    private static final String MODULE_REL =
        "scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/di/BattleContextModule.java";

    @Test
    @DisplayName("窄接口与根对象返回同一状态容器，同一 hero 取到同一 Memory 实例")
    void accessSharesSameStoreWithRoot() {
        BattleComponent component = createComponent(9501L);
        BattleSession session = component.battleSession();
        BattleRobotSkillMemoryAccess access = component.robotSkillMemoryAccess();

        assertNotNull(access, "窄接口 SHALL 由图提供");
        assertSame(session.getCapabilityBundle().robotSkillMemoryStore(), access.robotSkillMemoryStore(),
            "根对象与 L0 承载者 SHALL 持有同一实例");

        Object rootView = session.getCapabilityBundle().robotSkillMemoryStore().of(1001L);
        Object accessView = access.robotSkillMemoryStore().of(1001L);
        assertSame(rootView, accessView, "同一 hero 经两侧 SHALL 取到容器内同一 Memory 实例");

        access.robotSkillMemoryStore().clear(1001L);
        Object afterClear = session.getCapabilityBundle().robotSkillMemoryStore().of(1001L);
        assertTrue(afterClear != rootView && afterClear != null,
            "clear 后经根对象 SHALL 取到新的 Memory 实例");
    }

    @Test
    @DisplayName("跨战斗隔离：两场的状态容器互不相同")
    void storeIsPerBattleIsolated() {
        BattleComponent first = createComponent(9502L);
        BattleComponent second = createComponent(9503L);
        Object firstStore = first.robotSkillMemoryAccess().robotSkillMemoryStore();
        Object secondStore = second.robotSkillMemoryAccess().robotSkillMemoryStore();
        assertTrue(firstStore != secondStore, "状态容器 SHALL 按战斗隔离");
        assertTrue(first.robotSkillMemoryAccess().robotSkillMemoryStore().of(2001L)
            != second.robotSkillMemoryAccess().robotSkillMemoryStore().of(2001L),
            "跨战斗写入 SHALL 互不可见");
        assertSame(first.battleSession().getCapabilityBundle().robotSkillMemoryStore(), firstStore,
            "同场根对象与窄接口 SHALL 复用同一容器");
    }

    @Test
    @DisplayName("源码锁：根对象字段由图注入，L0 provider 不含反向依赖")
    void sourceLockStoreInjectedByGraph() throws IOException {
        String session = Files.readString(repoRoot().resolve(SESSION_REL), StandardCharsets.UTF_8);
        assertFalse(session.contains("private final RobotSkillMemory robotSkillMemory = new RobotSkillMemory();"),
            "根对象 SHALL NOT 再自行 new 状态容器");
        assertTrue(session.contains("private RobotSkillMemory robotSkillMemory;"),
            "根对象 SHALL 改持由图注入的容器");
        assertTrue(session.contains("this.robotSkillMemory = assembler.robotSkillMemory;"),
            "attachServices SHALL 接收图提供的同一实例");
        String bundle = Files.readString(repoRoot().resolve(BUNDLE_REL), StandardCharsets.UTF_8);
        assertTrue(bundle.contains("return robotSkillMemory.robotSkillMemoryStore();"),
            "B3 起 robotSkillMemoryStore() SHALL 由能力域集合委托到记忆承载者");

        String module = Files.readString(repoRoot().resolve(MODULE_REL), StandardCharsets.UTF_8);
        assertTrue(Files.readString(repoRoot().resolve(STORE_REL), StandardCharsets.UTF_8)
            .contains("@Inject"),
            "状态容器 SHALL 由图提供");
        assertTrue(module.contains(
            "BattleRobotSkillMemoryAccess provideRobotSkillMemoryAccess(BattleRobotSkillMemoryAccessImpl impl)"),
            "窄接口 SHALL 绑定到由图构造的承载者");
        assertFalse(module.contains("provideRobotSkillMemoryAccess(BattleSession"),
            "窄接口 provider SHALL NOT 反向依赖战斗根对象");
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
