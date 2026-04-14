package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS;
import com.gzc.just.play.last.war.sceneserver.ai.ActionNode;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * 鑷姩鏀诲嚮锛氬湪鏀诲嚮璺濈鍐呭懆鏈熸€у彂閫?AskAttack锛涘苟闂存瓏鎬у彂閫?UseSkill 浠ヨ鐩栨妧鑳介摼璺€?
 */
public class RobotAutoAttackAction extends ActionNode {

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

        Long lockedTarget = session.getLockedTarget(playerGuid);
        if (lockedTarget != null && lockedTarget > 0L) {
            session.setAutoAttack(playerGuid, lockedTarget, RobotBtUtil.nowMillis(session, unit));
        }

        // 普攻入口：对齐 C++ `AskStartAutoAttack()` 的“启动自动普攻流程”意图。
        session.submitMessage(playerGuid, GCToSS.MsgNum.eMsgToGSToSSFromGC_AskAttack_VALUE, new byte[0]);
        return Result.RUNNING;


    }
}


