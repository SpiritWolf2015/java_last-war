package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.sceneserver.ai.ConditionNode;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.NPC;

/**
 * 对齐 C++ `SSBTreeCon_HasCpForAbsorb(80044)`：
 * 锁定目标必须是野怪，且个人 CP 需满足吸附消耗。
 * <p>
 * 迁移中间态说明：Java 侧尚未接入 C++ `GetAbsorbCost(NPC)` 的完整配置成本模型，
 * 当前先用最小门槛 cost=1 收口“必须有可用 CP”语义，后续可接入真实 NPC 吸附成本表。
 */
public class RobotHasCpForAbsorbCondition extends ConditionNode {

    private static final int MIN_ABSORB_CP_COST = 1;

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
        if (!(target instanceof NPC) || target.isDead() || target.getCamp() != GameObjectCamp.MONSTER) {
            return Result.FAILURE;
        }

        return hero.getPersonalCp() >= MIN_ABSORB_CP_COST ? Result.SUCCESS : Result.FAILURE;
    }
}
