package com.gzc.just.play.last.war.sceneserver.config;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.google.protobuf.ByteString;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.common.compat.ReflectionTestUtils;
import com.gzc.just.play.last.war.common.config.cs.ConfigPayloadCodec;
import com.gzc.just.play.last.war.common.config.cs.SGoodsCfg;
import com.gzc.just.play.last.war.common.config.cs.SHeroCfg;
import com.gzc.just.play.last.war.common.config.cs.SNPCCfg;
import com.gzc.just.play.last.war.protobuf.cs.cstoss.CSToSS;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleUnitImpactService;
import com.gzc.just.play.last.war.sceneserver.battle.system.GameUnitQueryService;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.ImpactGroup;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.ImpactType;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.NPC;

@DisplayName("CS->SS Hero/NPC cfg 下发：碰撞参数可配置")
class UnitCollisionConfigFromCsCfgTest {

    static class TestNpc extends NPC {
        public TestNpc(long objectId, int npcTypeId) {
            super(objectId, npcTypeId, "test-npc", GameObjectCamp.ALL_PEACE, 100, 0, 0, 0, 0);
        }
    }

    @Test
    @DisplayName("NotifyHeroCfgList/NotifyNPCCfgList/NotifyGoodsCfgList -> UnitConfigManager 生效")
    void shouldApplyCollisionParamsFromNotifyCfgLists() {

        ConfigPayloadCodec codec = new ConfigPayloadCodec();
        UnitConfigManager mgr = new UnitConfigManager();
        ReflectionTestUtils.setField(mgr, "codec", codec);

        // ---- hero 配置 ----
        int heroTypeId = 10001;
        SHeroCfg heroCfg = new SHeroCfg();
        heroCfg.eOT = heroTypeId;
        heroCfg.collideRadius = 50;

        CSToSS.NotifyHeroCfgList heroMsg = CSToSS.NotifyHeroCfgList.newBuilder()
            .setMsgid(CSToSS.MsgId.eMsgToSSFromCS_NotifyHeroCfgList)
            .addCfgBytes(ByteString.copyFrom(codec.encode(heroCfg)))
            .build();
        mgr.loadHeroCfgList(heroMsg);

        Hero hero = new Hero(90001L, 1L, heroTypeId, "h", "n", GameObjectCamp.CAMP_1, 100, 0);
        mgr.applyTo(hero);
        assertEquals(0.50, new GameUnitQueryService().getCollisionRadius(hero), 1e-9);
        assertEquals(ImpactType.GROUP, new BattleUnitImpactService().getImpactType(hero));
        assertEquals(ImpactGroup.HERO, new BattleUnitImpactService().getImpactGroupId(hero));

        // ---- npc 配置 ----
        int npcTypeId = 20001;
        SNPCCfg npcCfg = new SNPCCfg();
        npcCfg.eOT = npcTypeId;
        npcCfg.npcCate = 3;             // ENPCCate_Building
        npcCfg.consumeCP = 80;          // n32ConsumeCP
        npcCfg.collideRadius = 150;
        npcCfg.skillList[1] = 70002;    // aun32SkillList[1]

        CSToSS.NotifyNPCCfgList npcMsg = CSToSS.NotifyNPCCfgList.newBuilder()
            .setMsgid(CSToSS.MsgId.eMsgToSSFromCS_NotifyNPCCfgList)
            .addCfgBytes(ByteString.copyFrom(codec.encode(npcCfg)))
            .build();
        mgr.loadNpcCfgList(npcMsg);

        TestNpc npc = new TestNpc(91001L, npcTypeId);
        mgr.applyTo(npc);
        assertEquals(1.50, new GameUnitQueryService().getCollisionRadius(npc), 1e-9);
        assertEquals(ImpactType.ALL, new BattleUnitImpactService().getImpactType(npc));
        assertEquals(ImpactGroup.ALL, new BattleUnitImpactService().getImpactGroupId(npc));
        assertEquals(70002, mgr.getNpcAbsorbSkillId(npcTypeId));
        assertEquals(80, mgr.getNpcAbsorbCost(npc));

        npc.setBelongAltar(9);
        assertEquals(160, mgr.getNpcAbsorbCost(npc), "祭坛归属怪的吸附成本应翻倍");

        // ---- goods 配置 ----
        int goodsTypeId = 30066;
        SGoodsCfg goodsCfg = new SGoodsCfg();
        goodsCfg.goodsID = goodsTypeId;
        goodsCfg.eOT = goodsTypeId;
        goodsCfg.usedDestory = true;
        goodsCfg.skillID = 70001;
        goodsCfg.usedAfterBuyed = true;
        goodsCfg.uniqueID = true;
        goodsCfg.overlapTimes = 3;
        goodsCfg.cpCostType = 1;        // personal
        goodsCfg.cpCost = 1200;
        goodsCfg.uniqueTypeID = 9;
        goodsCfg.combineCPCost = 0;
        goodsCfg.compose.child1Type = 30011;
        goodsCfg.compose.child2Type = 30012;
        goodsCfg.compose.upInfo[0].parentType = 30099;
        goodsCfg.compose.upInfo[0].brotherType = 30100;
        goodsCfg.ifCanBuyWhenDeath = true;

        CSToSS.NotifyGoodsCfgList goodsMsg = CSToSS.NotifyGoodsCfgList.newBuilder()
            .setMsgid(CSToSS.MsgId.eMsgToSSFromCS_NotifyGoodsCfgList)
            .addCfgBytes(ByteString.copyFrom(codec.encode(goodsCfg)))
            .build();
        mgr.loadGoodsCfgList(goodsMsg);

        assertEquals(1200, mgr.getGoodsBuyCost(goodsTypeId));
        assertEquals(GoodsCostType.PERSONAL, mgr.getGoodsBuyCostType(goodsTypeId));
        assertEquals(true, mgr.canBuyGoodsWhenDead(goodsTypeId));
        GoodsBuyConfig parsedGoodsCfg = mgr.getGoodsBuyConfig(goodsTypeId);
        assertEquals(70001, parsedGoodsCfg.skillId);
        assertEquals(true, parsedGoodsCfg.usedDestroy);
        assertEquals(true, parsedGoodsCfg.usedAfterBuyed);
        assertEquals(true, parsedGoodsCfg.uniqueId);
        assertEquals(3, parsedGoodsCfg.overlapTimes);
        assertEquals(9, parsedGoodsCfg.uniqueTypeId);
        assertEquals(30011, parsedGoodsCfg.downChild1Type);
        assertEquals(30012, parsedGoodsCfg.downChild2Type);
        assertEquals(1, parsedGoodsCfg.upComposeList.size());
        assertEquals(30099, parsedGoodsCfg.upComposeList.get(0).parentTypeId);
        assertEquals(30100, parsedGoodsCfg.upComposeList.get(0).brotherTypeId);
    }
}
