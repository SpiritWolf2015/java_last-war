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

        session.setLockedTarget(playerGuid, enemyGuid);

        BehaviorTree tree = RobotHeroBehaviorTreeFactory.createForHero(hero);
        tree.tick(System.currentTimeMillis());

        boolean sent = session.msgIds.contains(GCToSS.MsgNum.eMsgToGSToSSFromGC_AskUseSkill_VALUE);
        assertTrue(sent, "应发送 AskUseSkill 输入消息");
        assertTrue(session.useSkillIds.stream().anyMatch(id -> id > 0), "UseSkill.skillid 应为有效值");

        session.unregisterUnit(heroGuid, "end");
        session.unregisterUnit(enemyGuid, "end");
    }
}
