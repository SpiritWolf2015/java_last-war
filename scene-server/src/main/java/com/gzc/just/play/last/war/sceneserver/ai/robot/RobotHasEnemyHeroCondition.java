package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS;
import com.gzc.just.play.last.war.sceneserver.ai.ConditionNode;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * 对齐 C++ `SSBTreeCon_HasEnemyHero(80023)`：在一定半径内寻找敌方 Hero 并锁定。
 * <p>
 * C++ 参数语义：{@code parameters[0] * 100} 作为半径。
 */
public class RobotHasEnemyHeroCondition extends ConditionNode {

    private static final long LOCK_COOLDOWN_MS = 500;

    /** 文档语义：parameters[0] * 100。若 <=0 则回退默认范围。 */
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

        // 已有锁定目标且有效，则认为满足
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

        long now = System.currentTimeMillis();
        if (now - lastLockAt < LOCK_COOLDOWN_MS) {
            return Result.RUNNING;
        }

        // 通过输入消息走同一套锁定链路（对齐 C++：行为树只发 Ask*）。
        GCToSS.LockTar lock = GCToSS.LockTar.newBuilder().setGuid(best.getObjectId()).build();
        session.submitMessage(playerGuid, GCToSS.MsgNum.eMsgToGSToSSFromGC_AskLockTarget_VALUE, lock.toByteArray());
        lastLockAt = now;

        return Result.SUCCESS;
    }
}
