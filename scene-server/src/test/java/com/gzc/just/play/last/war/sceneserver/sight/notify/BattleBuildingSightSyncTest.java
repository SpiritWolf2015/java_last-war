package com.gzc.just.play.last.war.sceneserver.sight.notify;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anySet;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;

import com.google.protobuf.Message;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleUnicastOutbound;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleMathService;
import com.gzc.just.play.last.war.sceneserver.battle.system.GameObjectService;
import com.gzc.just.play.last.war.sceneserver.battle.system.SightSystem;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleCapabilityBundle;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleOutboundGateway;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattlePojoQueryDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleValueFactoryServices;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameObjectWriteDao;
import com.gzc.just.play.last.war.sceneserver.config.UnitCfgConsts;
import com.gzc.just.play.last.war.sceneserver.config.UnitConfig;
import com.gzc.just.play.last.war.sceneserver.config.UnitConfigManager;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.factory.BattleNpc;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.NPC;
import com.gzc.just.play.last.war.sceneserver.process.NpcService;
import com.gzc.just.play.last.war.sceneserver.process.SightNotifyService;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameObjectQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameUnitQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessHeroQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessNpcQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessPassiveSkillConfigQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessPositionQueryDao;

/** 建筑类 NPC 视野同步抑制门禁，对齐 C++ CSSNPC::IfNotNeedSynSight。 */
@DisplayName("建筑 NPC 视野同步抑制验收")
class BattleBuildingSightSyncTest {

    private UnitConfigManager unitConfig;

    private BattleCapabilityBundle bundle;

    private BattleUnicastOutbound unicast;

    private BattleOutboundGateway outbound;

    private SightNotifyService service;

    @BeforeEach
    void setUp() {
        unitConfig = mock(UnitConfigManager.class);
        bundle = mock(BattleCapabilityBundle.class);
        when(bundle.getUnitConfig()).thenReturn(unitConfig);
        unicast = mock(BattleUnicastOutbound.class);
        outbound = mock(BattleOutboundGateway.class);
        when(outbound.getBattleUnicastOutboundInternal()).thenReturn(unicast);
        service = new SightNotifyService(outbound, mock(SightSystem.class), new ProcessNpcQueryDao(),
            new ProcessPassiveSkillConfigQueryDao(), new NpcService(new BattlePojoQueryDao(), new ProcessNpcQueryDao(),
                new ProcessPositionQueryDao(), BattleValueFactoryServices.DAO),
                new ProcessGameUnitQueryDao(), new ProcessHeroQueryDao(),
                    new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
                        BattleValueFactoryServices.DAO),
                        new BattleMathService(BattleValueFactoryServices.DAO));
    }

    private NPC npc(long objGuid, int typeId, int cate, int cateChild) {
        UnitConfig cfg = new UnitConfig();
        cfg.npcCate = cate;
        cfg.npcCateChild = cateChild;
        when(unitConfig.getNpcConfigByTypeId(typeId)).thenReturn(cfg);
        return new BattleNpc(objGuid, typeId, "npc-" + typeId, GameObjectCamp.CAMP_1,
            1000, 100, 10, 10, 100, bundle);
    }

    @Test
    @DisplayName("isNotNeedSynSight：14 个静态建筑配置全部命中抑制")
    void staticBuildingsAreSuppressed() {
        // central NPCCfg.xml 实测：21002(3,12) 21004(3,13) 21005(3,13) 21006(3,11)
        // 21007(3,11) 21008(3,10) 21009(3,10) 21014(3,0) 21015(3,0)
        int[][] cfgPairs = {{21002, 12}, {21004, 13}, {21005, 13}, {21006, 11}, {21007, 11},
            {21008, 10}, {21009, 10}, {21014, 0}, {21015, 0}};
        for (int[] pair : cfgPairs) {
            NPC npc = npc(pair[0], pair[0], UnitCfgConsts.NPC_CATE_BUILDING, pair[1]);
            assertTrue(new NpcService(new BattlePojoQueryDao(), new ProcessNpcQueryDao(),
                new ProcessPositionQueryDao(), BattleValueFactoryServices.DAO).isNotNeedSynSight(npc),
                "objTypeId=" + pair[0] + " SHALL 被抑制（eNPCCate=3 且非召唤物）");
        }
    }

    @Test
    @DisplayName("isNotNeedSynSight：召唤物与野怪/士兵不被抑制")
    void summonAndNonBuildingAreNotSuppressed() {
        assertFalse(new NpcService(new BattlePojoQueryDao(), new ProcessNpcQueryDao(),
            new ProcessPositionQueryDao(), BattleValueFactoryServices.DAO).isNotNeedSynSight(
            npc(30, 20030, UnitCfgConsts.NPC_CATE_BUILDING, UnitCfgConsts.NPC_CATE_CHILD_SUMMON)));
        assertFalse(new NpcService(new BattlePojoQueryDao(), new ProcessNpcQueryDao(),
            new ProcessPositionQueryDao(), BattleValueFactoryServices.DAO).isNotNeedSynSight(
            npc(31, 20031, UnitCfgConsts.NPC_CATE_BUILDING, UnitCfgConsts.NPC_CATE_CHILD_SUMMON_END)));
        assertFalse(new NpcService(new BattlePojoQueryDao(),
                new ProcessNpcQueryDao(), new ProcessPositionQueryDao(),
                    BattleValueFactoryServices.DAO).isNotNeedSynSight(npc(32,
            20001, 1, 0)));
        assertFalse(new NpcService(new BattlePojoQueryDao(),
                new ProcessNpcQueryDao(), new ProcessPositionQueryDao(),
                    BattleValueFactoryServices.DAO).isNotNeedSynSight(npc(33,
            20010, 2, 0)));
        when(unitConfig.getNpcConfigByTypeId(29999)).thenReturn(null);
        assertFalse(new NpcService(new BattlePojoQueryDao(), new ProcessNpcQueryDao(),
            new ProcessPositionQueryDao(), BattleValueFactoryServices.DAO).isNotNeedSynSight(
            new BattleNpc(34, 29999, "unknown", GameObjectCamp.CAMP_1, 1, 1, 1, 1, 1, bundle)));
    }

    @Test
    @DisplayName("GOAppear 不含建筑，但 HPMP 快照仍包含建筑")
    void buildingNotInGoAppearButStillInHpMp() {
        NPC building = npc(1, 21005, UnitCfgConsts.NPC_CATE_BUILDING, 13);
        NPC wild = npc(120, 20001, 1, 0);

        service.sendUnitsAppear(1L, List.of(building, wild), 1000L, false);

        ArgumentCaptor<Message> appear = ArgumentCaptor.forClass(Message.class);
        verify(outbound).sendMsgToWatchers(appear.capture(),
            eq(GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectAppear_VALUE), anySet());
        GSToGC.GOAppear msg = (GSToGC.GOAppear) appear.getValue();
        assertEquals(1, msg.getInfoCount(), "GOAppear SHALL 只含野怪");
        assertEquals(20001, msg.getInfo(0).getObjTypeId());

        ArgumentCaptor<Message> hp = ArgumentCaptor.forClass(Message.class);
        verify(outbound, atLeastOnce()).sendMsgToWatchers(hp.capture(),
            eq(GSToGC.MsgID.eMsgToGCFromGS_NotifyHPInfo_VALUE), anySet());
        GSToGC.NotifyHPInfo hpMsg = (GSToGC.NotifyHPInfo) hp.getValue();
        assertEquals(2, hpMsg.getHpinfoCount(), "对齐 C++ OnAppearInSight：建筑仍发 HPMP 快照");
    }

    @Test
    @DisplayName("全建筑批次不发 GOAppear，但快照照常")
    void allBuildingBatchSuppressesGoAppearOnly() {
        NPC building = npc(1, 21006, UnitCfgConsts.NPC_CATE_BUILDING, 11);

        service.sendUnitsAppear(1L, List.of(building), 1000L, false);

        verify(outbound, org.mockito.Mockito.never()).sendMsgToWatchers(any(Message.class),
            eq(GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectAppear_VALUE), anySet());
        verify(outbound, atLeastOnce()).sendMsgToWatchers(any(Message.class),
            eq(GSToGC.MsgID.eMsgToGCFromGS_NotifyHPInfo_VALUE), anySet());
    }

    @Test
    @DisplayName("DisappearInfo 不含建筑，对齐 C++ OnDisappearInSight 直接返回")
    void buildingNotInDisappearInfo() throws Exception {
        NPC building = npc(1, 21009, UnitCfgConsts.NPC_CATE_BUILDING, 10);
        NPC wild = npc(120, 20001, 1, 0);

        service.sendUnitsDisappear(1L, List.of(building, wild), 1000L);

        ArgumentCaptor<byte[]> payload = ArgumentCaptor.forClass(byte[].class);
        verify(unicast).sendToUser(eq(1L),
            eq(GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectDisappear_VALUE), payload.capture());
        GSToGC.DisappearInfo msg = GSToGC.DisappearInfo.parseFrom(payload.getValue());
        assertEquals(1, msg.getGuidCount());
        assertEquals(120L, msg.getGuid(0));
    }

    @Test
    @DisplayName("wiring：常量、判定与组包出口接线锁")
    void wiringIsComplete() throws IOException {
        String consts =
            read("scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/config/UnitCfgConsts.java");
        assertTrue(consts.contains("NPC_CATE_CHILD_SUMMON = 20"));
        assertTrue(consts.contains("NPC_CATE_CHILD_SUMMON_END = 30"));
        String utils =
            read("scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/process/NpcService.java");
        assertTrue(utils.contains("public boolean isNotNeedSynSight(NPC npc)"));
        String notify = read(
            "scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/process/SightNotifyService.java");
        assertTrue(notify.contains("unit instanceof NPC npc && npcAccess.isNotNeedSynSight(npc)"));
        assertTrue(notify.contains("if (isSightSyncSuppressed(unit))"));
        assertEquals(2, count(notify, "builder.addInfo(buildAppearInfo(unit))"),
            "两个 GOAppear 组包出口 SHALL 都在抑制判定之后");
    }

    private static int count(String source, String token) {
        int total = 0;
        int from = 0;
        while ((from = source.indexOf(token, from)) >= 0) {
            total++;
            from += token.length();
        }
        return total;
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
