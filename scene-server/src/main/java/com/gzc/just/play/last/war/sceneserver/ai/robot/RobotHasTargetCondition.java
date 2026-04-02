package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.sceneserver.ai.ConditionNode;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectType;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * 瀵归綈 C++ `SSBTreeCon_HasTarget(80025)`锛?
 * <pre>
 * parameters[0]锛氬崐寰勭郴鏁帮紙C++ 璇箟锛?100锛?
 * parameters[1]锛氱洰鏍囩被鍨嬶細1 鏁屽缓绛?/ 2 鏁岃嫳闆?/ 3 鏁屽叺 / 4 閲庢€?
 * </pre>
 *
 * <p>娉ㄦ剰锛氳鑺傜偣鍦?C++ 涓細鐩存帴鎸戦€夊苟鏇存柊 LockedTarget锛堥潪绾垽鏂級銆?/p>
 */
public class RobotHasTargetCondition extends ConditionNode {

    /** 鏂囨。璇箟锛歱arameters[0] * 100銆傝嫢 <=0 鍒欏洖閫€榛樿鑼冨洿銆?*/
    private final int radiusFactor;

    /** 1 鏁屽缓绛?/ 2 鏁岃嫳闆?/ 3 鏁屽叺 / 4 閲庢€€?*/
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

        // 1) 宸叉湁閿佸畾鐩爣涓旀弧瓒虫潯浠讹紝鐩存帴閫氳繃
        Long locked = session.getLockedTarget(playerGuid);
        if (locked != null && locked > 0) {
            GameUnit t = session.getUnit(locked);
            if (t != null && !t.isDead() && isCandidate(unit, t)) {
                if (RobotBtUtil.dist2(unit, t) <= r2) {
                    return Result.SUCCESS;
                }
            }
        }

        // 2) 鍦ㄨ寖鍥村唴鎵炬渶杩戠殑鐩爣骞堕攣瀹?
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

        // 瀵归綈 C++锛氱洿鎺ユ洿鏂伴攣瀹氱洰鏍囷紙涓嶄緷璧栬緭鍏ユ秷鎭娑堣垂锛夈€?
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
