package com.gzc.just.play.last.war.sceneserver.gameobject.factory;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.google.protobuf.ByteString;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.common.config.cs.ConfigPayloadCodec;
import com.gzc.just.play.last.war.common.config.cs.SRobotAICfg;
import com.gzc.just.play.last.war.protobuf.cs.cstoss.CSToSS;
import com.gzc.just.play.last.war.sceneserver.ai.BehaviorTree;
import com.gzc.just.play.last.war.sceneserver.ai.HeroRobotAiState;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotAiConsts;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotNodeDeps;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleTypeService;
import com.gzc.just.play.last.war.sceneserver.battle.system.CampRelationService;
import com.gzc.just.play.last.war.sceneserver.battle.system.HeroServices;
import com.gzc.just.play.last.war.sceneserver.battle.system.RobotHeroBehaviorTreeService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleCapabilityBundle;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleValueFactoryServices;
import com.gzc.just.play.last.war.sceneserver.battle.world.QuerySupport;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.NPC;
import com.gzc.just.play.last.war.sceneserver.process.RobotAiConfigManager;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameObjectCampQueryDao;

/**
 * 覆盖工厂创建的英雄必须绑定本场战斗上下文，否则配置驱动行为树与移动输入都无法工作。
 */
public class BattleUnitFactoryHeroContextTest {

    private static final ConfigPayloadCodec CODEC = new ConfigPayloadCodec();

    @Test
    @DisplayName("工厂创建的 Hero SHALL 与 createNpc 一样绑定 BattleCapabilityBundle")
    void createdHeroIsBoundToBattleContext() {
        BattleCapabilityBundle bundle = mock(BattleCapabilityBundle.class);
        BattleUnitFactory factory = new BattleUnitFactory(BattleValueFactoryServices.DAO);

        Hero hero = factory.createHero(113L, 900000002L, 10001, "Hero_10001", "ai2",
            GameObjectCamp.CAMP_1, 1000, 100, bundle);
        NPC npc = factory.createNpc(129L, 1, "npc", GameObjectCamp.CAMP_1, 100, 0, 10, 5, 590, bundle);

        assertSame(bundle, hero.getBattleSession(), "Hero 必须携带本场战斗上下文");
        assertSame(bundle, npc.getBattleSession(), "NPC 绑定行为保持不变");
        assertSame(bundle, hero.getBattleSession());
        assertSame(bundle, hero.getBattleSession());
        assertSame(bundle, hero.getBattleSession());
        assertSame(bundle, hero.getBattleSession());
    }

    @Test
    @DisplayName("绑定上下文后，工厂创建的 AI 英雄 SHALL 使用配置驱动行为树")
    void boundHeroUsesConfigDrivenBehaviorTree() {
        RobotAiConfigManager config = new RobotAiConfigManager(CODEC);
        config.loadRobotAICfgList(CSToSS.NotifyRobotAICfgList.newBuilder()
            .addCfgBytes(cfgBytes(RobotAiConsts.AI_TYPE_MATCH, 1, 0, 0, 0))
            .addCfgBytes(cfgBytes(RobotAiConsts.AI_TYPE_MATCH, 2, 90005, 3, 1, 1))
            .build());
        BattleCapabilityBundle bundle = mock(BattleCapabilityBundle.class);
        when(bundle.getRobotAiConfig()).thenReturn(config);

        Hero hero = new BattleUnitFactory(BattleValueFactoryServices.DAO).createHero(114L, 900000003L,
            10001, "Hero_10001", "ai3",
            GameObjectCamp.CAMP_1, 1000, 100, bundle);
        hero.setHeroAi(new HeroRobotAiState(hero));

                BehaviorTree tree = new RobotHeroBehaviorTreeService(QuerySupport.unitQuery(),
            HeroServices.SERVICE, RobotNodeDeps.create(), new BattleTypeService(),
                new CampRelationService(new ProcessGameObjectCampQueryDao())).createForHero(hero);

        assertNotNull(tree);
        assertEquals("HeroRobotBT-Cfg", tree.getTreeId(), "AI 英雄应使用配置树而非兜底树");
    }

    private static ByteString cfgBytes(int aiType, int id, int modelId, int nodeType, int parentId,
        int... params) {
        SRobotAICfg cfg = new SRobotAICfg();
        cfg.aiType = aiType;
        cfg.id = id;
        cfg.modelID = modelId;
        cfg.nodeType = nodeType;
        cfg.parentID = parentId;
        for (int i = 0; i < cfg.parameters.length; i++) {
            cfg.parameters[i] = (params != null && i < params.length) ? params[i] : 0;
        }
        return ByteString.copyFrom(CODEC.encode(cfg));
    }
}
