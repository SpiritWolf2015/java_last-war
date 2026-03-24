package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.sceneserver.ai.ConditionNode;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.config.UnitConfigManager;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.NPC;

/**
 * 对齐 C++ `SSBTreeCon_HasSelfAltar(80028)`：
 * 在一定半径内寻找己方祭坛建筑并锁定目标。
 * <pre>
 * parameters[0]：半径系数（C++ 语义：*100）
 * parameters[1]：祭坛状态过滤（1=祭坛无怪，2=祭坛有怪，其他=不过滤）
 * </pre>
 */
public class RobotHasSelfAltarCondition extends ConditionNode {

    private final int radiusFactor;
    private final int altarStateFilter;

    public RobotHasSelfAltarCondition(String name, int radiusFactor, int altarStateFilter) {
        super(name);
        this.radiusFactor = radiusFactor;
        this.altarStateFilter = altarStateFilter;
    }

    @Override
    public Result tick(GameUnit unit, long deltaTime) {
        BattleSession session = RobotBtUtil.sessionOf(unit);
        if (session == null || unit == null || unit.isDead()) {
            return Result.FAILURE;
        }

        Long playerGuid = RobotBtUtil.playerGuidOf(session, unit);
        if (playerGuid == null || playerGuid <= 0) {
            return Result.FAILURE;
        }

        double r = radiusFactor > 0 ? radiusFactor * 100.0 : 60.0;
        double r2 = r * r;

        GameUnit best = null;
        double bestD2 = Double.MAX_VALUE;

        for (GameUnit other : session.getAllUnits()) {
            if (!(other instanceof NPC npc) || other == unit || other.isDead()) {
                continue;
            }
            if (GameObjectCamp.isEnemy(unit.getCamp(), other.getCamp())) {
                continue;
            }
            if (!isAltarBuilding(npc)) {
                continue;
            }

            boolean hasMonster = npc.hasHoldNpcState();
            if (altarStateFilter == 1 && hasMonster) {
                continue;
            }
            if (altarStateFilter == 2 && !hasMonster) {
                continue;
            }

            double d2 = RobotBtUtil.dist2(unit, other);
            if (d2 > r2) {
                continue;
            }
            if (d2 < bestD2) {
                bestD2 = d2;
                best = other;
            }
        }

        if (best == null) {
            return Result.FAILURE;
        }

        session.setLockedTarget(playerGuid, best.getObjectId());
        return Result.SUCCESS;
    }

    private static boolean isAltarBuilding(NPC npc) {
        if (npc == null) {
            return false;
        }
        UnitConfigManager.UnitConfig cfg = UnitConfigManager.getInstance().getNpcConfigByTypeId(npc.getNpcTypeId());
        return cfg != null && cfg.npcCate == 3 && cfg.npcCateChild == 10;
    }
}
