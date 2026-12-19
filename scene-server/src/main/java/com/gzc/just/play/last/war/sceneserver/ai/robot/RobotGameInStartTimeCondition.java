package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.sceneserver.ai.ConditionNode;
import com.gzc.just.play.last.war.sceneserver.ai.Result;
import com.gzc.just.play.last.war.sceneserver.battle.system.GameUnitQueryService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleIdentityAccess;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * 对齐 C++ `SSBTreeCon_GameInStartTime(80001)`：
 * 在 battle 开始后的随机等待窗口内返回 SUCCESS。
 */
public class RobotGameInStartTimeCondition extends ConditionNode {

    private final GameUnitQueryService gameUnitQueryService;
    public RobotGameInStartTimeCondition(String name, BattleAiNodeDeps deps) {
        super(name);
        this.gameUnitQueryService = deps.getGameUnitQueryService();
    }

    @Override
    public Result tick(GameUnit unit, long deltaTime) {
        BattleIdentityAccess session = gameUnitQueryService.getIdentity(unit);
        if (session == null || unit == null || unit.isDead()) {
            return Result.FAILURE;
        }

        Memory mem = RobotBtUtil.memoryOf(unit);
        if (mem == null) {
            return Result.FAILURE;
        }

        int startWaitMs = mem.getStartWaitMillis();
        if (startWaitMs <= 0) {
            int span = RobotAiConsts.START_WAIT_MAX_MS - RobotAiConsts.START_WAIT_MIN_MS + 1;
            startWaitMs = RobotAiConsts.START_WAIT_MIN_MS + session.nextRandomInt(span);
            mem.setStartWaitMillis(startWaitMs);
        }

        long elapsed = RobotBtUtil.nowMillis(session, unit) - session.getCreationTime();
        return elapsed < startWaitMs ? Result.SUCCESS : Result.FAILURE;
    }
}
