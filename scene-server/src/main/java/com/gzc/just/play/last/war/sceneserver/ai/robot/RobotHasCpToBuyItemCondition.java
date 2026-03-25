package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.sceneserver.ai.ConditionNode;
import com.gzc.just.play.last.war.sceneserver.config.UnitConfigManager;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;

/**
 * 对齐 C++ `SSBTreeCon_HasCpToBuyItem(80004)`：
 * 当前购买序列位置存在物品，且个人 CP 足够购买。
 * <p>
 * 说明：Java 侧暂未接入逐物品 CP 成本表，先采用最小兜底语义：`personalCp >= 1`。
 */
public class RobotHasCpToBuyItemCondition extends ConditionNode {

    public RobotHasCpToBuyItemCondition(String name) {
        super(name);
    }

    @Override
    public Result tick(GameUnit unit, long deltaTime) {
        if (!(unit instanceof Hero hero) || unit.isDead()) {
            return Result.FAILURE;
        }

        int[] buyList = UnitConfigManager.getInstance().getHeroBuyItemList(hero.getHeroTypeId());
        if (buyList == null || buyList.length == 0) {
            return Result.FAILURE;
        }

        RobotSkillMemory.Memory mem = RobotSkillMemory.of(unit.getObjectId());
        if (mem == null) {
            return Result.FAILURE;
        }

        int idx = Math.max(0, mem.getNextBuyItemIndex());
        if (idx >= buyList.length) {
            return Result.FAILURE;
        }

        int itemId = buyList[idx];
        if (itemId <= 0) {
            return Result.FAILURE;
        }

        return hero.getPersonalCp() >= 1 ? Result.SUCCESS : Result.FAILURE;
    }
}
