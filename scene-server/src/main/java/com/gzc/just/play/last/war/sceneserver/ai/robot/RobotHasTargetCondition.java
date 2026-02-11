package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.sceneserver.ai.ConditionNode;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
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

    /** 文档语义：parameters[0] * 100。若 <=0 则回退默认范围。 */
    private final int radiusFactor;

    /** 1 敌建筑 / 2 敌英雄 / 3 敌兵 / 4 野怪。 */
    private final int targetType;

    public RobotHasTargetCondition(String name, int radiusFactor, int targetType) {
        super(name);
        this.radiusFactor = radiusFactor;
        this.targetType = targetType;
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

        double r = radiusFactor > 0 ? (double) radiusFactor * 100.0 : 60.0;
        double r2 = r * r;

        // 1) 已有锁定目标且满足条件，直接通过
        Long locked = session.getLockedTarget(playerGuid);
        if (locked != null && locked > 0) {
            GameUnit t = session.getUnit(locked);
            if (t != null && !t.isDead() && isCandidate(unit, t)) {
                if (RobotBtUtil.dist2(unit, t) <= r2) {
                    return Result.SUCCESS;
                }
            }
        }

        // 2) 在范围内找最近的目标并锁定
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
        session.setLockedTarget(playerGuid, best.getObjectId());
        return Result.SUCCESS;
    }

    private boolean isCandidate(GameUnit self, GameUnit other) {
        if (self == null || other == null) {
            return false;
        }

        return switch (targetType) {
            case 1 -> other.getObjectType() == GameObjectType.BUILDING
                    && GameObjectCamp.isEnemy(self.getCamp(), other.getCamp());
            case 2 -> other.isHero() && GameObjectCamp.isEnemy(self.getCamp(), other.getCamp());
            case 3 -> other.isSoldier() && GameObjectCamp.isEnemy(self.getCamp(), other.getCamp());
            case 4 -> other.getObjectType() == GameObjectType.MONSTER;
            default -> false;
        };
    }
}
