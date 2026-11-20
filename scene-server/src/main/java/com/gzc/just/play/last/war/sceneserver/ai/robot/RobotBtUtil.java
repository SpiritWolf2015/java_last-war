package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.sceneserver.battle.world.BattleConfigLookup;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleContextView;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleIdentityAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattlePlayerIntentLookup;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleRobotSkillMemoryAccess;
import com.gzc.just.play.last.war.sceneserver.config.SkillConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.UnitConfigManager;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnitService;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;

final class RobotBtUtil {

    private RobotBtUtil() {
    }

    static BattleContextView sessionOf(GameUnit unit) {
        if (unit == null) {
            return null;
        }
        return GameUnitService.getSession(unit);
    }

    /**
     * 取本场战斗的机器人行为树状态（按单位 objGuid）。
     *
     * <p>状态容器由战斗对象图持有；无 session（单测未注册）时返回 null，由节点既有
     * null 兜底处理，SHALL NOT 回退到进程级静态表。
     */
    static RobotSkillMemory.Memory memoryOf(GameUnit unit) {
        BattleRobotSkillMemoryAccess access = sessionOf(unit);
        return access == null ? null : access.robotSkillMemoryStore().of(unit.getObjectId());
    }

    /**
     * 取进程级单例（技能配置）。行为树节点是每次 tick 新建的轻量对象、不走容器，
     * 因此从节点持有的 unit 反查所属 session；无 session（例如单测未注册）时显式 new 一份。
     */
    /**
     * 取进程级单例（单位/英雄配置）。同 {@link #skillConfigOf(GameUnit)}。
     */
    static UnitConfigManager unitConfigOf(GameUnit unit) {
        BattleConfigLookup session = sessionOf(unit);
        return session != null ? session.getUnitConfig() : new UnitConfigManager();
    }

    static SkillConfigManager skillConfigOf(GameUnit unit) {
        BattleConfigLookup session = sessionOf(unit);
        return session != null ? session.getSkillConfig() : new SkillConfigManager();
    }

    /**
     * 返回单位所属玩家的 guid。
     *
     * <p>优先直接读英雄自身的 userId（对齐 C++ {@code CSSHero} 持有所属玩家），
     * 只有当单位不是英雄或 userId 缺失时才回退到玩家映射表反查——
     * 这样调用方不必为了拿玩家 guid 而持有整个战斗根对象。
     *
     * @param unit 战斗单位
     * @return 玩家 guid；取不到时返回 null
     */
    static Long playerGuidOf(GameUnit unit) {
        if (unit == null) {
            return null;
        }
        if (unit instanceof Hero hero && hero.getUserId() > 0) {
            return hero.getUserId();
        }
        long objGuid = unit.getObjectId();
        if (objGuid <= 0) {
            return null;
        }
        BattlePlayerIntentLookup session = sessionOf(unit);
        return session == null ? null : session.resolvePlayerGuidByHeroObjGuid(objGuid);
    }

    static long nowMillis(BattleIdentityAccess session, GameUnit unit) {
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
