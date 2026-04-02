package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.sceneserver.ai.ConditionNode;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * 瀵归綈 C++ `SSBTreeCon_BeHurted(80013)`锛?
 * <pre>
 * parameters[0]锛氭椂闂寸獥锛堢锛?
 * parameters[1]锛氫激瀹虫潵婧愯繃婊わ細1 浠绘剰 / 2 鍏?/ 3 鑻遍泟 / 4 寤虹瓚
 * parameters[2]锛氶槇鍊硷紙鎸夌洰鏍?MaxHP 鐧惧垎姣旓級
 * </pre>
 */
public class RobotBeHurtedCondition extends ConditionNode {

    private final int windowSeconds;
    private final int sourceFilter;
    private final int hpPercentThreshold;

    public RobotBeHurtedCondition(String name, int windowSeconds, int sourceFilter, int hpPercentThreshold) {
        super(name);
        this.windowSeconds = windowSeconds;
        this.sourceFilter = sourceFilter;
        this.hpPercentThreshold = hpPercentThreshold;
    }

    @Override
    public Result tick(GameUnit unit, long deltaTime) {
        if (unit == null || unit.isDead()) {
            return Result.FAILURE;
        }

        long now = RobotBtUtil.nowMillis(RobotBtUtil.sessionOf(unit), unit);
        long windowMs = Math.max(0L, (long) windowSeconds * 1000L);

        int sum = unit.sumDamageTakenForRobotAi(windowMs, sourceFilter, now);
        int maxHp = unit.getMaxHealth();
        if (maxHp <= 0) {
            return Result.FAILURE;
        }

        double percent = (sum * 100.0) / maxHp;
        return percent >= hpPercentThreshold ? Result.SUCCESS : Result.FAILURE;
    }
}

