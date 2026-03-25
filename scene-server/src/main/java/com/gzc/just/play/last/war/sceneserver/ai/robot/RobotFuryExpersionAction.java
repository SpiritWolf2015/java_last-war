package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS;
import com.gzc.just.play.last.war.sceneserver.ai.ActionNode;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * 对齐 C++ `SSBTreeAct_FuryExpersion(90007)`：请求爆气。
 * <p>
 * Java 侧保持与其他机器人动作一致：发起 `AskGasExplosion` 输入消息，
 * 由战斗消息处理链统一执行业务校验与状态更新。
 */
public class RobotFuryExpersionAction extends ActionNode {

    private static final long GAS_EXPLOSION_COOLDOWN_MS = 450;

    private long lastAskAt = 0;

    public RobotFuryExpersionAction(String name) {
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
        if (now - lastAskAt < GAS_EXPLOSION_COOLDOWN_MS) {
            return Result.RUNNING;
        }

        GCToSS.GasExplosion msg = GCToSS.GasExplosion.newBuilder().build();
        session.submitMessage(playerGuid, GCToSS.MsgNum.eMsgToGSToSSFromGC_AskGasExplosion_VALUE, msg.toByteArray());
        lastAskAt = now;
        return Result.RUNNING;
    }
}
