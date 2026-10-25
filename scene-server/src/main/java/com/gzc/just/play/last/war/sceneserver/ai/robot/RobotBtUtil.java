package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.config.SkillConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.UnitConfigManager;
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

    /**
     * 取进程级单例（技能配置）。行为树节点是每次 tick 新建的轻量对象、不走容器，
     * 因此从节点持有的 unit 反查所属 session；无 session（例如单测未注册）时显式 new 一份。
     */
    /**
     * 取进程级单例（单位/英雄配置）。同 {@link #skillConfigOf(GameUnit)}。
     */
    static UnitConfigManager unitConfigOf(GameUnit unit) {
        BattleSession session = sessionOf(unit);
        return session != null ? session.getUnitConfig() : new UnitConfigManager();
    }

    static SkillConfigManager skillConfigOf(GameUnit unit) {
        BattleSession session = sessionOf(unit);
        return session != null ? session.getSkillConfig() : new SkillConfigManager();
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
