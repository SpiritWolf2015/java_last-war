package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.sceneserver.ai.ConditionNode;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.NPC;

/**
 * 对齐 C++ `SSBTreeCon_Absorbing(80033)`：判断机器人当前是否处于“吸附执行中”状态。
 * <p>
 * 迁移中间态说明：Java 侧尚未独立建模 C++ 的 `IfAbsorbing()` 运行态标记，当前用“技能态运行中 + 锁定目标为野怪”近似。
 */
public class RobotAbsorbingCondition extends ConditionNode {

    public RobotAbsorbingCondition(String name) {
        super(name);
    }

    @Override
    public Result tick(GameUnit unit, long deltaTime) {
        BattleSession session = RobotBtUtil.sessionOf(unit);
        if (session == null || !(unit instanceof Hero hero) || hero.isDead()) {
            return Result.FAILURE;
        }

        if (!hero.isInSkillSyncState()) {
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
        if (!(target instanceof NPC) || target.isDead()) {
            return Result.FAILURE;
        }

        // 对齐 C++：NPC 怪物属于 CAMP_3 阵营
        return target.getCamp() == GameObjectCamp.CAMP_3 ? Result.SUCCESS : Result.FAILURE;
    }
}
