package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS;
import com.gzc.just.play.last.war.sceneserver.ai.ActionNode;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * 瀵归綈 C++ `SSBTreeAct_FuryExpersion(90007)`锛氳姹傜垎姘斻€?
 * <p>
 * Java 渚т繚鎸佷笌鍏朵粬鏈哄櫒浜哄姩浣滀竴鑷达細鍙戣捣 `AskGasExplosion` 杈撳叆娑堟伅锛?
 * 鐢辨垬鏂楁秷鎭鐞嗛摼缁熶竴鎵ц涓氬姟鏍￠獙涓庣姸鎬佹洿鏂般€?
 */
public class RobotFuryExpersionAction extends ActionNode {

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

        GCToSS.GasExplosion msg = GCToSS.GasExplosion.newBuilder().build();
        session.submitMessage(playerGuid, GCToSS.MsgNum.eMsgToGSToSSFromGC_AskGasExplosion_VALUE, msg.toByteArray());
        return Result.RUNNING;

    }
}

