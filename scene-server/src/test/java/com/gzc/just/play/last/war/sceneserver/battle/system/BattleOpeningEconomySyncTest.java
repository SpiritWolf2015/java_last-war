package com.gzc.just.play.last.war.sceneserver.battle.system;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleUnicastOutbound;
import com.gzc.just.play.last.war.sceneserver.battle.service.BattleServiceConsts;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleOutboundGateway;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattlePlayerRuntimeService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleUnitLookup;
import com.gzc.just.play.last.war.sceneserver.battle.world.PlayerBindingTable;
import com.gzc.just.play.last.war.sceneserver.process.PlayerRegistry;

/** 开局经济与时间同步：初始 CP / CurCP / BattleDelayTime / BattleSpanTime 与 C++ 对齐的门禁。 */
@DisplayName("开局经济与时间同步验收")
class BattleOpeningEconomySyncTest {

    private static final long RUSH_DELAY_MILLIS = 15000L;

    private static final long START_MILLIS = 1_700_000_000_000L;

    private BattleUnicastOutbound unicast;

    private BattleReconnectSnapshotService service;

    private PlayerRegistry playerRegistry;

    @BeforeEach
    void setUp() {
        unicast = mock(BattleUnicastOutbound.class);
        BattleOutboundGateway outbound = mock(BattleOutboundGateway.class);
        when(outbound.getBattleUnicastOutboundInternal()).thenReturn(unicast);
        playerRegistry = new PlayerRegistry(new PlayerBindingTable());
        playerRegistry.bindPlayerHeroObjGuid(1L, 101L);
        playerRegistry.bindPlayerHeroObjGuid(2L, 102L);
        BattlePlayerRuntimeService playerRuntimeService = mock(BattlePlayerRuntimeService.class);
        when(playerRuntimeService.getPlayerRegistry()).thenReturn(playerRegistry);
        service = new BattleReconnectSnapshotService(777L, outbound, playerRuntimeService,
            mock(BattleUnitLookup.class), null);
        service.setBattleRushDelayMillis(RUSH_DELAY_MILLIS);
    }

    @Test
    @DisplayName("defaultPersonalCpMatchesCpp：常量对齐 c_n32DefaultPerCp * 1000")
    void defaultPersonalCpMatchesCpp() {
        assertEquals(400000, BattleServiceConsts.DEFAULT_PERSONAL_CP,
            "初始 CP SHALL 为 400 * 1000，客户端 /1000 后显示 400");
    }

    @Test
    @DisplayName("initialDelayTimeToAll：开局向所有玩家下发 15 秒出门装倒计时")
    void initialDelayTimeSentToAllPlayers() throws Exception {
        service.sendInitialBattleDelayTimeToAll();

        ArgumentCaptor<byte[]> payload = ArgumentCaptor.forClass(byte[].class);
        verify(unicast, times(1)).sendToUser(eq(1L),
            eq(GSToGC.MsgID.eMsgToGCFromGS_NotifyBattleDelayTime_VALUE), payload.capture());
        verify(unicast, times(1)).sendToUser(eq(2L),
            eq(GSToGC.MsgID.eMsgToGCFromGS_NotifyBattleDelayTime_VALUE), any(byte[].class));
        GSToGC.BattleDelayTime msg = GSToGC.BattleDelayTime.parseFrom(payload.getValue());
        assertEquals(RUSH_DELAY_MILLIS, msg.getDelayTime(),
            "开局 spanTime=0，delayTime SHALL 是完整 BatmanDelay=15000");
    }

    @Test
    @DisplayName("spanTimeOnUnlock：rush 解锁瞬间广播游戏计时起点且只发一次")
    void spanTimeBroadcastOnceOnRushUnlock() throws Exception {
        service.initializeRushTiming(START_MILLIS);

        service.tickBattleRushTiming(START_MILLIS + RUSH_DELAY_MILLIS - 1);
        verify(unicast, never()).sendToUser(anyLong(),
            eq(GSToGC.MsgID.eMsgToGCFromGS_NotifyBattleSpanTime_VALUE), any(byte[].class));

        service.tickBattleRushTiming(START_MILLIS + RUSH_DELAY_MILLIS);
        ArgumentCaptor<byte[]> payload = ArgumentCaptor.forClass(byte[].class);
        verify(unicast, times(1)).sendToUser(eq(1L),
            eq(GSToGC.MsgID.eMsgToGCFromGS_NotifyBattleSpanTime_VALUE), payload.capture());
        verify(unicast, times(1)).sendToUser(eq(2L),
            eq(GSToGC.MsgID.eMsgToGCFromGS_NotifyBattleSpanTime_VALUE), any(byte[].class));
        GSToGC.BattleSpanTime msg = GSToGC.BattleSpanTime.parseFrom(payload.getValue());
        assertEquals(START_MILLIS + RUSH_DELAY_MILLIS, msg.getSpanTime(),
            "spanTime SHALL 是解锁时刻的服务器绝对毫秒，客户端据 TimeStart 从 0 计时");

        service.tickBattleRushTiming(START_MILLIS + RUSH_DELAY_MILLIS + 100);
        verify(unicast, times(1)).sendToUser(eq(1L),
            eq(GSToGC.MsgID.eMsgToGCFromGS_NotifyBattleSpanTime_VALUE), any(byte[].class));
    }

    @Test
    @DisplayName("bootstrapSyncsEconomy：建战入场初始化 CP、下发 CurCP 与开局倒计时")
    void bootstrapInitializesHeroCpAndSendsCurCp() throws IOException {
        String source =
            read("scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/process/BattleService.java");
        assertTrue(
            source.contains(
                "context.gameUnitWriteAccess().setPersonalCp(heroUnit, BattleServiceConsts.DEFAULT_PERSONAL_CP)"),
            "入场英雄 SHALL 初始化个人 CP，否则购买恒被拒");
        assertTrue(source.contains("processHeroQueryDao.queryPersonalCp(heroUnit)")
            && source.contains("processHeroQueryDao.queryTeamCp(heroUnit)"),
            "SHALL 对齐 C++ SyncCpToCl 下发 CurCP(49)");
        assertTrue(source.contains("context.reconnectSnapshotService().sendInitialBattleDelayTimeToAll()"),
            "SHALL 对齐 C++ SyncBattleDelayTime(piUser) 开局下发倒计时");
    }

    @Test
    @DisplayName("rushTimingTickWired：tick 分发 → facade → 生命周期编排全链路接线")
    void rushTimingTickWiredThroughDispatcher() throws IOException {
        String dispatcher = read(
            "scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/manager/BattleTickDispatcher.java");
        assertTrue(dispatcher.contains("rushTimingService.tickBattleRushTiming(nowMillis)"),
            "dispatcher SHALL 承载 rush timing tick");
        assertTrue(dispatcher.contains("BattlePassiveTickSystem passiveTickSystem,")
            && dispatcher.contains("BattleSpawnSystem spawnSystem,")
            && dispatcher.contains("BattleSightTickSystem sightTickSystem,")
            && dispatcher.contains("BattleReconnectSnapshotService rushTimingService"),
            "dispatcher SHALL 经 @Inject 构造器由图显式接收各 tick 承载者");
        String assembler = read(
            "scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/di/BattleGraphInitializer.java");
        assertTrue(assembler.contains("this.tickDispatcher = tickDispatcher;"),
            "初始化阶段 SHALL 持有图构造的 dispatcher");
        assertTrue(dispatcher.contains("dispatchRushTimingTick(nowMillis);"),
            "dispatcher SHALL 在 dispatchAllPhaseTicks 中承载 rush timing tick");
        String coordinator = read(
            "scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/manager/BattleLifecycleCoordinator.java");
        assertTrue(coordinator.contains("tickDispatcher.dispatchAllPhaseTicks(nowMillis, deltaMillis)"),
            "生命周期编排 SHALL 在 IN_PROGRESS tick 中一次驱动全部 phase");
    }

    private static String read(String relative) throws IOException {
        return Files.readString(repoRoot().resolve(relative), StandardCharsets.UTF_8);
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
