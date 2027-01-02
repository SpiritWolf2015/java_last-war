package com.gzc.just.play.last.war.sceneserver.ai.robot;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import com.google.protobuf.ByteString;
import io.netty.channel.ChannelHandlerContext;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.common.compat.ReflectionTestUtils;
import com.gzc.just.play.last.war.common.config.cs.ConfigPayloadCodec;
import com.gzc.just.play.last.war.common.config.cs.SRobotAICfg;
import com.gzc.just.play.last.war.common.config.cs.SRobotAIPathCfg;
import com.gzc.just.play.last.war.protobuf.cs.cstoss.CSToSS;
import com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS;
import com.gzc.just.play.last.war.sceneserver.ai.BehaviorTree;
import com.gzc.just.play.last.war.sceneserver.battle.di.BattleComponent;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSessions;
import com.gzc.just.play.last.war.sceneserver.battle.model.SceneBattleType;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleTypeService;
import com.gzc.just.play.last.war.sceneserver.battle.system.CampRelationService;
import com.gzc.just.play.last.war.sceneserver.battle.system.GameObjectService;
import com.gzc.just.play.last.war.sceneserver.battle.system.HeroServices;
import com.gzc.just.play.last.war.sceneserver.battle.system.RobotHeroBehaviorTreeService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleMessageGateway;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleMessageGatewayHandle;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleValueFactoryServices;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameObjectWriteDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.QuerySupport;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;
import com.gzc.just.play.last.war.sceneserver.process.RobotAiConfigManager;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameObjectCampQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameObjectQueryDao;

@DisplayName("RobotAi：配置驱动行为树")
class RobotConfigDrivenBehaviorTreeTest {

    /** 配置 payload 编解码器：SS 侧由 Spring 注入，单测里显式注入 */
    private static final ConfigPayloadCodec CODEC = new ConfigPayloadCodec();

    private static RobotAiConfigManager newRobotAiCfg() {
        RobotAiConfigManager mgr = new RobotAiConfigManager();
        ReflectionTestUtils.setField(mgr, "codec", CODEC);
        return mgr;
    }

    private final RobotAiConfigManager robotAiCfg = newRobotAiCfg();

    private static final class RecordingGateway implements BattleMessageGateway {
        private final List<Integer> msgIds = new ArrayList<>();

        private byte[] lastMovePosPayload;

        @Override
        public boolean submitMessage(long playerId, int messageId, byte[] messageBytes) {
            return submitMessage(playerId, messageId, messageBytes, null);
        }

        @Override
        public boolean submitMessage(long playerId, int messageId, byte[] messageBytes, ChannelHandlerContext ctx) {
            msgIds.add(messageId);
            if (messageId == GCToSS.MsgNum.eMsgToGSToSSFromGC_AskMovePos_VALUE) {
                lastMovePosPayload = messageBytes;
            }
            return true;
        }

        public byte[] getLastMovePosPayload() {
            return lastMovePosPayload;
        }
    }

    @Test
    @DisplayName("配置树生效：满足技能链时发 AskUseSkill，且不会额外发 AskStopMove")
    void configDrivenTreeShouldSendUseSkillWithoutStopMove() {
        // 1) 下发一棵最小配置树：Root(Selector)->UseSkill(Sequence: Prepare->NotCD->InDist->UseSkill) + Idle
        //    注意：刻意不包含 StopMove 节点，用于区分是否走硬编码树。
        CSToSS.NotifyRobotAICfgList msg = CSToSS.NotifyRobotAICfgList.newBuilder()
            .addCfgBytes(cfgBytes(RobotAiConsts.AI_TYPE_MATCH, 1, 0, 0, 0))
            .addCfgBytes(cfgBytes(RobotAiConsts.AI_TYPE_MATCH, 2, 0, 1, 1))
            .addCfgBytes(cfgBytes(RobotAiConsts.AI_TYPE_MATCH, 3, 80034, 2, 2))
            .addCfgBytes(cfgBytes(RobotAiConsts.AI_TYPE_MATCH, 4, 80015, 2, 2))
            .addCfgBytes(cfgBytes(RobotAiConsts.AI_TYPE_MATCH, 5, 80018, 2, 2, 2))
            .addCfgBytes(cfgBytes(RobotAiConsts.AI_TYPE_MATCH, 6, 90003, 3, 2, 2))

            .addCfgBytes(cfgBytes(RobotAiConsts.AI_TYPE_MATCH, 7, 90001, 3, 1))
            .build();

        robotAiCfg.loadRobotAICfgList(msg);

        BattleComponent component =
            BattleSessions.createComponent(992L, "robot-cfg", SceneBattleType.MATCH);
        BattleSession session = component.battleSession();
        RecordingGateway gateway = new RecordingGateway();
        ((BattleMessageGatewayHandle) session.getCapabilityBundle().getMessageGateway())
            .bindMessageGateway(gateway);
        component.configLookupImpl().setRobotAiConfig(robotAiCfg);

        long playerGuid = 101L;
        long heroGuid = 1101L;
        long enemyGuid = 2201L;

        Hero hero = new Hero(heroGuid, playerGuid, 1, "H", "p", GameObjectCamp.CAMP_1, 1000, 500,
            session.getCapabilityBundle());
        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
            BattleValueFactoryServices.DAO).setPosition(hero,
            new Position(0, 0, 0));

        Hero enemy = new Hero(enemyGuid, 202L, 2, "E", "e", GameObjectCamp.CAMP_2, 1000, 0,
            session.getCapabilityBundle());
        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
            BattleValueFactoryServices.DAO).setPosition(enemy,
            new Position(10, 0, 0));

        session.getCapabilityBundle().bindPlayerHeroObjGuid(playerGuid, heroGuid);
        session.getCapabilityBundle().setPlayerIsAi(playerGuid, true);
        session.getCapabilityBundle().registerUnit(hero);
        session.getCapabilityBundle().registerUnit(enemy);

        // 注入一个可对敌释放且距离足够的技能（复用已有测试筛选逻辑）
        var cfgMgr = session.getCapabilityBundle().getSkillConfig();
        int injectedSkillId = cfgMgr.getAllSkillConfigs().values().stream()
            .filter(c -> c != null)
            .filter(c -> c.getSkillId() > 0)
            .filter(c -> c.getSkillType() != com.gzc.just.play.last.war.sceneserver.skill.SkillType.NORMAL_ATTACK)
            .filter(c -> c.getSkillId() != 100001) // 回城脚本技能由 TransHome 专用节点处理，不参与通用 UseSkill 链路
            .filter(com.gzc.just.play.last.war.sceneserver.config.SkillConfig::isCanTargetEnemy)
            .filter(c -> c.getCastRange() <= 0f || c.getCastRange() >= 10f)

            .mapToInt(com.gzc.just.play.last.war.sceneserver.config.SkillConfig::getSkillId)
            .findFirst()
            .orElseThrow(() -> new IllegalStateException("No skill config available for test"));

        var sm = session.getCapabilityBundle().getSkillManager(heroGuid);
        assertTrue(sm != null, "UnitSkillManagerAccess 应存在");
        sm.ensureSkill(injectedSkillId);

        // 测试环境不消费 LockTar 输入消息，因此直接设置锁定目标
        session.getCapabilityBundle().setLockedTarget(playerGuid, enemyGuid);

                BehaviorTree tree = new RobotHeroBehaviorTreeService(QuerySupport.unitQuery(),
            HeroServices.SERVICE, RobotNodeDeps.create(), new BattleTypeService(),
                new CampRelationService(new ProcessGameObjectCampQueryDao())).createForHero(hero);
        tree.tick(System.currentTimeMillis());

        assertTrue(gateway.msgIds.contains(GCToSS.MsgNum.eMsgToGSToSSFromGC_AskUseSkill_VALUE), "应发送 AskUseSkill");
        assertFalse(gateway.msgIds.contains(GCToSS.MsgNum.eMsgToGSToSSFromGC_AskStopMove_VALUE),
            "配置树不应额外发送 AskStopMove（用于区分硬编码树）");

        session.getCapabilityBundle().unregisterUnit(heroGuid, "end");
        session.getCapabilityBundle().unregisterUnit(enemyGuid, "end");
    }

    @Test
    @DisplayName("配置树 MoveByPath：modelId=90005 应消费 PathCfg 并发送 AskMovePos")
    void configDrivenTreeMoveByPathShouldSendMovePos() throws Exception {
        // 1) 配置树：Root(Selector) -> MoveByPath(mode=1)
        CSToSS.NotifyRobotAICfgList aiCfg = CSToSS.NotifyRobotAICfgList.newBuilder()
            .addCfgBytes(cfgBytes(RobotAiConsts.AI_TYPE_MATCH, 1, 0, 0, 0))
            .addCfgBytes(cfgBytes(RobotAiConsts.AI_TYPE_MATCH, 2, 90005, 3, 1, 1))
            .build();
        robotAiCfg.loadRobotAICfgList(aiCfg);

        // 2) 路径点：mapId=1, camp=RED(1), pathId=1, 两个节点 (10,0,0) -> (20,0,0)
        CSToSS.NotifyRobotAIPathCfgList pathCfg = CSToSS.NotifyRobotAIPathCfgList.newBuilder()
            .addCfgBytes(pathBytes(1, 1, 1, 1, 10f, 0f, 0f))
            .addCfgBytes(pathBytes(2, 1, 1, 1, 20f, 0f, 0f))
            .build();
        robotAiCfg.loadRobotAIPathCfgList(pathCfg);

        BattleComponent component =
            BattleSessions.createComponent(993L, "robot-path", SceneBattleType.MATCH);
        BattleSession session = component.battleSession();
        RecordingGateway gateway = new RecordingGateway();
        ((BattleMessageGatewayHandle) session.getCapabilityBundle().getMessageGateway())
            .bindMessageGateway(gateway);
        component.configLookupImpl().setRobotAiConfig(robotAiCfg);
        session.setMapId(1);

        long playerGuid = 111L;
        long heroGuid = 1111L;

        Hero hero = new Hero(heroGuid, playerGuid, 1, "H", "p", GameObjectCamp.CAMP_1, 1000, 500,
            session.getCapabilityBundle());
        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
            BattleValueFactoryServices.DAO).setPosition(hero,
            new Position(0, 0, 0));

        session.getCapabilityBundle().bindPlayerHeroObjGuid(playerGuid, heroGuid);
        session.getCapabilityBundle().setPlayerIsAi(playerGuid, true);
        session.getCapabilityBundle().registerUnit(hero);
        // 对齐线上：HeroRuntime 通常由 EnterBattle/初始化阶段注入；测试里手动初始化出生点。

        session.getCapabilityBundle().initHeroRuntime(heroGuid, GameObjectCamp.CAMP_1.getCode(), 1, 0, 0, 0);

                BehaviorTree tree = new RobotHeroBehaviorTreeService(QuerySupport.unitQuery(),
            HeroServices.SERVICE, RobotNodeDeps.create(), new BattleTypeService(),
                new CampRelationService(new ProcessGameObjectCampQueryDao())).createForHero(hero);

        tree.tick(System.currentTimeMillis());

        assertTrue(gateway.msgIds.contains(GCToSS.MsgNum.eMsgToGSToSSFromGC_AskMovePos_VALUE), "应发送 AskMovePos");

        byte[] payload = gateway.getLastMovePosPayload();
        assertTrue(payload != null && payload.length > 0, "AskMovePos payload 应存在");

        GCToSS.MoveTar move = GCToSS.MoveTar.parseFrom(payload);
        assertTrue(Math.abs(move.getPos().getX() - 20f) < 1e-3, "出生点内起手时应跳过 0 号路点并朝下一个节点移动");

        session.getCapabilityBundle().unregisterUnit(heroGuid, "end");
    }

    @Test
    @DisplayName("配置树 80025(HasTarget)：parameters[0]=20 时按 20 米(2000 世界单位)索敌")
    void configDrivenHasTargetShouldScanTwentyMeters() {
        // 配置树：Root(Selector) -> HasTarget(modelId=80025, p0=20 米, p1=2 敌英雄) / Idle
        // 真值来源：C++ conf/CSBattleMgr/RobotAICfg.xml 中 n32FunctionID=80025 的 8 处 n32Value 全为 20,<类型>。
        CSToSS.NotifyRobotAICfgList msg = CSToSS.NotifyRobotAICfgList.newBuilder()
            .addCfgBytes(cfgBytes(RobotAiConsts.AI_TYPE_MATCH, 1, 0, 0, 0))
            .addCfgBytes(cfgBytes(RobotAiConsts.AI_TYPE_MATCH, 2, 80025, 2, 1, 20, 2))
            .addCfgBytes(cfgBytes(RobotAiConsts.AI_TYPE_MATCH, 3, 90001, 3, 1))
            .build();
        robotAiCfg.loadRobotAICfgList(msg);

        // 15 米（1500 世界单位）在 20 米内 -> 应锁定
        assertEquals(2201L, lockedTargetAfterFirstTickAtEnemyDistance(1500f), "15 米处应索到敌（20 米 = 2000 世界单位）");
        // 25 米（2500 世界单位）超出 20 米 -> 不应锁定
        assertEquals(0L, lockedTargetAfterFirstTickAtEnemyDistance(2500f), "25 米处超出 20 米半径，不应索到敌");
    }

    /** 起一棵配置树并 tick 一次，返回该 AI 玩家最终的锁定目标（0 表示未锁定）。 */
    private long lockedTargetAfterFirstTickAtEnemyDistance(float enemyDistance) {
        BattleComponent component =
            BattleSessions.createComponent(994L, "robot-scan-radius", SceneBattleType.MATCH);
        BattleSession session = component.battleSession();
        RecordingGateway gateway = new RecordingGateway();
        ((BattleMessageGatewayHandle) session.getCapabilityBundle().getMessageGateway())
            .bindMessageGateway(gateway);
        component.configLookupImpl().setRobotAiConfig(robotAiCfg);

        long playerGuid = 121L;
        long heroGuid = 1221L;
        long enemyGuid = 2201L;

        Hero hero = new Hero(heroGuid, playerGuid, 1, "H", "p", GameObjectCamp.CAMP_1, 1000, 500,
            session.getCapabilityBundle());
        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
            BattleValueFactoryServices.DAO).setPosition(hero,
            new Position(0, 0, 0));

        Hero enemy = new Hero(enemyGuid, 202L, 2, "E", "e", GameObjectCamp.CAMP_2, 1000, 0,
            session.getCapabilityBundle());
        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
            BattleValueFactoryServices.DAO).setPosition(enemy,
            new Position(enemyDistance, 0, 0));

        session.getCapabilityBundle().bindPlayerHeroObjGuid(playerGuid, heroGuid);
        session.getCapabilityBundle().setPlayerIsAi(playerGuid, true);
        session.getCapabilityBundle().registerUnit(hero);
        session.getCapabilityBundle().registerUnit(enemy);

                BehaviorTree tree = new RobotHeroBehaviorTreeService(QuerySupport.unitQuery(),
            HeroServices.SERVICE, RobotNodeDeps.create(), new BattleTypeService(),
                new CampRelationService(new ProcessGameObjectCampQueryDao())).createForHero(hero);
        tree.tick(System.currentTimeMillis());

        Long locked = session.getLockedTarget(playerGuid);
        long result = locked != null ? locked : 0L;

        session.getCapabilityBundle().unregisterUnit(heroGuid, "end");
        session.getCapabilityBundle().unregisterUnit(enemyGuid, "end");
        return result;
    }

    private static ByteString cfgBytes(int aiType, int id, int modelId, int nodeType, int parentId, int... params) {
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

    private static ByteString pathBytes(int id, int mapId, int campId, int pathId, float x, float y, float z) {
        SRobotAIPathCfg cfg = new SRobotAIPathCfg();
        cfg.id = id;
        cfg.mapID = mapId;
        cfg.campID = campId;
        cfg.pathID = pathId;
        cfg.x = x;
        cfg.y = y;
        cfg.z = z;
        return ByteString.copyFrom(CODEC.encode(cfg));
    }
}
