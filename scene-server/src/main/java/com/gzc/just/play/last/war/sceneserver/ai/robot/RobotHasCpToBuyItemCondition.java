package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.sceneserver.ai.ConditionNode;
import com.gzc.just.play.last.war.sceneserver.ai.Result;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleConfigLookup;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;

/**
 * 对齐 C++ `SSBTreeCon_HasCpToBuyItem(80004)`：
 * 当前购买序列位置存在物品，且个人 CP 足够覆盖该物品的真实配置成本。
 */
public class RobotHasCpToBuyItemCondition extends ConditionNode {

    private final BattleConfigLookup configLookup;

    public RobotHasCpToBuyItemCondition(String name, BattleAiNodeDeps deps) {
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

        int itemId = buyList[idx];
        if (itemId <= 0) {
            return Result.FAILURE;
        }

        int needCp = RobotBtUtil.unitConfigOf(unit, configLookup).getGoodsBuyCost(hero, itemId);
        if (needCp < 0) {
            return Result.FAILURE;
        }

        return hero.getPersonalCp() >= needCp ? Result.SUCCESS : Result.FAILURE;

    }
}
