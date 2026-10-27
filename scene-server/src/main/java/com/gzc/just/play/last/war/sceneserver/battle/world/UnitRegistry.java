package com.gzc.just.play.last.war.sceneserver.battle.world;

import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.effect.StatusEffectManager;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnitListener;
import com.gzc.just.play.last.war.sceneserver.skill.SkillManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Collection;
import java.util.Set;
import java.util.HashSet;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 战斗世界对象注册表：集中管理 unit 与其关联的技能/状态管理器，并提供 unit->session 反查。
 * <p>
 * 说明：本类内部使用 ConcurrentHashMap，但业务语义上仍推荐“所有写入发生在 battle 虚拟线程”。
 */
public class UnitRegistry {

    private static final Logger logger = LoggerFactory.getLogger(UnitRegistry.class);

    private static final ConcurrentHashMap<Long, BattleSession> UNIT_TO_SESSION = new ConcurrentHashMap<>();

    private final BattleSession session;

    private final ConcurrentHashMap<Long, GameUnit> units = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<Long, SkillManager> unitSkillManagers = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<Long, StatusEffectManager> unitStatusEffectManagers = new ConcurrentHashMap<>();

    public UnitRegistry(BattleSession session) {
        this.session = session;
    }

    public static BattleSession getSessionByUnitId(long objGuid) {
        if (objGuid <= 0) {
            return null;
        }
        return UNIT_TO_SESSION.get(objGuid);
    }

    public ConcurrentHashMap<Long, GameUnit> getUnitsMap() {
        return units;
    }

    public Collection<GameUnit> getAllUnits() {
        return units.values();
    }

    public GameUnit getUnit(long objGuid) {
        if (objGuid <= 0) {
            return null;
        }
        return units.get(objGuid);
    }

    public int getUnitCount() {
        return units.size();
    }

    public Set<Long> snapshotUnitIds() {
        return new HashSet<>(units.keySet());
    }

    public SkillManager getSkillManager(long objGuid) {
        return unitSkillManagers.get(objGuid);
    }

    public StatusEffectManager getStatusEffectManager(long objGuid) {
        return unitStatusEffectManagers.get(objGuid);
    }

    public void registerUnit(GameUnit unit, GameUnitListener listener) {
        if (unit == null) {
            return;
        }
        long objGuid = unit.getObjectId();
        if (objGuid <= 0) {
            return;
        }

        // 对齐 C++ AddNPC/EnterBattle 的查重（eEC_GameObjectAlreadyExist）：
        // 静态建筑的 objguid 由配置的 objIdx 决定，重复 objIdx 会让后注册的静默顶掉前一个，
        // 这里至少把覆盖暴露出来（C++ 是直接失败，Java 侧暂保持覆盖语义只加日志）。
        GameUnit previous = units.put(objGuid, unit);
        if (previous != null && previous != unit) {
            logger.error("[UNIT_REGISTRY] duplicate objGuid={} registered, previous unit replaced "
                    + "(check MapObjCfg objIdx uniqueness or guid generator)", objGuid);
        }
        UNIT_TO_SESSION.put(objGuid, session);

        unitSkillManagers.computeIfAbsent(objGuid,
                k -> new SkillManager(unit, this::getAllUnits, session.getSkillConfig()));
        unitStatusEffectManagers.computeIfAbsent(objGuid, k -> new StatusEffectManager(unit));

        if (listener != null) {
            unit.addListener(listener);
        }

        try {
            unit.initialize();
        } catch (Exception e) {
            logger.error("registerUnit initialize failed: battleId={} unitId={}", session.getBattleId(), objGuid, e);
        }
    }

    /**
     * 从注册表移除单位，并清理关联管理器与反查索引。
     *
     * @return 被移除的 unit（可能为 null）
     */
    public GameUnit unregisterUnit(long objGuid) {
        if (objGuid <= 0) {
            return null;
        }

        GameUnit removed = units.remove(objGuid);

        UNIT_TO_SESSION.remove(objGuid);
        unitSkillManagers.remove(objGuid);
        unitStatusEffectManagers.remove(objGuid);

        return removed;
    }

    public void clearUnitToSessionBindings() {
        for (Long objGuid : units.keySet()) {
            if (objGuid != null) {
                UNIT_TO_SESSION.remove(objGuid);
            }
        }
    }
}
