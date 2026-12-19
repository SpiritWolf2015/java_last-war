package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.sceneserver.ai.ConditionNode;
import com.gzc.just.play.last.war.sceneserver.ai.Result;
import com.gzc.just.play.last.war.sceneserver.battle.system.HeroService;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;

/**
 * 对齐 C++ `SSBTreeCon_FullFury(80035)`：
 * 怒气状态未运行，且怒气值达到满值时成功。
 * <p>
 * Java 中当前未独立维护 FuryValue，迁移中间态以“蓝量满值”近似 Fury 满值。
 */
public class RobotFullFuryCondition extends ConditionNode {

    private final HeroService heroService;

    public RobotFullFuryCondition(String name, BattleAiNodeDeps deps) {
        super(name);
        this.heroService = deps.getHeroService();
    }

    @Override
    public Result tick(GameUnit unit, long deltaTime) {
        if (!(unit instanceof Hero hero) || unit.isDead()) {
            return Result.FAILURE;
        }

        if (heroService.isFuryRunState(hero)) {
            return Result.FAILURE;
        }
        return heroService.hasFullFuryValue(hero) ? Result.SUCCESS : Result.FAILURE;

    }
}
