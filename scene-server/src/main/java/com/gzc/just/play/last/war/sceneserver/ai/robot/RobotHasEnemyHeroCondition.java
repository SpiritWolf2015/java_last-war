package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS;
import com.gzc.just.play.last.war.sceneserver.ai.ConditionNode;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * 瀵归綈 C++ `SSBTreeCon_HasEnemyHero(80023)`锛氬湪涓€瀹氬崐寰勫唴瀵绘壘鏁屾柟 Hero 骞堕攣瀹氥€?
 * <p>
 * C++ 鍙傛暟璇箟锛歿@code parameters[0] * 100} 浣滀负鍗婂緞銆?
 */
public class RobotHasEnemyHeroCondition extends ConditionNode {

    private static final long LOCK_COOLDOWN_MS = 500;

    /** 鏂囨。璇箟锛歱arameters[0] * 100銆傝嫢 <=0 鍒欏洖閫€榛樿鑼冨洿銆?*/
    private final int radiusFactor;

    private long lastLockAt = 0;

    public RobotHasEnemyHeroCondition(String name, int radiusFactor) {
        super(name);
        this.radiusFactor = radiusFactor;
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

        // 宸叉湁閿佸畾鐩爣涓旀湁鏁堬紝鍒欒涓烘弧瓒?
        Long locked = session.getLockedTarget(playerGuid);
        GameUnit lockedUnit = (locked != null && locked > 0) ? session.getUnit(locked) : null;
        if (lockedUnit != null && !lockedUnit.isDead() && lockedUnit.isHero() && GameObjectCamp.isEnemy(unit.getCamp(), lockedUnit.getCamp())) {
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
            if (!other.isHero() || other.isDead()) {
                continue;
            }
            if (!GameObjectCamp.isEnemy(unit.getCamp(), other.getCamp())) {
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

        long now = RobotBtUtil.nowMillis(session, unit);
        if (now - lastLockAt < LOCK_COOLDOWN_MS) {
            return Result.RUNNING;
        }

        // 閫氳繃杈撳叆娑堟伅璧板悓涓€濂楅攣瀹氶摼璺紙瀵归綈 C++锛氳涓烘爲鍙彂 Ask*锛夈€?
        GCToSS.LockTar lock = GCToSS.LockTar.newBuilder().setGuid(best.getObjectId()).build();
        session.submitMessage(playerGuid, GCToSS.MsgNum.eMsgToGSToSSFromGC_AskLockTarget_VALUE, lock.toByteArray());
        lastLockAt = now;

        return Result.SUCCESS;
    }
}

