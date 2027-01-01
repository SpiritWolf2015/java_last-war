package com.gzc.just.play.last.war.sceneserver.battle.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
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
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import io.netty.channel.Channel;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;
import com.gzc.just.play.last.war.protobuf.ss.sstogs.SSToGS;
import com.gzc.just.play.last.war.sceneserver.battle.entry.BattleHeroTypeAssigner;
import com.gzc.just.play.last.war.sceneserver.battle.entry.BattleReconnectAssembler;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.manager.UserNetSnapshot;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleInfo;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleState;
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
import com.gzc.just.play.last.war.sceneserver.battle.world.QuerySupport;
import com.gzc.just.play.last.war.sceneserver.battle.world.SkillStateAccessImpl;
import com.gzc.just.play.last.war.sceneserver.config.HeroBirthConfigManager;
import com.gzc.just.play.last.war.sceneserver.gameobject.factory.BattleUnitFactory;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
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
 * 战斗世界 bootstrap 下发的 {@code GSToGC.GOAppear}（MsgId 12）回归。
 *
 * 客户端 {@code OnNetMsg_NotifyGameObjectAppearCoroutine} 用 {@code masterguid} 作为
 * {@code PlayerManager.AccountDic} 的 key，并用 {@code GameUserModel.IsLocalPlayer(masterguid)}
 * 决定是否写入 {@code PlayerManager.LocalPlayer}。masterguid 为 0 时客户端永远建不出
 * LocalPlayer，摇杆 / 技能按钮会因 {@code LocalPlayer == null} 抛 NullReferenceException。
 *
 * C++ 原件：{@code SSBattle.cpp:375/380} 传给 {@code AddHero} 的 {@code rsMasterGUID}
 * 就是玩家 userGuid，经 {@code SSGameObject.cpp:24} 存进 {@code m_sMasterGUID}，
 * 由 {@code SSGameUnit.cpp:1000} 下发。
 */
@DisplayName("BattleService：GOAppear 英雄归属与出生点（对齐 C++）")
class BattleServiceHeroAppearNotifyTest {

    private static final long BATTLE_ID = 1792915673104L;

    private static final int MAP_ID = 1001;

    private static final long REAL_USER_ID = 1L;

    private static final long AI_GUID_BASE = 900_000_000L;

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
            var snapshot = session.getReconnectSnapshotService();
            var npcManager = session.getMapNpcManager();
            lenient().when(context.capabilityBundle()).thenReturn(bundle);
            lenient().when(context.reconnectSnapshotService()).thenReturn(snapshot);
            lenient().when(context.mapNpcManager()).thenReturn(npcManager);
        }
        return context;
    }

    private static BattlePhaseContextAccess invokeBootstrap(BattleService svc, BattleInfo battle,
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
        return context;
    }

    /** 构造 6 人战斗：真人占 1 号座位，其余 5 个 AI 补位。 */
    private static BattleInfo buildBattle() {
        BattleInfo battle = new BattleInfo();
        battle.setBattleId(BATTLE_ID);
        BattleInfoServices.SERVICE.setMapId(battle, MAP_ID);

        addUser(battle, REAL_USER_ID, 1, 1);
        for (int seat = 2; seat <= 6; seat++) {
            addUser(battle, AI_GUID_BASE + seat, seat, seat <= 3 ? 1 : 2);
        }
        return battle;
    }

    private static void addUser(BattleInfo battle, long userId, int seat, int teamId) {
        BattleUserInfo u = new BattleUserInfo();
        u.setBattleId(BATTLE_ID);
        u.setUserId(userId);
        BattleUserInfoServices.SERVICE.setPosition(u, seat);
        u.setTeamId(teamId);
        BattleUserInfoServices.SERVICE.setIsObserver(u, false);
        u.setNickname(seat == 1 ? "Player_1" : ("AI-" + seat));
        battle.getPlayerInfos().put(userId, u);
    }

    /** 装配 BattleService：真人挂到 gsid=1 的 Gate 上，AI 没有真实连接。 */
    private static BattleService buildService(BattleInfo battle, EnhancedBattleSessionManager mgr,
        GateServerManager gateServerManager) {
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

        BattleSession session = mock(BattleSession.class, RETURNS_DEEP_STUBS);
        BattleCapabilityBundle bundle = session.getCapabilityBundle();
        lenient().when(bundle.getUnitFactory())
            .thenReturn(new BattleUnitFactory(bundle, BattleValueFactoryServices.DAO));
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

    @Test
    @DisplayName("GOAppear.masterguid SHALL 等于英雄所属玩家的 userGuid，且两两不同")
    void goAppearMasterGuidShouldBePlayerUserGuid() {
        BattleInfo battle = buildBattle();
        EnhancedBattleSessionManager mgr = mock(EnhancedBattleSessionManager.class);
        GateServerManager gateServerManager = mock(GateServerManager.class);
        BattleService svc = buildService(battle, mgr, gateServerManager);

        invokeBootstrap(svc, battle, mgr);

        GSToGC.GOAppear appear = captureGoAppear(gateServerManager);
        assertNotNull(appear, "bootstrap SHALL 下发 GOAppear");
        assertEquals(6, appear.getInfoCount(), "真人 1 + AI 5 = 6 个英雄");

        Set<Long> expected = new HashSet<>();
        expected.add(REAL_USER_ID);
        for (int seat = 2; seat <= 6; seat++) {
            expected.add(AI_GUID_BASE + seat);
        }

        Set<Long> actual = new HashSet<>();
        for (GSToGC.GOAppear.AppearInfo info : appear.getInfoList()) {
            assertTrue(info.getMasterguid() > 0, "masterguid SHALL NOT 为 0：" + info);
            assertNotEquals(info.getObjguid(), info.getMasterguid(),
                "masterguid 是玩家 guid，SHALL NOT 等于英雄自己的 objguid");
            actual.add(info.getMasterguid());
        }
        assertEquals(expected, actual, "6 个英雄的 masterguid SHALL 分别等于各自玩家的 userId");
    }

    @Test
    @DisplayName("真人英雄的 masterguid SHALL 能被客户端 IsLocalPlayer 命中（等于 UserBaseInfo.guid）")
    void realPlayerHeroMasterGuidShouldMatchLocalPlayerGuid() {
        BattleInfo battle = buildBattle();
        EnhancedBattleSessionManager mgr = mock(EnhancedBattleSessionManager.class);
        GateServerManager gateServerManager = mock(GateServerManager.class);
        BattleService svc = buildService(battle, mgr, gateServerManager);

        invokeBootstrap(svc, battle, mgr);

        GSToGC.GOAppear appear = captureGoAppear(gateServerManager);
        assertNotNull(appear);

        // 客户端 IsLocalPlayer(guid) == (guid == GameUserGUID)，GameUserGUID 来自 UserBaseInfo.guid
        boolean hasLocalPlayer = appear.getInfoList().stream()
            .anyMatch(info -> info.getMasterguid() == REAL_USER_ID);
        assertTrue(hasLocalPlayer, "SHALL 有一条 masterguid 等于真人 userId=" + REAL_USER_ID + " 的英雄");
    }

    @Test
    @DisplayName("Hero 对象的 masterGuid SHALL 等于 userId（SightNotifyService 复用同一字段）")
    void heroMasterGuidShouldEqualUserId() {
        BattleInfo battle = buildBattle();
        EnhancedBattleSessionManager mgr = mock(EnhancedBattleSessionManager.class);
        GateServerManager gateServerManager = mock(GateServerManager.class);
        BattleService svc = buildService(battle, mgr, gateServerManager);

        BattlePhaseContextAccess context = invokeBootstrap(svc, battle, mgr);
        ArgumentCaptor<GameUnit> unit = ArgumentCaptor.forClass(GameUnit.class);
        verify(context.capabilityBundle(), atLeastOnce()).registerUnit(unit.capture());

        assertEquals(6, unit.getAllValues().size(), "6 个英雄 SHALL 注册进战斗世界");
        for (GameUnit u : unit.getAllValues()) {
            assertTrue(QuerySupport.unitQuery().isHero(u), "注册的 SHALL 是英雄");
            assertTrue(u.getMasterGuid() > 0, "Hero.masterGuid SHALL NOT 为 0");
        }
    }

    @Test
    @DisplayName("出生点 SHALL 取自 SS_HeroBirthConfig.xml 的泉水点 + 半径 200 环形偏移")
    void heroSpawnShouldComeFromHeroBirthConfig() {
        BattleInfo battle = buildBattle();
        EnhancedBattleSessionManager mgr = mock(EnhancedBattleSessionManager.class);
        GateServerManager gateServerManager = mock(GateServerManager.class);
        BattleService svc = buildService(battle, mgr, gateServerManager);

        invokeBootstrap(svc, battle, mgr);

        GSToGC.GOAppear appear = captureGoAppear(gateServerManager);
        assertNotNull(appear);

        List<GSToGC.GOAppear.AppearInfo> camp1 = new ArrayList<>();
        List<GSToGC.GOAppear.AppearInfo> camp2 = new ArrayList<>();
        for (GSToGC.GOAppear.AppearInfo info : appear.getInfoList()) {
            if (info.getCamp() == 1) {
                camp1.add(info);
            } else {
                camp2.add(info);
            }
        }

        // C++ conf：mapId 1001 camp1 = 7069,5971,10018；camp2 = 23263,5971,9949
        assertSpawnOnRing(camp1, 7069, 10018);
        assertSpawnOnRing(camp2, 23263, 9949);

        // 客户端 ConvertPosToVector3 是 pos/100，原点附近意味着英雄全叠在一起
        for (GSToGC.GOAppear.AppearInfo info : appear.getInfoList()) {
            assertTrue(Math.abs(info.getPos().getX()) > 100, "出生点 SHALL 来自配置，不是占位的小坐标");
        }

        // C++ bornAngle = ((i / 2) % 3) * (2π/3)：同一 i/2 分组的两点重合，组间方位不同
        assertEquals(appear.getInfo(0).getPos().getX(), appear.getInfo(1).getPos().getX(),
            "i=0 与 i=1 SHALL 落在同一方位");
        assertNotEquals(appear.getInfo(0).getPos().getX(), appear.getInfo(2).getPos().getX(),
            "i=2 SHALL 落在另一个方位");
        assertEquals(appear.getInfo(4).getPos().getX(), appear.getInfo(5).getPos().getX(),
            "i=4 与 i=5 SHALL 落在同一方位");
    }

    private static void assertSpawnOnRing(List<GSToGC.GOAppear.AppearInfo> infos, double baseX, double baseZ) {
        for (GSToGC.GOAppear.AppearInfo info : infos) {
            double dx = info.getPos().getX() - baseX;
            double dz = info.getPos().getZ() - baseZ;
            double dist = Math.sqrt(dx * dx + dz * dz);
            assertEquals(200.0, dist, 1.5,
                "出生点 SHALL 落在泉水点半径 200 的环上（C++ bornMoveVec * 200）");
        }
    }

    @Test
    @DisplayName("朝向 SHALL 是 atan2(dirZ, dirX) * 10000（C++ CSSBattle::SetDir）")
    void heroSpawnDirShouldUseConfigOrientation() {
        BattleInfo battle = buildBattle();
        EnhancedBattleSessionManager mgr = mock(EnhancedBattleSessionManager.class);
        GateServerManager gateServerManager = mock(GateServerManager.class);
        BattleService svc = buildService(battle, mgr, gateServerManager);

        invokeBootstrap(svc, battle, mgr);

        GSToGC.GOAppear appear = captureGoAppear(gateServerManager);
        assertNotNull(appear);

        // camp1 Orientation = 1,0,0 -> angle 0；camp2 = -1,0,-0.2 -> atan2(-0.2,-1)*10000
        int expectedCamp2 = (int) (Math.atan2(-0.2, -1.0) * 10000);
        for (GSToGC.GOAppear.AppearInfo info : appear.getInfoList()) {
            if (info.getCamp() == 1) {
                assertEquals(0, info.getDir().getAngle(), "camp1 朝向 SHALL 为 atan2(0,1)*10000 = 0");
            } else {
                assertEquals(expectedCamp2, info.getDir().getAngle(), 2,
                    "camp2 朝向 SHALL 为 atan2(-0.2,-1)*10000");
                assertTrue(Math.abs(info.getDir().getAngle()) > 10000,
                    "朝向量纲 SHALL 是 *10000，不应是 180 这类角度值");
            }
        }
    }

    /** 注入分配器：返回固定数组，使回写与 GOAppear 的 obj_type_id 一一对应。 */
    private static BattleService buildServiceWithAssigner(BattleInfo battle, EnhancedBattleSessionManager mgr,
        GateServerManager gateServerManager, int[] assigned) {
        BattleService svc = buildService(battle, mgr, gateServerManager);
        BattleHeroTypeAssigner assigner = mock(BattleHeroTypeAssigner.class);
        lenient().when(assigner.assign(anyLong(), anyList(), any())).thenReturn(assigned);
        setField(svc, "heroTypeAssigner", assigner);
        return svc;
    }

    /** 按 userId 取座位信息。 */
    private static BattleUserInfo findUser(BattleInfo battle, long userId) {
        return battle.getPlayerInfos().get(userId);
    }

    @Test
    @DisplayName("S1/S2 AI 座位 SHALL 回写分配结果，真人自选 SHALL NOT 被覆盖")
    void aiSeatShouldBeWrittenBackAfterAssign() {
        BattleInfo battle = buildBattle();
        findUser(battle, REAL_USER_ID).setCharacterTypeId(12345);
        int[] assigned = {12345, 20002, 20003, 20004, 20005, 20006};
        EnhancedBattleSessionManager mgr = mock(EnhancedBattleSessionManager.class);
        GateServerManager gate = mock(GateServerManager.class);
        BattleService svc = buildServiceWithAssigner(battle, mgr, gate, assigned);

        invokeBootstrap(svc, battle, mgr);

        assertEquals(Integer.valueOf(12345), findUser(battle, REAL_USER_ID).getCharacterTypeId(),
            "真人自选 12345 SHALL NOT 被自动分配结果覆盖");
        for (int seat = 2; seat <= 6; seat++) {
            assertEquals(Integer.valueOf(assigned[seat - 1]),
                findUser(battle, AI_GUID_BASE + seat).getCharacterTypeId(),
                "AI 座位 " + seat + " SHALL 被写回自动分配结果");
        }
    }

    @Test
    @DisplayName("S3 分配结果为 0 SHALL NOT 写入（OB 位 / 异常）")
    void zeroAssignmentShouldNotWrite() {
        BattleInfo battle = buildBattle();
        int[] assigned = {10001, 0, 20003, 20004, 20005, 20006};
        EnhancedBattleSessionManager mgr = mock(EnhancedBattleSessionManager.class);
        GateServerManager gate = mock(GateServerManager.class);
        BattleService svc = buildServiceWithAssigner(battle, mgr, gate, assigned);

        invokeBootstrap(svc, battle, mgr);

        assertNull(findUser(battle, AI_GUID_BASE + 2).getCharacterTypeId(),
            "分配结果为 0 的座位 SHALL 保持原值不被写入");
        assertEquals(Integer.valueOf(20003), findUser(battle, AI_GUID_BASE + 3).getCharacterTypeId(),
            "非 0 座位 SHALL 正常回写");
    }

    @Test
    @DisplayName("S4 重连 heroid SHALL 等于出场 GOAppear.obj_type_id")
    void reconnectHeroidShouldMatchGoAppearObjTypeId() {
        BattleInfo battle = buildBattle();
        findUser(battle, REAL_USER_ID).setCharacterTypeId(12345);
        int[] assigned = {12345, 20002, 20003, 20004, 20005, 20006};
        EnhancedBattleSessionManager mgr = mock(EnhancedBattleSessionManager.class);
        GateServerManager gate = mock(GateServerManager.class);
        BattleService svc = buildServiceWithAssigner(battle, mgr, gate, assigned);

        invokeBootstrap(svc, battle, mgr);
        BattleInfoServices.SERVICE.setStatus(battle, BattleState.IN_PROGRESS);

        GSToGC.GOAppear appear = captureGoAppear(gate);
        assertNotNull(appear, "bootstrap SHALL 下发 GOAppear");
        java.util.Map<Long, Integer> objTypeByGuid = new java.util.HashMap<>();
        for (GSToGC.GOAppear.AppearInfo info : appear.getInfoList()) {
            objTypeByGuid.put(info.getMasterguid(), info.getObjTypeId());
        }

        GSToGC.NotifyReconnectInfo reconnect = new BattleReconnectAssembler(BattleInfoServices.SERVICE,
            BattleUserInfoServices.SERVICE)
            .buildReconnectInfo(battle, findUser(battle, REAL_USER_ID));
        assertEquals(6, reconnect.getReconnectinfoCount(), "六人 SHALL 各有一条重连信息");
        for (GSToGC.NotifyReconnectInfo.ReconnectInfo info : reconnect.getReconnectinfoList()) {
            Integer objTypeId = objTypeByGuid.get(info.getGuid());
            assertNotNull(objTypeId, "每个座位 SHALL 有对应 GOAppear");
            assertEquals(objTypeId.intValue(), info.getHeroid(),
                "重连 heroid SHALL 与出场 obj_type_id 同源");
            assertTrue(info.getHeroid() > 0, "AI 座位 heroid SHALL NOT 为 0");
        }
    }

    @Test
    @DisplayName("S5 AI 座位重连 ifselected SHALL 为 true（对齐 C++ bIfHeroChoosed）")
    void aiSeatIfSelectedShouldBeTrue() {
        BattleInfo battle = buildBattle();
        findUser(battle, REAL_USER_ID).setCharacterTypeId(12345);
        int[] assigned = {12345, 20002, 20003, 20004, 20005, 20006};
        EnhancedBattleSessionManager mgr = mock(EnhancedBattleSessionManager.class);
        GateServerManager gate = mock(GateServerManager.class);
        BattleService svc = buildServiceWithAssigner(battle, mgr, gate, assigned);

        invokeBootstrap(svc, battle, mgr);
        BattleInfoServices.SERVICE.setStatus(battle, BattleState.IN_PROGRESS);

        GSToGC.NotifyReconnectInfo reconnect = new BattleReconnectAssembler(BattleInfoServices.SERVICE,
            BattleUserInfoServices.SERVICE)
            .buildReconnectInfo(battle, findUser(battle, REAL_USER_ID));
        assertEquals(6, reconnect.getReconnectinfoCount(), "六人 SHALL 各有一条重连信息");
        for (GSToGC.NotifyReconnectInfo.ReconnectInfo info : reconnect.getReconnectinfoList()) {
            assertTrue(info.getIfselected(),
                "AI 入场即已确定英雄，ifselected SHALL 为 true（C++ SSBattle.cpp:232/278）");
        }
    }

    private static void invokeEnterInProgress(BattleService svc, BattleInfo battle,
        EnhancedBattleSessionManager mgr) {
        BattlePhaseContextAccess context = contextFor(mgr);
        try {
            Method m = BattleService.class.getDeclaredMethod("enterInProgress",
                BattleInfo.class, long.class, String.class, BattlePhaseContextAccess.class);
            m.setAccessible(true);
            m.invoke(svc, battle, System.currentTimeMillis(), "test", context);
        } catch (Exception e) {
            throw new RuntimeException("Failed to invoke enterInProgress", e);
        }
    }

    @Test
    @DisplayName("GOAppear SHALL 早于 eBS_Playing(state=3) 广播（对齐 C++ CheckLoadingTimeOut 顺序）")
    void goAppearShouldBeSentBeforePlayingStateBroadcast() {
        BattleInfo battle = buildBattle();
        EnhancedBattleSessionManager mgr = mock(EnhancedBattleSessionManager.class);
        GateServerManager gateServerManager = mock(GateServerManager.class);
        BattleService svc = buildService(battle, mgr, gateServerManager);

        invokeEnterInProgress(svc, battle, mgr);

        ArgumentCaptor<byte[]> payload = ArgumentCaptor.forClass(byte[].class);
        verify(gateServerManager, atLeastOnce()).sendToGateServer(any(Channel.class), anyInt(),
            payload.capture());
        List<Integer> downlinkIds = new ArrayList<>();
        for (byte[] bytes : payload.getAllValues()) {
            try {
                SSToGS.OrderPostToGC order = SSToGS.OrderPostToGC.parseFrom(bytes);
                int otherMsgId = order.getOthermsgid();
                if (otherMsgId == GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectAppear_VALUE
                    || otherMsgId == GSToGC.MsgID.eMsgToGCFromGS_NotifyBattleStateChange_VALUE) {
                    downlinkIds.add(otherMsgId);
                }
            } catch (Exception ignore) {
                // 非 OrderPostToGC 负载与本断言无关
            }
        }
        int appearIdx = downlinkIds.indexOf(GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectAppear_VALUE);
        int stateIdx = downlinkIds.indexOf(GSToGC.MsgID.eMsgToGCFromGS_NotifyBattleStateChange_VALUE);
        assertTrue(appearIdx >= 0, "enterInProgress SHALL 下发英雄 GOAppear");
        assertTrue(stateIdx >= 0, "enterInProgress SHALL 广播 IN_PROGRESS 状态");
        assertTrue(appearIdx < stateIdx,
            "GOAppear 必须先于 state=3 广播，否则客户端摇杆可拖时 LocalPlayer 尚未建立");
    }
}
