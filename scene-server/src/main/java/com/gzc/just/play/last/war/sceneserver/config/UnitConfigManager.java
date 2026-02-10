package com.gzc.just.play.last.war.sceneserver.config;

import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectType;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.NPC;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 单位配置管理器（迁移中间态）：承载单位体型/碰撞/视野等“非技能类”配置。
 * <p>
 * 目标：逐步替换 {@link GameUnit} / {@link com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession}
 * 中对碰撞半径与碰撞组的硬编码近似，使其可以按 C++ 配置表对齐。
 * <p>
 * 说明：当前仅提供内存注册（供测试/增量接入使用）；后续可接入配置下行或文件加载。
 */
public class UnitConfigManager {

    public static final class UnitConfig {
        public double collisionRadius;
        public GameUnit.ImpactType impactType;
        public GameUnit.ImpactGroup impactGroup;
        public long visibilityRange;

        public UnitConfig() {
        }

        public UnitConfig(double collisionRadius, GameUnit.ImpactType impactType, GameUnit.ImpactGroup impactGroup, long visibilityRange) {
            this.collisionRadius = collisionRadius;
            this.impactType = impactType;
            this.impactGroup = impactGroup;
            this.visibilityRange = visibilityRange;
        }
    }

    private static final UnitConfigManager INSTANCE = new UnitConfigManager();

    public static UnitConfigManager getInstance() {
        return INSTANCE;
    }

    private final Map<Integer, UnitConfig> heroCfgByTypeId = new ConcurrentHashMap<>();
    private final Map<Integer, UnitConfig> npcCfgByTypeId = new ConcurrentHashMap<>();
    private final Map<GameObjectType, UnitConfig> defaultCfgByObjType = new ConcurrentHashMap<>();

    private UnitConfigManager() {
    }

    public void registerHeroConfig(int heroTypeId, UnitConfig cfg) {
        if (heroTypeId > 0 && cfg != null) {
            heroCfgByTypeId.put(heroTypeId, cfg);
        }
    }

    public void registerNpcConfig(int npcTypeId, UnitConfig cfg) {
        if (npcTypeId > 0 && cfg != null) {
            npcCfgByTypeId.put(npcTypeId, cfg);
        }
    }

    public void registerDefaultByObjType(GameObjectType type, UnitConfig cfg) {
        if (type != null && cfg != null) {
            defaultCfgByObjType.put(type, cfg);
        }
    }

    public UnitConfig getConfig(GameUnit unit) {
        if (unit == null) {
            return null;
        }

        if (unit instanceof Hero h) {
            UnitConfig cfg = heroCfgByTypeId.get(h.getHeroTypeId());
            if (cfg != null) {
                return cfg;
            }
        }

        if (unit instanceof NPC n) {
            UnitConfig cfg = npcCfgByTypeId.get(n.getNpcTypeId());
            if (cfg != null) {
                return cfg;
            }
        }

        GameObjectType t = unit.getObjectType();
        if (t == null) {
            return null;
        }
        return defaultCfgByObjType.get(t);

    }

    /**
     * 将配置应用到 unit 的运行时字段（推荐在创建/注册 unit 时调用一次）。
     */
    public void applyTo(GameUnit unit) {
        UnitConfig cfg = getConfig(unit);
        if (cfg == null || unit == null) {
            return;
        }

        if (cfg.collisionRadius > 0) {
            unit.setCollisionRadius(cfg.collisionRadius);
        }
        if (cfg.impactType != null) {
            unit.setImpactType(cfg.impactType);
        }
        if (cfg.impactGroup != null) {
            unit.setImpactGroupId(cfg.impactGroup);
        }
        if (cfg.visibilityRange > 0) {
            unit.setVisibilityRange(cfg.visibilityRange);
        }
    }
}
