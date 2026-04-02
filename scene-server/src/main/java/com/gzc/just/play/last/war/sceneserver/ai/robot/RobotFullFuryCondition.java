package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.sceneserver.ai.ConditionNode;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;

/**
 * 瀵归綈 C++ `SSBTreeCon_FullFury(80035)`锛?
 * 鎬掓皵鐘舵€佹湭杩愯锛屼笖鎬掓皵鍊艰揪鍒版弧鍊兼椂鎴愬姛銆?
 * <p>
 * Java 涓綋鍓嶆湭鐙珛缁存姢 FuryValue锛岃縼绉讳腑闂存€佷互鈥滆摑閲忔弧鍊尖€濊繎浼?Fury 婊″€笺€?
 */
public class RobotFullFuryCondition extends ConditionNode {

    public RobotFullFuryCondition(String name) {
        super(name);
    }

    @Override
    public Result tick(GameUnit unit, long deltaTime) {
        if (!(unit instanceof Hero hero) || unit.isDead()) {
            return Result.FAILURE;
        }

        if (hero.isFuryRunState()) {
            return Result.FAILURE;
        }
        return hero.hasFullFuryValue() ? Result.SUCCESS : Result.FAILURE;

    }
}
