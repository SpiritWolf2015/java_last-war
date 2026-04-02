package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.sceneserver.ai.ConditionNode;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.config.UnitConfigManager;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;

import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.NPC;

/**
 * 瀵归綈 C++ `SSBTreeCon_HasCpForAbsorb(80044)`锛?
 * 閿佸畾鐩爣蹇呴』鏄噹鎬紝涓斾釜浜?CP 闇€婊¤冻 NPCCfg 鍚搁檮娑堣€椼€?
 * <p>
 * Java 鐜板凡鎺ュ叆鏈€灏忕湡瀹炴垚鏈ā鍨嬶細璇诲彇 `SNPCCfg.n32ConsumeCP`锛屽苟鍏煎绁潧褰掑睘鎬炕鍊嶈涔夈€?
 */
public class RobotHasCpForAbsorbCondition extends ConditionNode {


    public RobotHasCpForAbsorbCondition(String name) {
        super(name);
    }

    @Override
    public Result tick(GameUnit unit, long deltaTime) {
        BattleSession session = RobotBtUtil.sessionOf(unit);
        if (session == null || !(unit instanceof Hero hero) || hero.isDead()) {
            return Result.FAILURE;
        }

        Long playerGuid = RobotBtUtil.playerGuidOf(session, hero);
        if (playerGuid == null || playerGuid <= 0) {
            return Result.FAILURE;
        }

        Long locked = session.getLockedTarget(playerGuid);
        if (locked == null || locked <= 0) {
            return Result.FAILURE;
        }

        GameUnit target = session.getUnit(locked);
        if (!(target instanceof NPC npc) || target.isDead() || target.getCamp() != GameObjectCamp.MONSTER) {
            return Result.FAILURE;
        }

        int needCp = UnitConfigManager.getInstance().getNpcAbsorbCost(npc);
        if (needCp < 0) {
            return Result.FAILURE;
        }
        return hero.getPersonalCp() >= needCp ? Result.SUCCESS : Result.FAILURE;

    }
}
