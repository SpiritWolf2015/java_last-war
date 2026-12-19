package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.sceneserver.ai.ConditionNode;
import com.gzc.just.play.last.war.sceneserver.ai.Result;
import com.gzc.just.play.last.war.sceneserver.battle.system.CampRelationService;
import com.gzc.just.play.last.war.sceneserver.battle.system.GameUnitQueryService;
import com.gzc.just.play.last.war.sceneserver.battle.system.NpcAiKindService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleUnitLookup;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameUnitWriteDao;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectType;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * 对齐 C++ `SSBTreeCon_HasTarget(80025)`：
 * <pre>
 * parameters[0]：半径系数（C++ 语义：*100）
 * parameters[1]：目标类型：1 敌建筑 / 2 敌英雄 / 3 敌兵 / 4 野怪
 * </pre>
 *
 * <p>注意：该节点在 C++ 中会直接挑选并更新 LockedTarget（非纯判断）。</p>
 */
public class RobotHasTargetCondition extends ConditionNode {

    private final GameUnitQueryService gameUnitQueryService;

    private final GameUnitWriteDao gameUnitWriteDao;

    private final CampRelationService campRelationService;

    private final NpcAiKindService npcAiKindService;

    /** 文档语义：parameters[0] * 100。若 <=0 则回退默认范围。 */
    private final int radiusFactor;

    /** 1 敌建筑 / 2 敌英雄 / 3 敌兵 / 4 野怪。 */
    private final int targetType;

    public RobotHasTargetCondition(String name, int radiusFactor, int targetType, BattleAiNodeDeps deps) {
        super(name);
        this.gameUnitQueryService = deps.getGameUnitQueryService();
        this.gameUnitWriteDao = deps.getGameUnitWriteDao();
        this.campRelationService = deps.getCampRelationService();
        this.npcAiKindService = deps.getNpcAiKindService();
        this.radiusFactor = radiusFactor;
        this.targetType = targetType;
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

        double r = radiusFactor > 0 ? (double) radiusFactor * 100.0 : 60.0;
        double r2 = r * r;

        // 对齐 C++：每次都重新扫描范围内合法候选，并把最近目标写回 LockedTarget。
        // 不能因为旧锁定仍然合法就直接 SUCCESS，否则会把旧目标黏住。
        // 1) 在范围内找最近的目标并锁定
        GameUnit best = null;
        double bestD2 = Double.MAX_VALUE;

        for (GameUnit other : session.getAllUnits()) {
            if (other == null || other == unit) {
                continue;
            }
            if (other.isDead()) {
                continue;
            }
            if (!isCandidate(unit, other)) {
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

        // 对齐 C++：直接更新锁定目标（不依赖输入消息被消费）。
        gameUnitWriteDao.setLockedTargetObjGuid(unit, best.getObjectId());
        return Result.SUCCESS;
    }

    private boolean isCandidate(GameUnit self, GameUnit other) {
        if (self == null || other == null) {
            return false;
        }

        var switchKey = targetType;
        if (switchKey == 1) {
            return other.getObjectType() == GameObjectType.BUILDING
                && campRelationService.isEnemy(self.getCamp(), other.getCamp());
        } else if (switchKey == 2) {
            return gameUnitQueryService.isHero(other) && campRelationService.isEnemy(self.getCamp(), other.getCamp());
        } else if (switchKey == 3) {
            return npcAiKindService.isSoldier(other) && campRelationService.isEnemy(self.getCamp(), other.getCamp());
        } else if (switchKey == 4) {
            return other.getObjectType() == GameObjectType.MONSTER;
        }
        return false;
    }
}
