package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.sceneserver.ai.ConditionNode;
import com.gzc.just.play.last.war.sceneserver.ai.Result;
import com.gzc.just.play.last.war.sceneserver.battle.system.GameUnitQueryService;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * 对齐 C++ `SSBTreeCon_BeHurted(80013)`：
 * <pre>
 * parameters[0]：时间窗（秒）
 * parameters[1]：伤害来源过滤：1 任意 / 2 兵 / 3 英雄 / 4 建筑
 * parameters[2]：阈值（按目标 MaxHP 百分比）
 * </pre>
 */
public class RobotBeHurtedCondition extends ConditionNode {

    private final GameUnitQueryService gameUnitQueryService;

    private final int windowSeconds;

    private final int sourceFilter;

    private final int hpPercentThreshold;

        public RobotBeHurtedCondition(String name, int windowSeconds, int sourceFilter, int hpPercentThreshold,
        BattleAiNodeDeps deps) {
        super(name);
        this.gameUnitQueryService = deps.getGameUnitQueryService();
        this.windowSeconds = windowSeconds;
        this.sourceFilter = sourceFilter;
        this.hpPercentThreshold = hpPercentThreshold;
    }

    @Override
    public Result tick(GameUnit unit, long deltaTime) {
        if (unit == null || unit.isDead()) {
            return Result.FAILURE;
        }

        long now = RobotBtUtil.nowMillis(gameUnitQueryService.getIdentity(unit), unit);
        long windowMs = Math.max(0L, (long) windowSeconds * 1000L);

        int sum = gameUnitQueryService.getBehaviorAccess(unit)
            .sumDamageTakenForRobotAi(unit, windowMs, sourceFilter, now);
        int maxHp = unit.getMaxHealth();
        if (maxHp <= 0) {
            return Result.FAILURE;
        }

        double percent = (sum * 100.0) / maxHp;
        return percent >= hpPercentThreshold ? Result.SUCCESS : Result.FAILURE;
    }
}
