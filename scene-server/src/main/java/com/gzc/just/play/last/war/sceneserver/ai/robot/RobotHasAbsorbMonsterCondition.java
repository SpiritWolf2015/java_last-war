package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.sceneserver.ai.ConditionNode;
import com.gzc.just.play.last.war.sceneserver.ai.Result;
import com.gzc.just.play.last.war.sceneserver.battle.system.HeroService;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;

/**
 * 对齐 C++ `SSBTreeCon_HasAbsorbMonster(80027)`：
 * 只要任一吸附槽有怪物（monsterTypeId != 0）即返回 SUCCESS。
 */
public class RobotHasAbsorbMonsterCondition extends ConditionNode {

    private final HeroService heroService;

    public RobotHasAbsorbMonsterCondition(String name, BattleAiNodeDeps deps) {
        super(name);
        this.heroService = deps.getHeroService();
    }

    @Override
    public Result tick(GameUnit unit, long deltaTime) {
        if (!(unit instanceof Hero hero) || hero.isDead()) {
            return Result.FAILURE;
        }

        for (int i = 0; i < 2; i++) {
            if (heroService.getAbsorbMonsterTypeId(hero, i) != 0) {
                return Result.SUCCESS;
            }
        }
        return Result.FAILURE;
    }
}
