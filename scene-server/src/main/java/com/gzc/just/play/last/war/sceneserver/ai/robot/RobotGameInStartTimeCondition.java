package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.sceneserver.ai.ConditionNode;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * 瀵归綈 C++ `SSBTreeCon_GameInStartTime(80001)`锛?
 * 鍦?battle 寮€濮嬪悗鐨勯殢鏈虹瓑寰呯獥鍙ｅ唴杩斿洖 SUCCESS銆?
 */
public class RobotGameInStartTimeCondition extends ConditionNode {

    private static final int START_WAIT_MIN_MS = 1000;
    private static final int START_WAIT_MAX_MS = 15000;

    public RobotGameInStartTimeCondition(String name) {
        super(name);
    }

    @Override
    public Result tick(GameUnit unit, long deltaTime) {
        BattleSession session = RobotBtUtil.sessionOf(unit);
        if (session == null || unit == null || unit.isDead()) {
            return Result.FAILURE;
        }

        RobotSkillMemory.Memory mem = RobotSkillMemory.of(unit.getObjectId());
        if (mem == null) {
            return Result.FAILURE;
        }

        int startWaitMs = mem.getStartWaitMillis();
        if (startWaitMs <= 0) {
            int span = START_WAIT_MAX_MS - START_WAIT_MIN_MS + 1;
            startWaitMs = START_WAIT_MIN_MS + session.nextRandomInt(span);
            mem.setStartWaitMillis(startWaitMs);
        }

        long elapsed = RobotBtUtil.nowMillis(session, unit) - session.getCreationTime();
        return elapsed < startWaitMs ? Result.SUCCESS : Result.FAILURE;
    }
}

