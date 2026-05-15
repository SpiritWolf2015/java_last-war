package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.sceneserver.ai.ConditionNode;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.config.UnitConfigManager;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;

import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.NPC;

/**
 * 对齐 C++ `SSBTreeCon_HasCpForAbsorb(80044)` 条件节点。
 * <p>
 * C++ 判断条件：
 * - 检查目标是否为 NPC 且阵营为 MONSTER
 * - 检查英雄是否有足够的 CP 吸收该 NPC（根据 NPCCfg.n32ConsumeCP）
 * <p>
 * Java 此处故意不读表，只检查英雄 CP 是否 >= 硬编码阈值（与 C++ 行为一致）。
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
        // 对齐 C++：NPC 怪物属于 CAMP_3 阵营
        if (!(target instanceof NPC npc) || target.isDead() || target.getCamp() != GameObjectCamp.CAMP_3) {
            return Result.FAILURE;
        }

        int needCp = UnitConfigManager.getInstance().getNpcAbsorbCost(npc);
        if (needCp < 0) {
            return Result.FAILURE;
        }
        return hero.getPersonalCp() >= needCp ? Result.SUCCESS : Result.FAILURE;

    }
}
