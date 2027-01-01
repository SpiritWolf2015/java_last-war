package com.gzc.just.play.last.war.sceneserver.ai.robot;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.util.ArrayList;
import java.util.List;

import io.netty.channel.ChannelHandlerContext;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS;
import com.gzc.just.play.last.war.sceneserver.ai.Result;
import com.gzc.just.play.last.war.sceneserver.battle.di.BattleComponent;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSessions;
import com.gzc.just.play.last.war.sceneserver.battle.model.SceneBattleType;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleUnitImpactService;
import com.gzc.just.play.last.war.sceneserver.battle.system.CampRelationService;
import com.gzc.just.play.last.war.sceneserver.battle.system.GameObjectService;
import com.gzc.just.play.last.war.sceneserver.battle.system.HeroServices;
import com.gzc.just.play.last.war.sceneserver.battle.system.SkillTypeService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleMessageGateway;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleMessageGatewayHandle;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleValueFactoryServices;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameObjectWriteDao;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;
import com.gzc.just.play.last.war.sceneserver.process.HeroGoodsSlotAccess;
import com.gzc.just.play.last.war.sceneserver.process.HeroGoodsSlotService;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameObjectCampQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameObjectQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessHeroQueryDao;

@DisplayName("RobotAi：self/no-target 技能链路")
class RobotSelfNoTargetSkillChainTest {

    /** 英雄道具槽写入规则的实例承载者。 */
    private static final HeroGoodsSlotAccess HERO_GOODS_SLOT_ACCESS =
        new HeroGoodsSlotService(new ProcessHeroQueryDao(), HeroServices.SERVICE);

    private static final class RecordingGateway implements BattleMessageGateway {
        private final List<Integer> msgIds = new ArrayList<>();

        private byte[] lastUseGoodsPayload;

        @Override
        public boolean submitMessage(long playerId, int messageId, byte[] messageBytes) {
            return submitMessage(playerId, messageId, messageBytes, null);
        }

        @Override
        public boolean submitMessage(long playerId, int messageId, byte[] messageBytes, ChannelHandlerContext ctx) {
            msgIds.add(messageId);
            if (messageId == GCToSS.MsgNum.eMsgToGSToSSFromGC_AskUseGoods_VALUE) {
                lastUseGoodsPayload = messageBytes;
            }
            return true;
        }

        public byte[] getLastUseGoodsPayload() {
            return lastUseGoodsPayload;
        }
    }

    @Test
    @DisplayName("无锁定目标时：PrepareSkill+SkillInDist+UseSkill(参数4) 可释放 no-target 物品技能")
    void shouldUseNoTargetGoodsSkillWithoutLockedTarget() throws Exception {
        BattleComponent component =
            BattleSessions.createComponent(21001L, "self-no-target", SceneBattleType.MATCH);
        BattleSession session = component.battleSession();
        RecordingGateway gateway = new RecordingGateway();
        ((BattleMessageGatewayHandle) session.getCapabilityBundle().getMessageGateway())
            .bindMessageGateway(gateway);
        var cfgMgr = session.getCapabilityBundle().getSkillConfig();

        int noTargetSkillId = 932401;
        com.gzc.just.play.last.war.sceneserver.config.SkillConfig noTargetSkill =
            new com.gzc.just.play.last.war.sceneserver.config.SkillConfig(noTargetSkillId, "测试用 no-target 物品技能",
                new CampRelationService(new ProcessGameObjectCampQueryDao()), new BattleUnitImpactService(),
                    new SkillTypeService());
        noTargetSkill.setSkillType(com.gzc.just.play.last.war.sceneserver.skill.SkillType.AOE);
        noTargetSkill.setCooldownTime(0);
        noTargetSkill.setManaCost(0);
        noTargetSkill.setHealthCost(0);
        noTargetSkill.setCastRange(200f);
        noTargetSkill.setRequiresTarget(false);
        noTargetSkill.setCanTargetEnemy(true);
        cfgMgr.addSkillConfig(noTargetSkill);

        long playerGuid = 901L;
        long heroGuid = 9101L;

        Hero hero = new Hero(heroGuid, playerGuid, 1, "H", "p", GameObjectCamp.CAMP_1, 1000, 500,
            session.getCapabilityBundle());
        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
            BattleValueFactoryServices.DAO).setPosition(hero,
            new Position(0, 0, 0));

        session.getCapabilityBundle().bindPlayerHeroObjGuid(playerGuid, heroGuid);
        session.getCapabilityBundle().setPlayerIsAi(playerGuid, true);
        session.getCapabilityBundle().registerUnit(hero);

        // 放到物品槽：确保 UseSkill 能走 AskUseGoods 分支
        int goodsPos = 2;
        HERO_GOODS_SLOT_ACCESS.setGoodsSlot(hero, goodsPos, noTargetSkillId, 1);

        session.getCapabilityBundle().robotSkillMemoryStore().clear(heroGuid);

        RobotPrepareSkillCondition prepare = new RobotPrepareSkillCondition("PrepareSkill", RobotNodeDeps.create());
        assertEquals(Result.SUCCESS, prepare.tick(hero, 0), "PrepareSkill 应构造候选");

        RobotSkillInDistCondition inDist = new RobotSkillInDistCondition("SkillInDist", RobotNodeDeps.create());
        assertEquals(Result.SUCCESS, inDist.tick(hero, 0), "无锁定目标时，no-target 技能应通过 SkillInDist");

        assertEquals(noTargetSkillId,
            session.getCapabilityBundle().robotSkillMemoryStore().of(heroGuid).getSelectedSkillId(),
                "应选中 no-target 技能");

        RobotUseSkillAction use = new RobotUseSkillAction("UseSkill", 4, RobotNodeDeps.create());
        assertEquals(Result.RUNNING, use.tick(hero, 0), "UseSkill 应发起输入消息");

        byte[] payload = gateway.getLastUseGoodsPayload();
        assertNotNull(payload, "AskUseGoods payload 应存在");
        GCToSS.UseGoods ug = GCToSS.UseGoods.parseFrom(payload);
        assertEquals(goodsPos, ug.getGoodspos(), "goodspos 应等于物品槽位");

        session.getCapabilityBundle().unregisterUnit(heroGuid, "end");
    }
}
