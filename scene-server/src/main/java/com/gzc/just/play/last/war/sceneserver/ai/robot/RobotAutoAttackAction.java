package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS;
import com.gzc.just.play.last.war.sceneserver.ai.ActionNode;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * 鑷姩鏀诲嚮锛氬湪鏀诲嚮璺濈鍐呭懆鏈熸€у彂閫?AskAttack锛涘苟闂存瓏鎬у彂閫?UseSkill 浠ヨ鐩栨妧鑳介摼璺€?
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

        long now = RobotBtUtil.nowMillis(session, unit);
        if (now - lastAttackAt < ATTACK_COOLDOWN_MS) {
            return Result.RUNNING;
        }

        // 鏅€氭敾鍑婚摼璺紙payload 褰撳墠闃舵涓嶈В鏋愶紝鍙负绌猴級
        session.submitMessage(playerGuid, GCToSS.MsgNum.eMsgToGSToSSFromGC_AskAttack_VALUE, new byte[0]);

        lastAttackAt = now;
        return Result.RUNNING;
    }
}


