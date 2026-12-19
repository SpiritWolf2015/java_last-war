package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.sceneserver.ai.ConditionNode;
import com.gzc.just.play.last.war.sceneserver.ai.Result;
import com.gzc.just.play.last.war.sceneserver.battle.system.CampRelationService;
import com.gzc.just.play.last.war.sceneserver.battle.system.GameUnitQueryService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleUnitLookup;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameUnitWriteDao;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * 对齐 C++ `SSBTreeCon_HasEnemyHero(80023)`：在一定半径内寻找敌方 Hero 并锁定。
 * <p>
 * C++ 参数语义：{@code parameters[0] * 100} 作为半径。
 */
public class RobotHasEnemyHeroCondition extends ConditionNode {

    private final GameUnitQueryService gameUnitQueryService;

    private final GameUnitWriteDao gameUnitWriteDao;

    private final CampRelationService campRelationService;

    /** 文档语义：parameters[0] * 100。若 <=0 则回退默认范围。 */
    private final int radiusFactor;

    public RobotHasEnemyHeroCondition(String name, int radiusFactor, BattleAiNodeDeps deps) {
        super(name);
        this.gameUnitQueryService = deps.getGameUnitQueryService();
        this.gameUnitWriteDao = deps.getGameUnitWriteDao();
        this.campRelationService = deps.getCampRelationService();
        this.radiusFactor = radiusFactor;
    }

    @Override
    public Result tick(GameUnit unit, long deltaTime) {
        BattleUnitLookup session = gameUnitQueryService.getUnitLookup(unit);
        if (session == null || unit == null || unit.isDead()) {
            return Result.FAILURE;
        }

        Long playerGuid = RobotBtUtil.playerGuidOf(unit);
        if (playerGuid == null || playerGuid <= 0) {
            return Result.FAILURE;
        }

        // 已有锁定目标且有效，则认为满足
        long locked = unit.getLockedTargetObjGuid();
        GameUnit lockedUnit = (locked > 0) ? session.getUnit(locked) : null;
        if (lockedUnit != null && !lockedUnit.isDead() && gameUnitQueryService.isHero(lockedUnit)
            && campRelationService.isEnemy(unit.getCamp(), lockedUnit.getCamp())) {
            return Result.SUCCESS;
        }

        double r = radiusFactor > 0 ? (double) radiusFactor * 100.0 : 60.0;
        double r2 = r * r;

        GameUnit best = null;
        double bestD2 = Double.MAX_VALUE;

        for (GameUnit other : session.getAllUnits()) {
            if (other == null || other == unit) {
                continue;
            }
            if (!gameUnitQueryService.isHero(other) || other.isDead()) {
                continue;
            }
            if (!campRelationService.isEnemy(unit.getCamp(), other.getCamp())) {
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

        // 对齐 C++：条件节点命中时立即写入 LockedTargetGUID。
        gameUnitWriteDao.setLockedTargetObjGuid(unit, best.getObjectId());
        return Result.SUCCESS;

    }
}
