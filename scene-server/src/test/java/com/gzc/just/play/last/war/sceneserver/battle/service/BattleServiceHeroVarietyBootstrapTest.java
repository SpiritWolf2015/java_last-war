package com.gzc.just.play.last.war.sceneserver.battle.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import io.netty.channel.Channel;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;
import com.gzc.just.play.last.war.protobuf.ss.sstogs.SSToGS;
import com.gzc.just.play.last.war.sceneserver.battle.entry.BattleEntryConsts;
import com.gzc.just.play.last.war.sceneserver.battle.entry.BattleHeroTypeAssigner;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.manager.UserNetSnapshot;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleInfo;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleUserInfo;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleInfoServices;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleMathService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleUserInfoServices;
import com.gzc.just.play.last.war.sceneserver.battle.system.HeroServices;
import com.gzc.just.play.last.war.sceneserver.battle.system.UserNetInfoService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleCapabilityBundle;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattlePhaseContextAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleValueFactoryServices;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameUnitTableDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameUnitWriteDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.SkillStateAccessImpl;
import com.gzc.just.play.last.war.sceneserver.config.HeroBirthConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.UnitConfigManager;
import com.gzc.just.play.last.war.sceneserver.gameobject.factory.BattleUnitFactory;
import com.gzc.just.play.last.war.sceneserver.gs.GateServerInfo;
import com.gzc.just.play.last.war.sceneserver.gs.GateServerManager;
import com.gzc.just.play.last.war.sceneserver.process.BattleService;
import com.gzc.just.play.last.war.sceneserver.process.EnhancedBattleSessionManager;
import com.gzc.just.play.last.war.sceneserver.process.ImmediateCommandAnswer;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessBattleInfoQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessBattleStateQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessBattleUserInfoQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessHeroQueryDao;

/**
 * battle-hero-variety 接入点的回归（change: add-bootstrap-hero-variety-tests）。
 *
 * 背景：BattleHeroTypeAssigner 只有分配器自身的单测（BattleHeroTypeAssignerTest），
 * 而 BattleServiceHeroAppearNotifyTest 直接 new BattleService() 后 heroTypeAssigner 保持 null，
 * 真正对外可见的行为（6 个英雄互不相同）从没被断言过。一旦接入点回归（注入失败 / seed 传错 /
 * OB 下标错位），分配器单测仍全绿。
 *
 * 本类沿用 BattleServiceHeroAppearNotifyTest 的反射装配，把 assigner 注入后再跑 bootstrap，
 * 并断言真实下发到 Gate 的 GOAppear（bootstrap 内部吞异常，只验“没抛异常”会漏）。
 */
@DisplayName("BattleService：英雄差异化分配的接入点（BattleService + BattleHeroTypeAssigner）")
class BattleServiceHeroVarietyBootstrapTest {

    private static final long BATTLE_ID = 1792915673104L;

    private static final int MAP_ID = 1001;

    private static final long REAL_USER_ID = 1L;

    private static final long AI_GUID_BASE = 900_000_000L;

    private static final long SESSION_SEED = 20261026L;

    /** 机器人可选英雄池区间（C++ GetRobotUseHeroVec 等价物：eOT 10000~15000）。 */
    private static final int POOL_EOT_MIN = 10000;

    private static final int POOL_EOT_MAX = 15000;

    /** 测试用替身：只改英雄池口径，其余沿用真实 UnitConfigManager（禁止静态 getInstance 调用）。 */
    private static final class StubUnitConfigManager extends UnitConfigManager {

        private final List<Integer> pool;

        private StubUnitConfigManager(List<Integer> pool) {
            this.pool = pool;
        }

        @Override
        public List<Integer> getRobotChooseHeroList() {
            return pool;
        }
    }

    /** 记录型 assigner：捕获接入点实际传入的 seed，分配逻辑仍走真实的 super。 */
    private static final class RecordingAssigner extends BattleHeroTypeAssigner {

        private long capturedSeed = Long.MIN_VALUE;

        private int[] lastResult;

        private RecordingAssigner(UnitConfigManager unitConfigManager) {
            super(unitConfigManager, new com.gzc.just.play.last.war.sceneserver.config.UserHeroConfigManager(),
                BattleUserInfoServices.SERVICE);
        }

        @Override
        public int[] assign(long seed, List<BattleUserInfo> users, Integer mapId) {
            capturedSeed = seed;
            lastResult = super.assign(seed, users, mapId);
            return lastResult;
        }
    }

    private static List<Integer> poolOf(int size) {
        List<Integer> pool = new ArrayList<>();
        for (int i = 0; i < size; i++) {
            pool.add(10001 + i);
        }
        return pool;
    }

    private static BattleHeroTypeAssigner assigner() {
        return new BattleHeroTypeAssigner(new StubUnitConfigManager(poolOf(22)),
            new com.gzc.just.play.last.war.sceneserver.config.UserHeroConfigManager(), BattleUserInfoServices.SERVICE);
    }

    private static void setField(Object target, String fieldName, Object value) {
        try {
            Field f = target.getClass().getDeclaredField(fieldName);
            f.setAccessible(true);
            f.set(target, value);
        } catch (Exception e) {
            throw new RuntimeException("Failed to set field: " + fieldName, e);
        }
    }

    private static BattlePhaseContextAccess contextFor(EnhancedBattleSessionManager mgr) {
        BattlePhaseContextAccess context = mock(BattlePhaseContextAccess.class);
        lenient().when(context.gameUnitWriteAccess()).thenReturn(new GameUnitWriteDao(
            new SkillStateAccessImpl()));
        lenient().when(context.gameUnitTableAccess()).thenReturn(new GameUnitTableDao());
        BattleSession session = mgr.getBattleSession(BATTLE_ID);
        if (session != null) {
            var bundle = session.getCapabilityBundle();
            long seed = session.getRandomSeed();
            var snapshot = session.getReconnectSnapshotService();
            var npcManager = session.getMapNpcManager();
            lenient().when(context.capabilityBundle()).thenReturn(bundle);
            lenient().when(context.getRandomSeed()).thenReturn(seed);
            lenient().when(context.reconnectSnapshotService()).thenReturn(snapshot);
            lenient().when(context.mapNpcManager()).thenReturn(npcManager);
        }
        return context;
    }

    private static void invokeBootstrap(BattleService svc, BattleInfo battle,
        EnhancedBattleSessionManager mgr) {
        BattlePhaseContextAccess context = contextFor(mgr);
        try {
            Method m = BattleService.class.getDeclaredMethod("bootstrapBattleWorldIfNeeded",
                BattleInfo.class, String.class, BattlePhaseContextAccess.class);
            m.setAccessible(true);
            m.invoke(svc, battle, "test", context);
        } catch (Exception e) {
            throw new RuntimeException("Failed to invoke bootstrapBattleWorldIfNeeded", e);
        }
    }

    /** 构造 6 人战斗：真人占 1 号座位，其余 5 个 AI 补位。 */
    private static BattleInfo buildBattle() {
        BattleInfo battle = new BattleInfo();
        battle.setBattleId(BATTLE_ID);
        BattleInfoServices.SERVICE.setMapId(battle, MAP_ID);

        addUser(battle, REAL_USER_ID, 1, 1, false);
        for (int seat = 2; seat <= 6; seat++) {
            addUser(battle, AI_GUID_BASE + seat, seat, seat <= 3 ? 1 : 2, false);
        }
        return battle;
    }

    private static BattleInfo buildBattleWithObserver(int observerSeat) {
        BattleInfo battle = new BattleInfo();
        battle.setBattleId(BATTLE_ID);
        BattleInfoServices.SERVICE.setMapId(battle, MAP_ID);

        for (int seat = 1; seat <= 6; seat++) {
            long userId = (seat == 1) ? REAL_USER_ID : (AI_GUID_BASE + seat);
            addUser(battle, userId, seat, seat <= 3 ? 1 : 2, seat == observerSeat);
        }
        return battle;
    }

    private static void addUser(BattleInfo battle, long userId, int seat, int teamId, boolean observer) {
        BattleUserInfo u = new BattleUserInfo();
        u.setBattleId(BATTLE_ID);
        u.setUserId(userId);
        BattleUserInfoServices.SERVICE.setPosition(u, seat);
        u.setTeamId(teamId);
        BattleUserInfoServices.SERVICE.setIsObserver(u, observer);
        u.setNickname(seat == 1 ? "Player_1" : ("AI-" + seat));
        battle.getPlayerInfos().put(userId, u);
    }

    /**
     * 装配 BattleService：真人挂到 gsid=1 的 Gate 上，AI 没有真实连接。
     *
     * @param assigner null 表示模拟可选依赖未注入（原有 10001 兜底语义）
     * @param session  null 表示模拟该战斗还没有 BattleSession
     */
    private static BattleService buildService(BattleInfo battle, EnhancedBattleSessionManager mgr,
        GateServerManager gateServerManager,
        BattleHeroTypeAssigner assigner, BattleSession session) {
        BattleService svc = new BattleService();
        setField(svc, "enhancedBattleSessionManager", mgr);
        setField(svc, "heroServiceAccess", HeroServices.SERVICE);
        setField(svc, "battleValueFactoryAccess", BattleValueFactoryServices.DAO);
        setField(svc, "battleUserInfoAccess", BattleUserInfoServices.SERVICE);
        setField(svc, "battleInfoAccess", BattleInfoServices.SERVICE);
        setField(svc, "userNetInfoService", new UserNetInfoService());
        lenient().when(mgr.submitGlobalCommand(any()))
            .thenAnswer(new ImmediateCommandAnswer());
        setField(svc, "gateServerManager", gateServerManager);
        setField(svc, "processBattleUserInfoQueryDao", new ProcessBattleUserInfoQueryDao());
        setField(svc, "processBattleStateQueryDao", new ProcessBattleStateQueryDao());
        setField(svc, "battleMathService", new BattleMathService(BattleValueFactoryServices.DAO));
        setField(svc, "processHeroQueryDao", new ProcessHeroQueryDao());
        setField(svc, "processBattleInfoQueryDao", new ProcessBattleInfoQueryDao());
        // 无容器场景：进程级单例由用例显式构造后注入（禁止手写单例/字段兜底）
        setField(svc, "heroBirthConfig", new HeroBirthConfigManager());
        if (assigner != null) {
            setField(svc, "heroTypeAssigner", assigner);
        }

        when(mgr.getBattleSession(BATTLE_ID)).thenReturn(session);
        when(mgr.queryUserNetSnapshot(anyLong())).thenReturn(null);
        when(mgr.queryUserNetSnapshotInOwnerThread(anyLong())).thenReturn(null);
        when(mgr.queryUserNetSnapshot(eq(REAL_USER_ID))).thenReturn(new UserNetSnapshot(1, 1001));
        when(mgr.queryUserNetSnapshotInOwnerThread(eq(REAL_USER_ID))).thenReturn(new UserNetSnapshot(1, 1001));

        GateServerInfo gsInfo = mock(GateServerInfo.class);
        Channel channel = mock(Channel.class);
        when(channel.isActive()).thenReturn(true);
        when(gsInfo.getChannel()).thenReturn(channel);
        lenient().when(mgr.getGateServerInOwnerThread(anyInt())).thenAnswer(
            inv -> gateServerManager.getGateServer(inv.getArgument(0)));
        org.mockito.Mockito.doAnswer(inv -> {
            gateServerManager.sendToGateServer(inv.getArgument(0), inv.getArgument(1), inv.getArgument(2));
            return null;
        }).when(mgr).sendToGateServerInOwnerThread(any(io.netty.channel.Channel.class), anyInt(),
            any(byte[].class));
        when(gateServerManager.getGateServer(1)).thenReturn(gsInfo);

        return svc;
    }

    private static BattleSession mockSession() {
        BattleSession session = mock(BattleSession.class, RETURNS_DEEP_STUBS);
        BattleCapabilityBundle bundle = session.getCapabilityBundle();
        lenient().when(bundle.getUnitFactory())
            .thenReturn(new BattleUnitFactory(bundle, BattleValueFactoryServices.DAO));
        when(session.getRandomSeed()).thenReturn(SESSION_SEED);
        return session;
    }

    private static GSToGC.GOAppear captureGoAppear(GateServerManager gateServerManager) {
        ArgumentCaptor<byte[]> payload = ArgumentCaptor.forClass(byte[].class);
        verify(gateServerManager, atLeastOnce()).sendToGateServer(any(Channel.class), anyInt(), payload.capture());

        for (byte[] bytes : payload.getAllValues()) {
            SSToGS.OrderPostToGC order;
            try {
                order = SSToGS.OrderPostToGC.parseFrom(bytes);
            } catch (Exception e) {
                continue;
            }
            if (order.getOthermsgid() != GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectAppear_VALUE) {
                continue;
            }
            byte[] body = order.getOthermsg().getBytes(StandardCharsets.ISO_8859_1);
            try {
                return GSToGC.GOAppear.parseFrom(body);
            } catch (Exception e) {
                return null;
            }
        }
        return null;
    }

    private static List<Integer> objTypeIdsOf(GSToGC.GOAppear appear) {
        List<Integer> ids = new ArrayList<>();
        for (GSToGC.GOAppear.AppearInfo info : appear.getInfoList()) {
            ids.add(info.getObjTypeId());
        }
        return ids;
    }

    private static void assertDistinctInPool(List<Integer> ids) {
        for (int id : ids) {
            assertTrue(id >= POOL_EOT_MIN && id <= POOL_EOT_MAX,
                "obj_type_id SHALL 落在机器人可选英雄池区间，实际=" + id);
        }
        assertEquals(ids.size(), new HashSet<>(ids).size(),
            "接入点 SHALL 把分配结果落到 GOAppear：obj_type_id 应两两不同，实际=" + ids);
    }

    @Test
    @DisplayName("装配 assigner 后 bootstrap：6 个 obj_type_id 两两不同且在英雄池区间内")
    void bootstrap_withAssigner_goAppearObjTypeIdsAreDistinct() {
        BattleInfo battle = buildBattle();
        EnhancedBattleSessionManager mgr = mock(EnhancedBattleSessionManager.class);
        GateServerManager gateServerManager = mock(GateServerManager.class);
        BattleService svc = buildService(battle, mgr, gateServerManager, assigner(), mockSession());

        invokeBootstrap(svc, battle, mgr);

        GSToGC.GOAppear appear = captureGoAppear(gateServerManager);
        assertNotNull(appear, "bootstrap SHALL 下发 GOAppear");
        assertEquals(6, appear.getInfoCount(), "真人 1 + AI 5 = 6 个英雄");
        assertDistinctInPool(objTypeIdsOf(appear));
    }

    @Test
    @DisplayName("assigner 未装配（required=false 未命中）：保持原有 10001 兜底，不抛异常")
    void bootstrap_assignerAbsent_keepsLegacyFallback10001() {
        BattleInfo battle = buildBattle();
        EnhancedBattleSessionManager mgr = mock(EnhancedBattleSessionManager.class);
        GateServerManager gateServerManager = mock(GateServerManager.class);
        BattleService svc = buildService(battle, mgr, gateServerManager, null, mockSession());

        invokeBootstrap(svc, battle, mgr);

        GSToGC.GOAppear appear = captureGoAppear(gateServerManager);
        assertNotNull(appear, "assigner 缺失时 SHALL 仍然下发开局的 GOAppear");
        assertEquals(6, appear.getInfoCount());
        for (GSToGC.GOAppear.AppearInfo info : appear.getInfoList()) {
            assertEquals(BattleEntryConsts.DEFAULT_HERO_TYPE_ID, info.getObjTypeId(),
                "assigner 未装配时 SHALL 回退地图默认英雄 10001");
        }
    }

    @Test
    @DisplayName("传给 assign 的 seed 来自 session 的随机种子")
    void bootstrap_usesSessionRandomSeedAsSeed() {
        BattleInfo battle = buildBattle();
        EnhancedBattleSessionManager mgr = mock(EnhancedBattleSessionManager.class);
        GateServerManager gateServerManager = mock(GateServerManager.class);
        RecordingAssigner assigner = new RecordingAssigner(new StubUnitConfigManager(poolOf(22)));
        BattleSession session = mockSession();
        BattleService svc = buildService(battle, mgr, gateServerManager, assigner, session);

        invokeBootstrap(svc, battle, mgr);

        assertEquals(SESSION_SEED, assigner.capturedSeed,
            "seed SHALL 取 session 的随机种子，否则同场战斗不可复现");

        GSToGC.GOAppear appear = captureGoAppear(gateServerManager);
        assertNotNull(appear, "SHALL 下发 GOAppear");
        assertEquals(6, appear.getInfoCount());
        assertDistinctInPool(objTypeIdsOf(appear));
    }

    @Test
    @DisplayName("OB 位不占用分配座位：不出现在 GOAppear，也不消耗英雄池")
    void bootstrap_observerSeat_skipped() {
        int observerSeat = 6;
        BattleInfo battle = buildBattleWithObserver(observerSeat);
        EnhancedBattleSessionManager mgr = mock(EnhancedBattleSessionManager.class);
        GateServerManager gateServerManager = mock(GateServerManager.class);
        RecordingAssigner assigner = new RecordingAssigner(new StubUnitConfigManager(poolOf(22)));
        BattleSession session = mockSession();
        BattleService svc = buildService(battle, mgr, gateServerManager, assigner, session);

        invokeBootstrap(svc, battle, mgr);

        // sortedUsers 按座位号升序，OB 在最后一个下标；分配器 SHALL 给它填 0（调用方 continue 跳过）
        assertEquals(0, assigner.lastResult[observerSeat - 1],
            "OB 位 SHALL 在分配结果里填 0，实际=" + Arrays.toString(assigner.lastResult));

        GSToGC.GOAppear appear = captureGoAppear(gateServerManager);
        assertNotNull(appear);
        assertEquals(5, appear.getInfoCount(), "OB 位 SHALL NOT 出现在 GOAppear");

        long observerUserId = AI_GUID_BASE + observerSeat;
        Set<Long> masterGuids = new HashSet<>();
        for (GSToGC.GOAppear.AppearInfo info : appear.getInfoList()) {
            masterGuids.add(info.getMasterguid());
        }
        assertTrue(!masterGuids.contains(observerUserId), "OB SHALL NOT 拥有可控英雄");
        assertDistinctInPool(objTypeIdsOf(appear));

        verify(session.getCapabilityBundle()).bindPlayerHeroObjGuid(observerUserId, 0L);
        verify(session.getCapabilityBundle()).setPlayerObserver(observerUserId, true);
    }
}
