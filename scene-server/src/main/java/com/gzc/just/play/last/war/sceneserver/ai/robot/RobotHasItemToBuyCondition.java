package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.sceneserver.ai.ConditionNode;
import com.gzc.just.play.last.war.sceneserver.ai.Result;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleConfigLookup;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;

/**
 * 对齐 C++ `SSBTreeCon_HasItemToBuy(80003)`：
 * 检查 HeroCfg 当前购买序列位置是否仍有可买物品。
 */
public class RobotHasItemToBuyCondition extends ConditionNode {

    private final BattleConfigLookup configLookup;

    public RobotHasItemToBuyCondition(String name, BattleAiNodeDeps deps) {
        super(name);
        this.configLookup = deps.getConfigLookup();
    }

    @Override
    public Result tick(GameUnit unit, long deltaTime) {
        if (!(unit instanceof Hero hero) || unit.isDead()) {
            return Result.FAILURE;
        }

        int[] buyList = RobotBtUtil.unitConfigOf(unit, configLookup).getHeroBuyItemList(hero.getHeroTypeId());
        if (buyList == null || buyList.length == 0) {
            return Result.FAILURE;
        }

        Memory mem = RobotBtUtil.memoryOf(unit);
        if (mem == null) {
            return Result.FAILURE;
        }

        int idx = Math.max(0, mem.getNextBuyItemIndex());
        if (idx >= buyList.length) {
            return Result.FAILURE;
        }
        return buyList[idx] > 0 ? Result.SUCCESS : Result.FAILURE;
    }
}
