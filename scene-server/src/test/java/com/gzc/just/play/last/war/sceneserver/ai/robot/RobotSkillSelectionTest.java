package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS;
import com.gzc.just.play.last.war.sceneserver.ai.BehaviorTree;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;
import io.netty.channel.ChannelHandlerContext;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("RobotAi：技能决策链最小闭环")
class RobotSkillSelectionTest {

    private static final class RecordingSession extends BattleSession {
        private final List<Integer> msgIds = new ArrayList<>();
        private final List<Integer> useSkillIds = new ArrayList<>();

        private RecordingSession(long battleId, String battleName) {
            super(battleId, battleName);
        }

        @Override
        public boolean submitMessage(long playerId, int messageId, byte[] messageBytes, ChannelHandlerContext ctx) {
            msgIds.add(messageId);
            if (messageId == GCToSS.MsgNum.eMsgToGSToSSFromGC_AskUseSkill_VALUE && messageBytes != null) {
                try {
                    GCToSS.UseSkill msg = GCToSS.UseSkill.parseFrom(messageBytes);
                    useSkillIds.add(msg.getSkillid());
                } catch (Exception ignore) {
                    // ignore
                }
            }
            return true;
        }
    }

    @Test
    @DisplayName("PrepareSkill->NotCD->InDist->UseSkill：满足条件时会发 AskUseSkill")
    void shouldSendAskUseSkillWhenHasEnemyAndSkillAvailable() {
        RecordingSession session = new RecordingSession(991L, "robot-skill");

        long playerGuid = 101L;
        long heroGuid = 1101L;
        long enemyGuid = 2201L;

        Hero hero = new Hero(heroGuid, playerGuid, 1, "H", "p", GameObjectCamp.RED, 1000, 500);
        hero.setPosition(new Position(0, 0, 0));

        Hero enemy = new Hero(enemyGuid, 202L, 2, "E", "e", GameObjectCamp.BLUE, 1000, 0);
        enemy.setPosition(new Position(10, 0, 0));

        session.bindPlayerHeroObjGuid(playerGuid, heroGuid);
        session.registerUnit(hero);
        session.registerUnit(enemy);

        // 为英雄注入一个“可对敌释放且距离足够”的技能，保证 PrepareSkill 的候选表来自 SkillManager（对齐 C++）。
        var cfgMgr = com.gzc.just.play.last.war.sceneserver.config.SkillConfigManager.getInstance();
        var all = cfgMgr.getAllSkillConfigs();
        assertTrue(all != null && !all.isEmpty(), "测试前置：SkillConfigManager 应已加载技能配置");

        int injectedSkillId = all.values().stream()
                .filter(c -> c != null)
                .filter(c -> c.getSkillId() > 0)
                .filter(c -> c.getSkillType() != com.gzc.just.play.last.war.sceneserver.skill.SkillType.NORMAL_ATTACK)
                .filter(c -> c.getSkillId() != 100001) // 回城脚本技能由 TransHome 专用节点处理，不参与通用 UseSkill 链路
                .filter(com.gzc.just.play.last.war.sceneserver.config.SkillConfig::isCanTargetEnemy)
                .filter(c -> c.getCastRange() <= 0f || c.getCastRange() >= 10f)

                .mapToInt(com.gzc.just.play.last.war.sceneserver.config.SkillConfig::getSkillId)
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("未找到可用于测试的技能配置（需能对敌释放且 castRange>=10 或无限制）"));

        var sm = session.getSkillManager(heroGuid);
        assertTrue(sm != null, "SkillManager 应存在");
        sm.ensureSkill(injectedSkillId);

        session.setLockedTarget(playerGuid, enemyGuid);

        BehaviorTree tree = RobotHeroBehaviorTreeFactory.createForHero(hero);
        tree.tick(System.currentTimeMillis());

        boolean sent = session.msgIds.contains(GCToSS.MsgNum.eMsgToGSToSSFromGC_AskUseSkill_VALUE);
        assertTrue(sent, "应发送 AskUseSkill 输入消息");
        assertTrue(session.useSkillIds.stream().anyMatch(id -> id == injectedSkillId), "UseSkill.skillid 应等于注入的技能 ID");

        session.unregisterUnit(heroGuid, "end");
        session.unregisterUnit(enemyGuid, "end");
    }
}
