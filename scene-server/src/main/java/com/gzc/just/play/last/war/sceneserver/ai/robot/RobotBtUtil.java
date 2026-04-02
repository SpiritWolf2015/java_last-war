package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

final class RobotBtUtil {

    private RobotBtUtil() {
    }

    static BattleSession sessionOf(GameUnit unit) {
        if (unit == null) {
            return null;
        }
        return BattleSession.getSessionByUnitId(unit.getObjectId());
    }

    static Long playerGuidOf(BattleSession session, GameUnit unit) {
        if (session == null || unit == null) {
            return null;
        }
        long objGuid = unit.getObjectId();
        if (objGuid <= 0) {
            return null;
        }
        return session.resolvePlayerGuidByHeroObjGuid(objGuid);
    }

    static long nowMillis(BattleSession session, GameUnit unit) {
        long battleNow = session != null ? session.getCurrentBattleTimeMillis() : 0L;
        if (battleNow > 0L) {
            return battleNow;
        }
        return System.currentTimeMillis();
    }

    static double dist2(GameUnit a, GameUnit b) {
        if (a == null || b == null) {
            return Double.MAX_VALUE;
        }
        double dx = a.getPosX() - b.getPosX();
        double dz = a.getPosZ() - b.getPosZ();
        return dx * dx + dz * dz;
    }
}
