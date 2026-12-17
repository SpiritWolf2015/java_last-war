package com.gzc.just.play.last.war.sceneserver.battle.manager;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Set;

import com.google.protobuf.Message;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.sceneserver.battle.system.ActionStateSyncSystem;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleNotifyService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleUnitEventBridgeService;
import com.gzc.just.play.last.war.sceneserver.battle.system.SightSystem;
import com.gzc.just.play.last.war.sceneserver.battle.system.SkillStateSyncSystem;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleNotifyGatewayHandle;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleNotifyGatewayImpl;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Vector3;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnitListener;

/**
 * 阶段 B 3.2：出站 / 通知能力迁出后的行为等价性验证。
 *
 * <p>覆盖 sightSystem 组逐字委托、notifyService 组、sendStateSnapshotToWatcher 双 system、
 * createUnitBroadcastListener 桥接、2 个出站 getter、2 处自调用重载；并以源码锁确认
 * {@code BattleSession} 只剩单行委托、2 个 getter 仍返回根对象字段、承载者由装配器注入。
 */
@DisplayName("阶段 B 3.2：出站 / 通知能力迁出后的等价性")
class BattleNotifyGatewayParityTest {

    private static final String SESSION_REL =
        "scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/manager/BattleSession.java";

    private static final String BUNDLE_REL =
        "scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/world/BattleCapabilityBundle.java";

    private static final String ASSEMBLER_REL =
        "scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/di/BattleGraphInitializer.java";

    private static final String GATEWAY_REL =
        "scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/world/"
            + "BattleNotifyGatewayImpl.java";

    private SightSystem sightSystem;

    private BattleNotifyService notifyService;

    private ActionStateSyncSystem actionStateSyncSystem;

    private SkillStateSyncSystem skillStateSyncSystem;

    private BattleUnitEventBridgeService unitEventBridgeService;

    private BattleOutbound battleOutbound;

    private BattleUnicastOutbound battleUnicastOutbound;

    private BattleNotifyGatewayImpl gateway;

    @BeforeEach
    void setUp() {
        sightSystem = mock(SightSystem.class);
        notifyService = mock(BattleNotifyService.class);
        actionStateSyncSystem = mock(ActionStateSyncSystem.class);
        skillStateSyncSystem = mock(SkillStateSyncSystem.class);
        unitEventBridgeService = mock(BattleUnitEventBridgeService.class);
        battleOutbound = mock(BattleOutbound.class);
        battleUnicastOutbound = mock(BattleUnicastOutbound.class);
        gateway = new BattleNotifyGatewayImpl(sightSystem, notifyService, actionStateSyncSystem,
            skillStateSyncSystem, unitEventBridgeService, battleOutbound, battleUnicastOutbound);
    }

    @Test
    @DisplayName("sightSystem 组 9 个方法逐字委托到 SightSystem")
    void sightGroupDelegatesToSightSystem() {
        Message msg = mock(Message.class);
        Set<Long> watchers = Set.of(7L);

        gateway.sendMsgToAllWatcher(1L, msg, 4001);
        gateway.sendMsgToAllWatcher(msg, 4002);
        gateway.sendMsgToAllWatcher(1L, msg, 4003, 10L);
        gateway.sendMsgToAllWatcher(msg, 4004, 10L);
        gateway.sendMsgToWatchers(msg, 4005, watchers);
        gateway.sendMsgToWatchers(msg, 4006, watchers, 10L);
        gateway.sendMsgToWatchersByType(null, msg, 4007, watchers, 10L);
        gateway.sendMsgToSelfAndOB(msg, 4008, 9L);
        gateway.sendMsgToOB(msg, 4009);

        verify(sightSystem).sendMsgToAllWatcher(1L, msg, 4001);
        verify(sightSystem).sendMsgToAllWatcher(msg, 4002);
        verify(sightSystem).sendMsgToAllWatcher(1L, msg, 4003, 10L);
        verify(sightSystem).sendMsgToAllWatcher(msg, 4004, 10L);
        verify(sightSystem).sendMsgToWatchers(msg, 4005, watchers);
        verify(sightSystem).sendMsgToWatchers(msg, 4006, watchers, 10L);
        verify(sightSystem).sendMsgToWatchersByType(null, msg, 4007, watchers, 10L);
        verify(sightSystem).sendMsgToSelfAndOB(msg, 4008, 9L);
        verify(sightSystem).sendMsgToOB(msg, 4009);
    }

    @Test
    @DisplayName("notifyService 组与 snapshot 方法逐字委托到 BattleNotifyService")
    void notifyGroupDelegatesToNotifyService() {
        GameUnit unit = mock(GameUnit.class);
        Position pos = mock(Position.class);
        Vector3 dir = mock(Vector3.class);

        gateway.sendHeroInfoSnapshotToWatcher(5L, unit);
        gateway.sendSummonLifeSnapshotToWatcher(5L, unit, 100L);
        gateway.sendAltarIconSnapshotToWatcher(5L, unit);
        gateway.notifyHeroInfoChanged(6L);
        gateway.notifyCurCp(7L, 10, 20);
        gateway.notifyPassitiveSkillRelease(8L, 100, 500);
        gateway.notifyAltarBSIco(9L, 1, 2);
        gateway.notifyBornSoler(10L, 2, 3, pos);
        gateway.notifySkillModelStartForceMove(11L, 12, pos, dir, 100);
        gateway.notifySkillModelStartForceMoveStop(11L, 12, pos);
        gateway.notifySkillModelStartForceMoveTeleport(11L, 12, pos, dir, pos);
        gateway.notifySkillModelRange(11L, 12, 13, dir, pos);
        gateway.notifySkillModelLeading(11L, 12, 13, 14L, 1);
        gateway.notifySummonLifeTime(11L, 12L, 100, 50, pos, dir);
        gateway.notifySkillModelPurification(11L, 12L, 13);
        gateway.notifySkillInfoChanged(6L);
        gateway.notifyBlastHurt(11L, 20);
        gateway.notifySkillModelStopLink(11L, 13);
        gateway.notifySkillModelHitTarget(11L, 12, 14L);
        gateway.notifyFuryStateChanged(6L);

        verify(notifyService).sendHeroInfoSnapshotToWatcher(5L, unit);
        verify(notifyService).sendSummonLifeSnapshotToWatcher(5L, unit, 100L);
        verify(notifyService).sendAltarIconSnapshotToWatcher(5L, unit);
        verify(notifyService).notifyHeroInfoChanged(6L);
        verify(notifyService).notifyCurCp(7L, 10, 20);
        verify(notifyService).notifyPassitiveSkillRelease(8L, 100, 500);
        verify(notifyService).notifyAltarBSIco(9L, 1, 2);
        verify(notifyService).notifyBornSoler(10L, 2, 3, pos);
        verify(notifyService).notifySkillModelStartForceMove(11L, 12, pos, dir, 100);
        verify(notifyService).notifySkillModelStartForceMoveStop(11L, 12, pos);
        verify(notifyService).notifySkillModelStartForceMoveTeleport(11L, 12, pos, dir, pos);
        verify(notifyService).notifySkillModelRange(11L, 12, 13, dir, pos);
        verify(notifyService).notifySkillModelLeading(11L, 12, 13, 14L, 1);
        verify(notifyService).notifySummonLifeTime(11L, 12L, 100, 50, pos, dir);
        verify(notifyService).notifySkillModelPurification(11L, 12L, 13);
        verify(notifyService).notifySkillInfoChanged(6L);
        verify(notifyService).notifyBlastHurt(11L, 20);
        verify(notifyService).notifySkillModelStopLink(11L, 13);
        verify(notifyService).notifySkillModelHitTarget(11L, 12, 14L);
        verify(notifyService).notifyFuryStateChanged(6L);
    }

    @Test
    @DisplayName("sendStateSnapshotToWatcher 委托到两个 system，顺序不变")
    void sendStateSnapshotDelegatesToBothSystems() {
        GameUnit unit = mock(GameUnit.class);

        gateway.sendStateSnapshotToWatcher(5L, unit);

        verify(actionStateSyncSystem).sendStateSnapshotToWatcher(5L, unit);
        verify(skillStateSyncSystem).sendStateSnapshotToWatcher(5L, unit);
    }

    @Test
    @DisplayName("createUnitBroadcastListener 委托到 bridge 并透传返回值")
    void createUnitBroadcastListenerDelegatesToBridge() {
        GameUnitListener listener = mock(GameUnitListener.class);
        when(unitEventBridgeService.createListener(9L)).thenReturn(listener);

        assertSame(listener, gateway.createUnitBroadcastListener(9L));
        verify(unitEventBridgeService).createListener(9L);
    }

    @Test
    @DisplayName("getNotifyService 与 2 个出站 getter 返回装配时注入的同一实例")
    void gettersReturnInjectedInstances() {
        assertSame(notifyService, gateway.getNotifyService());
        assertSame(battleOutbound, gateway.getBattleOutboundInternal());
        assertSame(battleUnicastOutbound, gateway.getBattleUnicastOutboundInternal());
    }

    @Test
    @DisplayName("2 参 notifySkillModelRangeEnd 保持自调用，pos 为 null")
    void twoArgRangeEndKeepsSelfCall() {
        gateway.notifySkillModelRangeEnd(3L, 7);

        verify(notifyService).notifySkillModelRangeEnd(3L, 7, null);
    }

    @Test
    @DisplayName("5 参 notifySkillModelStartLink 保持自调用，第 6 参为 true")
    void fiveArgStartLinkKeepsSelfCall() {
        Position pos = mock(Position.class);
        when(notifyService.notifySkillModelStartLink(3L, pos, 4L, 5, 6, true)).thenReturn(88L);

        assertEquals(88L, gateway.notifySkillModelStartLink(3L, pos, 4L, 5, 6));
        verify(notifyService).notifySkillModelStartLink(3L, pos, 4L, 5, 6, true);
    }

    @Test
    @DisplayName("根对象 getter 仍返回 setter 注入实例，SHALL NOT 委托到承载者")
    void rootFacadeGetterReturnsSetterInjectedOutbound() {
        BattleSession session = BattleSessions.create(9602L, "Battle-9602");
        BattleOutbound injected = mock(BattleOutbound.class);
        BattleUnicastOutbound unicast = mock(BattleUnicastOutbound.class);
        session.setBattleOutbound(injected);
        session.setBattleUnicastOutbound(unicast);

        assertSame(injected, session.getBattleOutboundInternal(),
            "根对象 getter SHALL 仍返回 setter 注入实例，避免破坏 60+ 处测试注入链");
        assertSame(unicast, session.getBattleUnicastOutboundInternal(),
            "根对象单播 getter SHALL 仍返回 setter 注入实例");
    }

    @Test
    @DisplayName("根对象 36 个网关方法委托到装配的承载者")
    void rootFacadeDelegatesToAssembledGateway() throws Exception {
        BattleSession session = BattleSessions.create(9603L, "Battle-9603");
        BattleNotifyGatewayImpl spy = mock(BattleNotifyGatewayImpl.class);
        Field field = BattleSession.class.getDeclaredField("notifyGateway");
        field.setAccessible(true);
        field.set(session, spy);
        // 通知句柄已改为后置 bind，spy SHALL 经其具名入口注入，不再靠替换根对象字段生效。
        BattleNotifyGatewayHandle handle =
            (BattleNotifyGatewayHandle) session.getCapabilityBundle().getNotifyGateway();
        handle.bindNotifyGateway(spy);
        Message msg = mock(Message.class);

        session.getCapabilityBundle().sendMsgToAllWatcher(1L, msg, 4001);
        session.getCapabilityBundle().getNotifyService();
        session.getCapabilityBundle().createUnitBroadcastListener(9L);
        session.getCapabilityBundle().sendStateSnapshotToWatcher(5L, null);
        session.notifySkillModelRangeEnd(3L, 7);

        verify(spy).sendMsgToAllWatcher(1L, msg, 4001);
        verify(spy).getNotifyService();
        verify(spy).createUnitBroadcastListener(9L);
        verify(spy).sendStateSnapshotToWatcher(5L, null);
        // 2 参入口保持根对象自调用，故承载者收到的是 3 参（pos=null）
        verify(spy).notifySkillModelRangeEnd(3L, 7, null);
    }

    @Test
    @DisplayName("源码锁：根对象只剩委托，承载者由装配器注入且实现完整接口")
    void sourceLockFacadeOnlyDelegates() throws IOException {
        Path root = repoRoot();
        String session = Files.readString(root.resolve(SESSION_REL), StandardCharsets.UTF_8);
        String assembler = Files.readString(root.resolve(ASSEMBLER_REL), StandardCharsets.UTF_8);
        String gatewaySource = Files.readString(root.resolve(GATEWAY_REL), StandardCharsets.UTF_8);
        String bundle = Files.readString(root.resolve(BUNDLE_REL), StandardCharsets.UTF_8);

        assertTrue(session.contains("private BattleNotifyGatewayImpl notifyGateway;"));
        assertTrue(session.contains("this.notifyGateway = assembler.notifyGateway;"));
        assertTrue(bundle.contains("notifyGateway.sendMsgToAllWatcher(objGuid, msg, msgId);"));
        assertTrue(bundle.contains("notifyGateway.sendStateSnapshotToWatcher(watcherGuid, unit);"));
        assertTrue(bundle.contains("return notifyGateway.getNotifyService();"));
        assertTrue(bundle.contains("return notifyGateway.createUnitBroadcastListener(objGuid);"));
        assertFalse(session.contains("sightSystem.sendMsgToAllWatcher(objGuid, msg, msgId);"),
            "视野广播实现体 SHALL 已迁出根对象");
        assertFalse(session.contains("actionStateSyncSystem.sendStateSnapshotToWatcher(watcherGuid, unit);"),
            "状态快照实现体 SHALL 已迁出根对象");
        assertTrue(session.contains("return battleOutbound;"), "广播 getter SHALL 保留根对象字段");
        assertTrue(session.contains("return battleUnicastOutbound;"), "单播 getter SHALL 保留根对象字段");
        assertTrue(session.contains("notifySkillModelRangeEnd(guid, uniqueId, null);"),
            "2 参重载 SHALL 保持根对象自调用");
        assertTrue(session.contains("getCapabilityBundle().notifySkillModelStartLink(guid,"),
            "B3：5 参重载 SHALL 经能力域集合转发");

        assertTrue(assembler.contains("public BattleNotifyGatewayImpl notifyGateway;"));
        assertTrue(assembler.contains("notifyGateway = new BattleNotifyGatewayImpl("));
        assertTrue(assembler.contains("seed.getBattleOutbound(), seed.getBattleUnicastOutbound());"));

        assertTrue(gatewaySource.contains("implements BattleNotifyGateway, InBattleController"));
        assertTrue(gatewaySource.contains("notifySkillModelRangeEnd(guid, uniqueId, null);"));
        assertNotNull(gatewaySource);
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
