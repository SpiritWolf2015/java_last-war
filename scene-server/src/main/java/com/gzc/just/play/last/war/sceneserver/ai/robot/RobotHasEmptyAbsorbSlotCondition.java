package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.sceneserver.ai.ConditionNode;
import com.gzc.just.play.last.war.sceneserver.ai.Result;
import com.gzc.just.play.last.war.sceneserver.battle.system.HeroService;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;

/**
 * 对齐 C++ `SSBTreeCon_HasEmptyAbsorbSlot(80032)`：
 * 3 级开放第一吸附槽，7 级开放第二吸附槽。
 */
public class RobotHasEmptyAbsorbSlotCondition extends ConditionNode {

    private final HeroService heroService;

    public RobotHasEmptyAbsorbSlotCondition(String name, BattleAiNodeDeps deps) {
        super(name);
        this.heroService = deps.getHeroService();
    }

    @Override
    public Result tick(GameUnit unit, long deltaTime) {
        if (!(unit instanceof Hero hero) || unit.isDead()) {
            return Result.FAILURE;
        }

        int level = Math.max(0, hero.getLevel());
        if (level < 3) {
            return Result.FAILURE;
        }

        int absorbNum = 0;
        for (int slot = 0; slot < 2; slot++) {
            if (heroService.getAbsorbMonsterTypeId(hero, slot) > 0) {
                absorbNum++;
            }
        }

        if (absorbNum >= 2) {
            return Result.FAILURE;
        }
        if (level < 7 && absorbNum >= 1) {
            return Result.FAILURE;
        }
        return Result.SUCCESS;
    }
}
