package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.protobuf.cs.cstoss.CSToSS;
import com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS;
import com.gzc.just.play.last.war.sceneserver.ai.BehaviorTree;
import com.gzc.just.play.last.war.sceneserver.ai.ConditionNode;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.config.UnitConfigManager;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.NPC;
import com.google.protobuf.ByteString;
import io.netty.channel.ChannelHandlerContext;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("RobotAi：BuyItem/Absorb/PrepareSkill 语义对齐")
class RobotBuyItemAbsorbPrepareSkillTest {

    private static final class RecordingSession extends BattleSession {
        private final List<Integer> msgIds = new ArrayList<>();
        private byte[] lastBuyGoodsPayload;
        private byte[] lastAbsorbPayload;

        private RecordingSession(long battleId, String battleName) {
            super(battleId, battleName);
        }

        @Override
        public boolean submitMessage(long playerId, int messageId, byte[] messageBytes, ChannelHandlerContext ctx) {
            msgIds.add(messageId);
            if (messageId == GCToSS.MsgNum.eMsgToGSToSSFromGC_AskBuyGoods_VALUE) {
                lastBuyGoodsPayload = messageBytes;
            }
            if (messageId == GCToSS.MsgNum.eMsgToGSToSSFromGC_AskAbsorbMonster_VALUE) {
                lastAbsorbPayload = messageBytes;
            }
            return true;
        }

        public byte[] getLastBuyGoodsPayload() {
            return lastBuyGoodsPayload;
        }

        public byte[] getLastAbsorbPayload() {
            return lastAbsorbPayload;
        }
    }

    @Test
    @DisplayName("BuyItem(90002)：按 HeroCfg 购买序列发送 AskBuyGoods(typeid)")
    void buyItemShouldSendAskBuyGoodsWithTypeIdFromHeroCfg() throws Exception {
        // 1) 下发 HeroCfg（仅需要：heroTypeId/技能槽/购买序列）
        int heroTypeId = 1;
        int itemId1 = 555;

        UnitConfigManager.getInstance().loadHeroCfgList(mockHeroCfgList(heroTypeId, new int[]{0, 0, 0, 0}, new int[]{itemId1, 0}));

        // 2) 配置树：Root(Selector)->BuyItem + Idle
        CSToSS.NotifyRobotAICfgList cfg = CSToSS.NotifyRobotAICfgList.newBuilder()
                .addCfgBytes(cfgBytes(RobotAiConfigManager.AI_TYPE_MATCH, 1, 0, 0, 0))
                .addCfgBytes(cfgBytes(RobotAiConfigManager.AI_TYPE_MATCH, 2, 90002, 3, 1))
                .addCfgBytes(cfgBytes(RobotAiConfigManager.AI_TYPE_MATCH, 3, 90001, 3, 1))
                .build();
        RobotAiConfigManager.getInstance().loadRobotAICfgList(cfg);

        RecordingSession session = new RecordingSession(20001L, "buy-item");

        long playerGuid = 101L;
        long heroGuid = 1101L;

        Hero hero = new Hero(heroGuid, playerGuid, heroTypeId, "H", "p", GameObjectCamp.RED, 1000, 500);
        hero.setPosition(new Position(0, 0, 0));

        session.bindPlayerHeroObjGuid(playerGuid, heroGuid);
        session.setPlayerIsAi(playerGuid, true);
        session.registerUnit(hero);

        BehaviorTree tree = RobotHeroBehaviorTreeFactory.createForHero(hero);
        tree.tick(System.currentTimeMillis());

        assertTrue(session.msgIds.contains(GCToSS.MsgNum.eMsgToGSToSSFromGC_AskBuyGoods_VALUE), "应发送 AskBuyGoods");

        byte[] payload = session.getLastBuyGoodsPayload();
        assertNotNull(payload, "AskBuyGoods payload 应存在");
        GCToSS.BuyGoods buy = GCToSS.BuyGoods.parseFrom(payload);
        assertEquals(itemId1, buy.getTypeid(), "typeid 应来自 HeroCfg 购买序列");

        session.unregisterUnit(heroGuid, "end");
    }

    @Test
    @DisplayName("Absorb(90009)：锁定野怪时发送 AskAbsorbMonster(removeid)")
    void absorbShouldSendAskAbsorbMonsterWithRemoveSlot() throws Exception {
        // 配置树：Root(Selector)->Absorb
        CSToSS.NotifyRobotAICfgList cfg = CSToSS.NotifyRobotAICfgList.newBuilder()
                .addCfgBytes(cfgBytes(RobotAiConfigManager.AI_TYPE_MATCH, 1, 0, 0, 0))
                .addCfgBytes(cfgBytes(RobotAiConfigManager.AI_TYPE_MATCH, 2, 90009, 3, 1))
                .build();
        RobotAiConfigManager.getInstance().loadRobotAICfgList(cfg);

        RecordingSession session = new RecordingSession(20002L, "absorb");

        long playerGuid = 201L;
        long heroGuid = 2101L;
        long monsterGuid = 2201L;

        Hero hero = new Hero(heroGuid, playerGuid, 1, "H", "p", GameObjectCamp.RED, 1000, 500);
        hero.setPosition(new Position(0, 0, 0));
        // 让 slot1(索引=1) 非空，按 C++ 语义应选择 removeid=1
        hero.setAbsorbSlot(1, 30001, 40001);

        NPC monster = new NPC(monsterGuid, 30001, "M", GameObjectCamp.MONSTER, 500, 0, 10, 0, 1) {
            @Override
            protected void processAI(long currentTime, long deltaTime) {
            }
        };
        monster.setPosition(new Position(5, 0, 0));

        session.bindPlayerHeroObjGuid(playerGuid, heroGuid);
        session.setPlayerIsAi(playerGuid, true);
        session.registerUnit(hero);
        session.registerUnit(monster);
        session.setLockedTarget(playerGuid, monsterGuid);

        BehaviorTree tree = RobotHeroBehaviorTreeFactory.createForHero(hero);
        tree.tick(System.currentTimeMillis());

        assertTrue(session.msgIds.contains(GCToSS.MsgNum.eMsgToGSToSSFromGC_AskAbsorbMonster_VALUE), "应发送 AskAbsorbMonster");

        byte[] payload = session.getLastAbsorbPayload();
        assertNotNull(payload, "AskAbsorbMonster payload 应存在");
        GCToSS.Absorb absorb = GCToSS.Absorb.parseFrom(payload);
        assertEquals(1, absorb.getRemoveid(), "removeid 应选择最后一个非空槽位（对齐 C++）");

        session.unregisterUnit(heroGuid, "end");
        session.unregisterUnit(monsterGuid, "end");
    }

    @Test
    @DisplayName("PrepareSkill(80034)：按 Fury 槽位过滤英雄技能")
    void prepareSkillShouldRespectFurySlotsFromHeroCfg() {
        var cfgMgr = com.gzc.just.play.last.war.sceneserver.config.SkillConfigManager.getInstance();

        int skillA = cfgMgr.getAllSkillConfigs().values().stream()
                .filter(c -> c != null)
                .filter(c -> c.getSkillId() > 0)
                .filter(c -> c.getSkillType() != com.gzc.just.play.last.war.sceneserver.skill.SkillType.NORMAL_ATTACK)
                .filter(com.gzc.just.play.last.war.sceneserver.config.SkillConfig::isCanTargetEnemy)
                .mapToInt(com.gzc.just.play.last.war.sceneserver.config.SkillConfig::getSkillId)
                .findFirst()
                .orElseThrow();

        int skillB = cfgMgr.getAllSkillConfigs().values().stream()
                .filter(c -> c != null)
                .filter(c -> c.getSkillId() > 0)
                .filter(c -> c.getSkillId() != skillA)
                .filter(c -> c.getSkillType() != com.gzc.just.play.last.war.sceneserver.skill.SkillType.NORMAL_ATTACK)
                .filter(com.gzc.just.play.last.war.sceneserver.config.SkillConfig::isCanTargetEnemy)
                .mapToInt(com.gzc.just.play.last.war.sceneserver.config.SkillConfig::getSkillId)
                .findFirst()
                .orElseThrow();

        int heroTypeId = 1;
        // slots: [0]=skillA, [2]=skillB
        UnitConfigManager.getInstance().loadHeroCfgList(mockHeroCfgList(heroTypeId, new int[]{skillA, 0, skillB, 0}, new int[]{0}));

        RecordingSession session = new RecordingSession(20003L, "prepare-skill");

        long playerGuid = 301L;
        long heroGuid = 3101L;
        Hero hero = new Hero(heroGuid, playerGuid, heroTypeId, "H", "p", GameObjectCamp.RED, 1000, 500);
        session.bindPlayerHeroObjGuid(playerGuid, heroGuid);
        session.setPlayerIsAi(playerGuid, true);
        session.registerUnit(hero);

        RobotPrepareSkillCondition cond = new RobotPrepareSkillCondition("PrepareSkill");

        // 非 fury：取 slot0/1
        hero.setFuryRunState(false);
        RobotSkillMemory.clear(heroGuid);
        assertEquals(ConditionNode.Result.SUCCESS, cond.tick(hero, 0));
        var mem = RobotSkillMemory.of(heroGuid);
        assertNotNull(mem);
        assertTrue(mem.getCandidates().contains(skillA), "非 fury 时应包含 slot0/1 的技能");
        assertFalse(mem.getCandidates().contains(skillB), "非 fury 时不应包含 fury 槽位技能");

        // fury：取 slot2/3
        hero.setFuryRunState(true);
        RobotSkillMemory.clear(heroGuid);
        assertEquals(ConditionNode.Result.SUCCESS, cond.tick(hero, 0));
        mem = RobotSkillMemory.of(heroGuid);
        assertNotNull(mem);
        assertTrue(mem.getCandidates().contains(skillB), "fury 时应包含 slot2/3 的技能");

        session.unregisterUnit(heroGuid, "end");
    }


    private static CSToSS.NotifyHeroCfgList mockHeroCfgList(int heroTypeId, int[] skillSlots, int[] buyItemsPrefix) {
        // 构造一段“足够长”的 struct bytes：
        // - heroTypeId @0
        // - n32CollideRadius @196
        // - skillList @200 (7 slots)
        // - buyItemList @tail (32)
        int size = 512;
        ByteBuffer bb = ByteBuffer.allocate(size).order(ByteOrder.LITTLE_ENDIAN);
        bb.putInt(0, heroTypeId);
        bb.putInt(196, 100);

        // skills
        for (int i = 0; i < 7; i++) {
            int sid = (skillSlots != null && i < skillSlots.length) ? skillSlots[i] : 0;
            bb.putInt(200 + i * 4, sid);
        }

        // buy list tail
        int buyOffset = size - 32 * 4;
        for (int i = 0; i < 32; i++) {
            int v = (buyItemsPrefix != null && i < buyItemsPrefix.length) ? buyItemsPrefix[i] : 0;
            bb.putInt(buyOffset + i * 4, v);
        }

        return CSToSS.NotifyHeroCfgList.newBuilder().addCfgBytes(ByteString.copyFrom(bb.array())).build();
    }

    private static ByteString cfgBytes(int aiType, int id, int modelId, int nodeType, int parentId, int... params) {
        ByteBuffer bb = ByteBuffer.allocate(84).order(ByteOrder.LITTLE_ENDIAN);
        bb.putInt(aiType);
        bb.putInt(id);
        bb.putInt(modelId);
        bb.putInt(nodeType);
        bb.putInt(parentId);
        for (int i = 0; i < 16; i++) {
            bb.putInt(params != null && i < params.length ? params[i] : 0);
        }
        return ByteString.copyFrom(bb.array());
    }
}
