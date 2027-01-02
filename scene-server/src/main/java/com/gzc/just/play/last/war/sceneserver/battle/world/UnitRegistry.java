package com.gzc.just.play.last.war.sceneserver.battle.world;

import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.LongSupplier;
import javax.inject.Inject;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.system.GameUnitQueryService;
import com.gzc.just.play.last.war.sceneserver.battle.system.StatusTypeService;
import com.gzc.just.play.last.war.sceneserver.config.SkillConfigLookup;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnitListener;
import com.gzc.just.play.last.war.sceneserver.process.SkillManager;
import com.gzc.just.play.last.war.sceneserver.process.StatusEffectManager;
import com.gzc.just.play.last.war.sceneserver.process.UnitSkillManagerAccess;
import com.gzc.just.play.last.war.sceneserver.process.UnitStatusEffectAccess;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameUnitQueryAccess;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessStatusTypeQueryDao;
import com.gzc.just.play.last.war.sceneserver.skill.factory.BattleSkillFactory;

/**
 * 战斗世界对象注册表：集中管理 unit 与其关联的技能/状态管理器。
 *
 * <p>本注册表只维护「本场战斗内」的索引，不提供任何进程级反查——单位所属战斗由构造注入
 * （对齐 C++ CSSGameObject::m_pcBattle / GetCurBattle()），见 BattleCapabilityBundle / GameUnit#getSession()。
 * <p>
 * 说明：容器为普通 HashMap（对齐 C++ battle 逻辑层无锁），所有读写 SHALL 发生在 battle 虚拟线程；
 * 外部线程写入 SHALL 经 battle command 通道，不得依赖并发容器兜底。
 *
 * <p>依赖经构造器显式声明：技能配置与 battleId 供应器由装配方传入，本类 SHALL NOT 持有战斗根对象。
 */
@BattleScope
public class UnitRegistry implements BattleUnitLookup, InBattleService {

    /** 状态类型判定服务，由编译期图注入。 */
    /** 战斗内值对象构造能力，由编译期图注入。 */
    private final BattleValueFactoryAccess battleValueFactoryAccess;

    private final StatusTypeService statusTypeService;

    /** GameUnit 运行态查询窄接口，由编译期图注入。 */
    private final ProcessGameUnitQueryAccess processGameUnitQueryAccess;

    private final GameUnitQueryService gameUnitQueryService;

    private final GameUnitWriteDao gameUnitWriteDao;

    private static final Logger LOGGER = LoggerFactory.getLogger(UnitRegistry.class);

    private final SkillConfigLookup skillConfig;

    private final LongSupplier battleIdSupplier;
    private final BattleSkillFactory skillFactory;

    private final UnitTable unitTable;

    private final ProcessStatusTypeQueryDao statusTypeQueryDao;

    private final Map<Long, UnitSkillManagerAccess> unitSkillManagers = new HashMap<>();

    private final Map<Long, UnitStatusEffectAccess> unitStatusEffectManagers = new HashMap<>();

    /**
     * @param skillConfig 技能配置（进程级单例，装配期注入）
     * @param battleIdSupplier battleId 延迟取值（构造期 battleId 尚未赋值）
     * @param unitTable 本场唯一持有单位实体引用的 dao 层内存表
     */
    @Inject
    public UnitRegistry(SkillConfigLookup skillConfig, LongSupplier battleIdSupplier,
                BattleSkillFactory skillFactory, UnitTable unitTable,
            GameUnitQueryService gameUnitQueryService, GameUnitWriteDao gameUnitWriteDao,
            ProcessStatusTypeQueryDao statusTypeQueryDao, ProcessGameUnitQueryAccess processGameUnitQueryAccess,
                StatusTypeService statusTypeService, BattleValueFactoryAccess battleValueFactoryAccess) {
        this.battleValueFactoryAccess = battleValueFactoryAccess;
        this.statusTypeService = statusTypeService;
        this.processGameUnitQueryAccess = processGameUnitQueryAccess;
        this.gameUnitQueryService = gameUnitQueryService;
        this.gameUnitWriteDao = gameUnitWriteDao;
        this.skillConfig = skillConfig;
        this.battleIdSupplier = battleIdSupplier;
        this.skillFactory = skillFactory;
        this.unitTable = unitTable;
        this.statusTypeQueryDao = statusTypeQueryDao;
    }

    public Map<Long, GameUnit> getUnitsMap() {
        return unitTable.asMap();
    }

    public Collection<GameUnit> getAllUnits() {
        return unitTable.allUnits();
    }

    public GameUnit getUnit(long objGuid) {
        if (objGuid <= 0) {
            return null;
        }
        return unitTable.getUnit(objGuid);
    }

    public int getUnitCount() {
        return unitTable.unitCount();
    }

    public Set<Long> snapshotUnitIds() {
        return unitTable.snapshotIds();
    }

    public UnitSkillManagerAccess getSkillManager(long objGuid) {
        return unitSkillManagers.get(objGuid);
    }

    public UnitStatusEffectAccess getStatusEffectManager(long objGuid) {
        return unitStatusEffectManagers.get(objGuid);
    }

    /**
     * 注册单位到本场战斗世界。
     *
     * <p>对齐 C++ AddNPC / EnterBattle 的查重（eEC_GameObjectAlreadyExist）：objguid 已被另一个
     * 单位占用时 SHALL NOT 覆盖，返回 false 由调用方跳过后续动作——C++ 是 delete 掉刚创建的对象后
     * 返回 NULL（SSBattle.cpp:1452-1458），调用方据此 continue（兵线 SSBattle_Func.cpp:132-139、
     * 野怪 SSBattle_Scene.cpp:298、祭坛兵 SSBattle_Scene.cpp:385-392）。
     *
     * <p>例外：占用的就是同一个单位对象时视为幂等成功（C++ 不存在二次注册，Java 装配流程可能出现）。
     *
     * @return true 注册成功（含幂等重复注册）；false 撞号，注册被拒绝
     */
    public boolean registerUnit(GameUnit unit, GameUnitListener listener) {
        if (unit == null) {
            return false;
        }
        long objGuid = unit.getObjectId();
        if (objGuid <= 0) {
            return false;
        }

        // 对齐 C++ AddNPC/EnterBattle 的查重（eEC_GameObjectAlreadyExist）：
        // 静态建筑的 objguid 由配置的 objIdx 决定，重复 objIdx 会让后注册的静默顶掉前一个，
        // 这里至少把覆盖暴露出来（C++ 是直接失败，Java 侧暂保持覆盖语义只加日志）。
        GameUnit previous = unitTable.getUnit(objGuid);
        if (previous != null) {
            if (previous == unit) {
                return true;
            }
            LOGGER.error("[UNIT_REGISTRY] duplicate objGuid={} rejected, previous unit kept "
                + "(check MapObjCfg objIdx uniqueness or guid generator)", objGuid);
            return false;
        }

        if (!unitTable.register(unit)) {
            return false;
        }

        if (!unitSkillManagers.containsKey(objGuid)) {
            unitSkillManagers.put(objGuid,
                new SkillManager(unit,
                                new AllUnitsSupplier(this),
                            skillConfig,
                        skillFactory,
                    processGameUnitQueryAccess, battleValueFactoryAccess));
        }
        if (!unitStatusEffectManagers.containsKey(objGuid)) {
            unitStatusEffectManagers.put(objGuid,
                        new StatusEffectManager(unit,
                    statusTypeQueryDao,
                processGameUnitQueryAccess, statusTypeService));
        }

        if (listener != null) {
            gameUnitWriteDao.addListener(unit, listener);
        }

        try {
            // 未持有战斗上下文的占位单位（getCombatAccess() 为 null）跳过初始化，
            // 保持与迁移前 initialize() 对其 no-op 的等价行为
            BattleCombatAccess combatAccess = gameUnitQueryService.getCombatAccess(unit);
            if (combatAccess != null) {
                combatAccess.initialize(unit);
            }
        } catch (Exception e) {
            LOGGER.error("registerUnit initialize failed: battleId={} unitId={}", battleIdSupplier.getAsLong(),
                objGuid, e);
        }
        return true;
    }

    /**
     * 从注册表移除单位，并清理关联管理器。
     *
     * @return 被移除的 unit（可能为 null）
     */
    public GameUnit unregisterUnit(long objGuid) {
        if (objGuid <= 0) {
            return null;
        }

        GameUnit removed = unitTable.unregister(objGuid);

        unitSkillManagers.remove(objGuid);
        unitStatusEffectManagers.remove(objGuid);

        return removed;
    }

}
