package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS;
import com.gzc.just.play.last.war.sceneserver.ai.ActionNode;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * 自动攻击：在攻击距离内周期性发送 AskAttack；并间歇性发送 UseSkill 以覆盖技能链路。
 */
public class RobotAutoAttackAction extends ActionNode {

    private static final long ATTACK_COOLDOWN_MS = 850;

    private long lastAttackAt = 0;

    public RobotAutoAttackAction(String name) {
        super(name);
    }

    @Override
    public Result tick(GameUnit unit, long deltaTime) {
        BattleSession session = RobotBtUtil.sessionOf(unit);
        if (session == null || unit == null || unit.isDead()) {
            return Result.FAILURE;
        }

        Long playerGuid = RobotBtUtil.playerGuidOf(session, unit);
        if (playerGuid == null || playerGuid <= 0) {
            return Result.FAILURE;
        }

        long now = System.currentTimeMillis();
        if (now - lastAttackAt < ATTACK_COOLDOWN_MS) {
            return Result.RUNNING;
        }

        // 普通攻击链路（payload 当前阶段不解析，可为空）
        session.submitMessage(playerGuid, GCToSS.MsgNum.eMsgToGSToSSFromGC_AskAttack_VALUE, new byte[0]);

        lastAttackAt = now;
        return Result.RUNNING;
    }
}

