package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.protobuf.cs.cstoss.CSToSS;
import com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS;
import com.gzc.just.play.last.war.sceneserver.ai.BehaviorTree;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;
import com.google.protobuf.ByteString;
import io.netty.channel.ChannelHandlerContext;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("RobotAi：配置驱动行为树")
class RobotConfigDrivenBehaviorTreeTest {

    private final RobotAiConfigManager robotAiCfg = new RobotAiConfigManager();

    private static final class RecordingSession extends BattleSession {
        private final List<Integer> msgIds = new ArrayList<>();

        private byte[] lastMovePosPayload;

        private RecordingSession(long battleId, String battleName) {
            super(battleId, battleName);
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
                .addCfgBytes(cfgBytes(RobotAiConfigManager.AI_TYPE_MATCH, 1, 0, 0, 0))
                .addCfgBytes(cfgBytes(RobotAiConfigManager.AI_TYPE_MATCH, 2, 0, 1, 1))
                .addCfgBytes(cfgBytes(RobotAiConfigManager.AI_TYPE_MATCH, 3, 80034, 2, 2))
                .addCfgBytes(cfgBytes(RobotAiConfigManager.AI_TYPE_MATCH, 4, 80015, 2, 2))
                .addCfgBytes(cfgBytes(RobotAiConfigManager.AI_TYPE_MATCH, 5, 80018, 2, 2, 2))
                .addCfgBytes(cfgBytes(RobotAiConfigManager.AI_TYPE_MATCH, 6, 90003, 3, 2, 2))

                .addCfgBytes(cfgBytes(RobotAiConfigManager.AI_TYPE_MATCH, 7, 90001, 3, 1))
                .build();

        robotAiCfg.loadRobotAICfgList(msg);

        RecordingSession session = new RecordingSession(992L, "robot-cfg"); session.setRobotAiConfig(robotAiCfg);

        long playerGuid = 101L;
        long heroGuid = 1101L;
        long enemyGuid = 2201L;

        Hero hero = new Hero(heroGuid, playerGuid, 1, "H", "p", GameObjectCamp.CAMP_1, 1000, 500);
        hero.setPosition(new Position(0, 0, 0));

        Hero enemy = new Hero(enemyGuid, 202L, 2, "E", "e", GameObjectCamp.CAMP_2, 1000, 0);
        enemy.setPosition(new Position(10, 0, 0));

        session.bindPlayerHeroObjGuid(playerGuid, heroGuid);
        session.setPlayerIsAi(playerGuid, true);
        session.registerUnit(hero);
        session.registerUnit(enemy);


        // 注入一个可对敌释放且距离足够的技能（复用已有测试筛选逻辑）
        var cfgMgr = com.gzc.just.play.last.war.sceneserver.config.SkillConfigManager.getInstance();
        int injectedSkillId = cfgMgr.getAllSkillConfigs().values().stream()
                .filter(c -> c != null)
                .filter(c -> c.getSkillId() > 0)
                .filter(c -> c.getSkillType() != com.gzc.just.play.last.war.sceneserver.skill.SkillType.NORMAL_ATTACK)
                .filter(c -> c.getSkillId() != 100001) // 回城脚本技能由 TransHome 专用节点处理，不参与通用 UseSkill 链路
                .filter(com.gzc.just.play.last.war.sceneserver.config.SkillConfig::isCanTargetEnemy)
                .filter(c -> c.getCastRange() <= 0f || c.getCastRange() >= 10f)

                .mapToInt(com.gzc.just.play.last.war.sceneserver.config.SkillConfig::getSkillId)
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("未找到可用于测试的技能配置"));

        var sm = session.getSkillManager(heroGuid);
        assertTrue(sm != null, "SkillManager 应存在");
        sm.ensureSkill(injectedSkillId);

        // 测试环境不消费 LockTar 输入消息，因此直接设置锁定目标
        session.setLockedTarget(playerGuid, enemyGuid);

        BehaviorTree tree = RobotHeroBehaviorTreeFactory.createForHero(hero);
        tree.tick(System.currentTimeMillis());

        assertTrue(session.msgIds.contains(GCToSS.MsgNum.eMsgToGSToSSFromGC_AskUseSkill_VALUE), "应发送 AskUseSkill");
        assertFalse(session.msgIds.contains(GCToSS.MsgNum.eMsgToGSToSSFromGC_AskStopMove_VALUE), "配置树不应额外发送 AskStopMove（用于区分硬编码树）");

        session.unregisterUnit(heroGuid, "end");
        session.unregisterUnit(enemyGuid, "end");
    }

    @Test
    @DisplayName("配置树 MoveByPath：modelId=90005 应消费 PathCfg 并发送 AskMovePos")
    void configDrivenTreeMoveByPathShouldSendMovePos() throws Exception {
        // 1) 配置树：Root(Selector) -> MoveByPath(mode=1)
        CSToSS.NotifyRobotAICfgList aiCfg = CSToSS.NotifyRobotAICfgList.newBuilder()
                .addCfgBytes(cfgBytes(RobotAiConfigManager.AI_TYPE_MATCH, 1, 0, 0, 0))
                .addCfgBytes(cfgBytes(RobotAiConfigManager.AI_TYPE_MATCH, 2, 90005, 3, 1, 1))
                .build();
        robotAiCfg.loadRobotAICfgList(aiCfg);

        // 2) 路径点：mapId=1, camp=RED(1), pathId=1, 两个节点 (10,0,0) -> (20,0,0)
        CSToSS.NotifyRobotAIPathCfgList pathCfg = CSToSS.NotifyRobotAIPathCfgList.newBuilder()
                .addCfgBytes(pathBytes(1, 1, 1, 1, 10f, 0f, 0f))
                .addCfgBytes(pathBytes(2, 1, 1, 1, 20f, 0f, 0f))
                .build();
        robotAiCfg.loadRobotAIPathCfgList(pathCfg);

        RecordingSession session = new RecordingSession(993L, "robot-path"); session.setRobotAiConfig(robotAiCfg);
        session.setMapId(1);

        long playerGuid = 111L;
        long heroGuid = 1111L;

        Hero hero = new Hero(heroGuid, playerGuid, 1, "H", "p", GameObjectCamp.CAMP_1, 1000, 500);
        hero.setPosition(new Position(0, 0, 0));

        session.bindPlayerHeroObjGuid(playerGuid, heroGuid);
        session.setPlayerIsAi(playerGuid, true);
        session.registerUnit(hero);
        // 对齐线上：HeroRuntime 通常由 EnterBattle/初始化阶段注入；测试里手动初始化出生点。

        session.initHeroRuntime(heroGuid, GameObjectCamp.CAMP_1.getCode(), 1, 0, 0, 0);

        BehaviorTree tree = RobotHeroBehaviorTreeFactory.createForHero(hero);

        tree.tick(System.currentTimeMillis());

        assertTrue(session.msgIds.contains(GCToSS.MsgNum.eMsgToGSToSSFromGC_AskMovePos_VALUE), "应发送 AskMovePos");

        byte[] payload = session.getLastMovePosPayload();
        assertTrue(payload != null && payload.length > 0, "AskMovePos payload 应存在");

        GCToSS.MoveTar move = GCToSS.MoveTar.parseFrom(payload);
        assertTrue(Math.abs(move.getPos().getX() - 20f) < 1e-3, "出生点内起手时应跳过 0 号路点并朝下一个节点移动");

        session.unregisterUnit(heroGuid, "end");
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

    private static ByteString pathBytes(int id, int mapId, int campId, int pathId, float x, float y, float z) {
        ByteBuffer bb = ByteBuffer.allocate(28).order(ByteOrder.LITTLE_ENDIAN);
        bb.putInt(id);
        bb.putInt(mapId);
        bb.putInt(campId);
        bb.putInt(pathId);
        bb.putFloat(x);
        bb.putFloat(y);
        bb.putFloat(z);
        return ByteString.copyFrom(bb.array());
    }
}

