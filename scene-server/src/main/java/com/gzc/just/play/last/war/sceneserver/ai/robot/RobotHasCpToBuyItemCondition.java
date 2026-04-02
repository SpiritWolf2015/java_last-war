package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.sceneserver.ai.ConditionNode;
import com.gzc.just.play.last.war.sceneserver.config.UnitConfigManager;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;

/**
 * 瀵归綈 C++ `SSBTreeCon_HasCpToBuyItem(80004)`锛?
 * 褰撳墠璐拱搴忓垪浣嶇疆瀛樺湪鐗╁搧锛屼笖涓汉 CP 瓒冲瑕嗙洊璇ョ墿鍝佺殑鐪熷疄閰嶇疆鎴愭湰銆?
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

        int needCp = UnitConfigManager.getInstance().getGoodsBuyCost(hero, itemId);
        if (needCp < 0) {
            return Result.FAILURE;
        }

        return hero.getPersonalCp() >= needCp ? Result.SUCCESS : Result.FAILURE;


    }
}
