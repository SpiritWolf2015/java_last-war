package com.gzc.just.play.last.war.sceneserver.battle.target;

import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import org.springframework.stereotype.Service;

import java.util.Objects;

/**
 * battle 目标选择服务：统一承接“锁定目标优先；否则按仇恨优先级 + 距离”选敌语义。
 */
@Service
public class TargetSelectionService {

    private static final double DEFAULT_MAX_ACQUIRE_RANGE = 60.0;

    private final HatePolicy hatePolicy;

    public TargetSelectionService(HatePolicy hatePolicy) {
        this.hatePolicy = Objects.requireNonNull(hatePolicy, "hatePolicy");
    }

    public long resolveAttackTargetObjGuid(BattleSession session, GameUnit attacker, long playerGuid) {
        if (session == null || attacker == null || attacker.isDead() || playerGuid <= 0) {
            return 0L;
        }

        Long locked = session.getLockedTarget(playerGuid);
        if (locked != null && locked > 0) {
            GameUnit lockedTarget = session.getUnit(locked);
            if (lockedTarget != null
                    && !lockedTarget.isDead()
                    && GameObjectCamp.isEnemy(attacker.getCamp(), lockedTarget.getCamp())) {
                return locked;
            }
        }

        double ax = attacker.getPosX();
        double az = attacker.getPosZ();
        double maxR2 = DEFAULT_MAX_ACQUIRE_RANGE * DEFAULT_MAX_ACQUIRE_RANGE;

        long bestObjGuid = 0L;
        int bestHate = Integer.MAX_VALUE;
        double bestD2 = Double.MAX_VALUE;

        for (GameUnit unit : session.getAllUnits()) {
            if (unit == null || unit.isDead() || unit.getObjectId() == attacker.getObjectId()) {
                continue;
            }
            if (!GameObjectCamp.isEnemy(attacker.getCamp(), unit.getCamp())) {
                continue;
            }

            double dx = unit.getPosX() - ax;
            double dz = unit.getPosZ() - az;
            double d2 = dx * dx + dz * dz;
            if (d2 > maxR2) {
                continue;
            }

            int hate = hatePolicy.getHateLevel(session, attacker, unit);
            if (hate < bestHate || (hate == bestHate && d2 < bestD2)) {
                bestHate = hate;
                bestD2 = d2;
                bestObjGuid = unit.getObjectId();
            }
        }

        return bestObjGuid;
    }
}
