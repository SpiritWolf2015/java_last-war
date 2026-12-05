package com.gzc.just.play.last.war.sceneserver.battle.manager;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.sceneserver.battle.model.BattleInfo;

/**
 * 阶段 A 第四批：运行态共享容器抽取后的行为等价性验证。
 *
 * <p>{@code BattleSession} 的 4 个运行态字段（battleInfo / mapId / creationTime /
 * currentBattleTimeMillis）下沉到 {@code BattleRuntimeState} 后，对外 getter/setter
 * 语义 SHALL 逐字不变，包括默认值、{@code Math.max(0L, ...)} 归一化、双创建时间
 * getter 一致性与跨战斗隔离。
 */
@DisplayName("运行态共享容器：抽取后行为等价性")
class BattleRuntimeStateEquivalenceTest {

    private static final String SESSION_REL =
        "scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/manager/BattleSession.java";

    private static final String BUNDLE_REL =
        "scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/world/BattleCapabilityBundle.java";

    @Test
    @DisplayName("初始默认值与抽取前一致")
    void initialStateMatchesPreviousDefaults() {
        BattleSession session = BattleSessions.create(9301L, "Battle-9301");
        assertNull(session.getCapabilityBundle().getBattleInfo(), "battleInfo 初始未注入时 SHALL 为 null");
        assertNull(session.getCapabilityBundle().getMapId(), "mapId 初始未注入时 SHALL 为 null");
        assertEquals(0L, session.getCapabilityBundle().getCurrentBattleTimeMillis(), "actor 时钟初始 SHALL 为 0");
        long creation = session.getCapabilityBundle().getCreationTime();
        assertTrue(creation > 0L && creation <= System.currentTimeMillis(), "创建时间 SHALL 为有效时间戳");
        assertEquals(creation, session.getCapabilityBundle().getCreationTime(), "创建时间 SHALL 固化不变");
        assertEquals(creation, session.runtimeState().getCreationTime(), "两个创建时间 getter SHALL 返回同一值");
    }

    @Test
    @DisplayName("setter 往返与抽取前逐字一致")
    void setterRoundTripPreservesValues() {
        BattleSession session = BattleSessions.create(9302L, "Battle-9302");
        BattleInfo info = new BattleInfo();
        session.setBattleInfo(info);
        assertSame(info, session.getCapabilityBundle().getBattleInfo());

        session.setMapId(7);
        assertEquals(Integer.valueOf(7), session.getCapabilityBundle().getMapId());
        session.setMapId(null);
        assertNull(session.getCapabilityBundle().getMapId(), "mapId SHALL 允许回退为 null");

        session.setCurrentBattleTimeMillis(1234L);
        assertEquals(1234L, session.getCapabilityBundle().getCurrentBattleTimeMillis());
    }

    @Test
    @DisplayName("负数 actor 时钟仍归一化为 0（Math.max(0L, ...) 语义不变）")
    void negativeTickTimeIsClampedToZero() {
        BattleSession session = BattleSessions.create(9303L, "Battle-9303");
        session.setCurrentBattleTimeMillis(500L);
        session.setCurrentBattleTimeMillis(-5L);
        assertEquals(0L, session.getCapabilityBundle().getCurrentBattleTimeMillis());
        session.setCurrentBattleTimeMillis(Long.MIN_VALUE);
        assertEquals(0L, session.getCapabilityBundle().getCurrentBattleTimeMillis());
    }

    @Test
    @DisplayName("运行态按战斗隔离，跨场写入互不影响")
    void stateIsPerBattleIsolated() {
        BattleSession first = BattleSessions.create(9304L, "Battle-9304");
        BattleSession second = BattleSessions.create(9305L, "Battle-9305");
        BattleInfo firstInfo = new BattleInfo();
        BattleInfo secondInfo = new BattleInfo();

        first.setBattleInfo(firstInfo);
        first.setMapId(11);
        first.setCurrentBattleTimeMillis(111L);
        second.setBattleInfo(secondInfo);
        second.setMapId(22);
        second.setCurrentBattleTimeMillis(222L);

        assertSame(firstInfo, first.getCapabilityBundle().getBattleInfo());
        assertSame(secondInfo, second.getCapabilityBundle().getBattleInfo());
        assertEquals(Integer.valueOf(11), first.getCapabilityBundle().getMapId());
        assertEquals(Integer.valueOf(22), second.getCapabilityBundle().getMapId());
        assertEquals(111L, first.getCapabilityBundle().getCurrentBattleTimeMillis());
        assertEquals(222L, second.getCapabilityBundle().getCurrentBattleTimeMillis());
        assertNotNull(first.getCapabilityBundle().getCreationTime());
    }

    @Test
    @DisplayName("源码锁：4 个字段已移除，全部存取经共享容器")
    void sourceLockAllAccessorsDelegateToSharedState() throws IOException {
        String source = Files.readString(repoRoot().resolve(SESSION_REL), StandardCharsets.UTF_8);
        assertTrue(source.contains("private BattleRuntimeState runtimeState;"),
            "BattleSession SHALL 持有由图提供的共享容器");
        assertTrue(source.contains("this.runtimeState = assembler.runtimeState;"),
            "attachServices SHALL 接收图提供的同一实例");
        for (String removed : new String[] {"private BattleInfo battleInfo;", "private Integer mapId;",
            "private final long creationTime", "private long currentBattleTimeMillis"}) {
            assertTrue(!source.contains(removed), removed + " SHALL 已从 BattleSession 移除");
        }
        // 3 个 setter 仍在根对象直接委托到共享容器
        for (String setter : new String[] {"runtimeState.setBattleInfo(", "runtimeState.setMapId(",
            "runtimeState.setCurrentBattleTimeMillis(Math.max(0L, currentBattleTimeMillis))"}) {
            assertTrue(source.contains(setter), setter + " SHALL 由根对象委托到共享容器");
        }
        // B3：4 个只读 getter 的实现体随能力域集合迁到身份承载者
        String bundle = Files.readString(repoRoot().resolve(BUNDLE_REL), StandardCharsets.UTF_8);
        for (String getter : new String[] {"getBattleInfo", "getMapId", "getCreationTime",
            "getCurrentBattleTimeMillis"}) {
            assertTrue(bundle.contains("return identity." + getter + "();"),
                getter + " SHALL 由能力域集合委托到身份承载者");
        }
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
