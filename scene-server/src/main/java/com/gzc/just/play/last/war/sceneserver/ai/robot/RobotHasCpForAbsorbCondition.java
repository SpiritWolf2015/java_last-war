package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.sceneserver.ai.ConditionNode;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.config.UnitConfigManager;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;

import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.NPC;

/**
 * 对齐 C++ `SSBTreeCon_HasCpForAbsorb(80044)`：
 * 锁定目标必须是野怪，且个人 CP 需满足 NPCCfg 吸附消耗。
 * <p>
 * Java 现已接入最小真实成本模型：读取 `SNPCCfg.n32ConsumeCP`，并兼容祭坛归属怪翻倍语义。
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
