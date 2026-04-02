package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.sceneserver.ai.ConditionNode;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * 瀵归綈 C++ `SSBTreeCon_NotBeHurt(80040)`锛?
 * <pre>
 * parameters[0]锛氭椂闂寸獥锛堢锛?
 * parameters[1]锛氫激瀹虫潵婧愯繃婊わ細1 浠绘剰 / 2 鍏?/ 3 鑻遍泟
 * </pre>
 * 鏃堕棿绐楀唴绱鍙椾激 <=0 鍒欐垚鍔熴€?
 */
public class RobotNotBeHurtCondition extends ConditionNode {

    private final int windowSeconds;
    private final int sourceFilter;

    public RobotNotBeHurtCondition(String name, int windowSeconds, int sourceFilter) {
        super(name);
        this.windowSeconds = windowSeconds;
        this.sourceFilter = sourceFilter;
    }

    @Override
    public Result tick(GameUnit unit, long deltaTime) {
        if (unit == null || unit.isDead()) {
            return Result.FAILURE;
        }

        long now = RobotBtUtil.nowMillis(RobotBtUtil.sessionOf(unit), unit);
        long windowMs = Math.max(0L, (long) windowSeconds * 1000L);
        int sum = unit.sumDamageTakenForRobotAi(windowMs, sourceFilter, now);
        return sum <= 0 ? Result.SUCCESS : Result.FAILURE;
    }
}

