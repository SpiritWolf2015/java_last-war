package com.gzc.just.play.last.war.sceneserver.passive;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import javax.inject.Inject;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.common.layer.process.ProcessService;
import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.system.GameUnitQueryService;
import com.gzc.just.play.last.war.sceneserver.battle.system.PassiveSkillConfigService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleConfigLookup;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleEffectChainAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleIdentityAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleNotifyGateway;
import com.gzc.just.play.last.war.sceneserver.config.UnitConfig;
import com.gzc.just.play.last.war.sceneserver.config.UnitConfigManager;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.process.PassiveSkillConfigManager;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameUnitQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessPassiveSkillConfigQueryDao;

/**
 * 被动技能管理器（对齐 C++ CSSPassiveSkillMgr 的最小闭环）。
 * <p>
 * 能力：
 * - Add/Remove 被动技能实例（返回 uniqueId）
 * - 根据触发类型派发触发事件
 * - 心跳驱动：处理延迟删除 +（可选）心跳触发
 */
@BattleScope
public class PassiveSkillManager implements ProcessService {

    /** GameUnit 运行态查询 dao，由编译期图注入。 */
    private final ProcessGameUnitQueryDao processGameUnitQueryDao;

    private final GameUnitQueryService gameUnitQueryService;

    private final PassiveSkillConfigService passiveSkillConfigService;

    private static final Logger LOGGER = LoggerFactory.getLogger(PassiveSkillManager.class);

    private final BattleIdentityAccess identity;

    private final BattleConfigLookup configLookup;

    private final BattleEffectChainAccess effectChain;

    /** 供工厂创建 PassiveSkillInstance 时注入，本类不直接调用其方法。 */
    private final BattleNotifyGateway notifyGateway;

    private final PassiveSkillConfigManager cfgMgr;

    /** 被动技能配置 pojo 的 dao 具名查询入口，由编译期图注入。 */
    private final ProcessPassiveSkillConfigQueryDao processPassiveSkillConfigQueryDao;

    /** uniqueId -> 实例 */
    private final Map<Long, PassiveSkillInstance> instances = new HashMap<>();

    /** 延迟删除列表（对齐 C++ m_DelayDeleteVec）。 */
    private final List<Long> delayDelete = new ArrayList<>();

    /** ownerObjGuid ->（triggerType -> [uniqueId]） */
    private final Map<Long, EnumMap<PassiveSkillTriggerType, List<Long>>> ownerTriggerIndex = new HashMap<>();

    /** Switch 运行时：ownerObjGuid -> effectId -> runtime */
    private final Map<Long, Map<Integer, SwitchRuntime>> switchRuntimes = new HashMap<>();

    private Random rng() {
        return identity != null ? identity.getRandom() : java.util.concurrent.ThreadLocalRandom.current();
    }

    @Inject
    public PassiveSkillManager(BattleIdentityAccess identity, BattleConfigLookup configLookup,
        BattleEffectChainAccess effectChain, BattleNotifyGateway notifyGateway,
        GameUnitQueryService gameUnitQueryService, PassiveSkillConfigService passiveSkillConfigService,
        ProcessPassiveSkillConfigQueryDao processPassiveSkillConfigQueryDao,
            ProcessGameUnitQueryDao processGameUnitQueryDao) {
        this.processGameUnitQueryDao = processGameUnitQueryDao;
        this.gameUnitQueryService = gameUnitQueryService;
        this.passiveSkillConfigService = passiveSkillConfigService;
        this.identity = identity;
        this.configLookup = configLookup;
        this.effectChain = effectChain;
        this.notifyGateway = notifyGateway;
        this.processPassiveSkillConfigQueryDao = processPassiveSkillConfigQueryDao;
        // 配置管理器经 BattleConfigLookup 注入（PassiveSkillManager 每战斗一份，不是进程级单例）。
        PassiveSkillConfigManager injected = configLookup != null ? configLookup.getPassiveSkillConfig() : null;
        this.cfgMgr = injected;
    }

    public SwitchRuntime getOrCreateSwitchRuntime(long ownerObjGuid, int effectId) {
        if (ownerObjGuid <= 0 || effectId <= 0) {
            return null;
        }
        Map<Integer, SwitchRuntime> m = switchRuntimes.get(ownerObjGuid);
        if (m == null) {
            m = new HashMap<>();
            switchRuntimes.put(ownerObjGuid, m);
        }
        SwitchRuntime runtime = m.get(effectId);
        if (runtime == null) {
            runtime = new SwitchRuntime();
            m.put(effectId, runtime);
        }
        return runtime;
    }

    public long addPassiveSkill(GameUnit owner, int passiveSkillId, long nowMillis) {
        if (owner == null || processGameUnitQueryDao.getObjectId(owner) <= 0 || passiveSkillId <= 0) {
            return 0;
        }
        PassiveSkillConfig cfg = cfgMgr.getConfig(passiveSkillId);
        if (cfg == null) {
            LOGGER.debug("passiveSkillCfg not found: id={}", passiveSkillId);
            return 0;
        }

        // 挂载前按射程类型过滤（对齐 C++ CSSPassiveSkillMgr::AddPassiveSkill，SSPassiveSkillMgr.cpp:117-118）。
        int rangeType = processPassiveSkillConfigQueryDao.getRangeType(cfg);
        int ownerAttackWay = resolveOwnerAttackWay(owner);
        if (!isRangeTypeAllowed(rangeType, ownerAttackWay)) {
            LOGGER.debug("passiveSkill blocked by rangeType: id={} rangeType={} ownerAttackWay={}",
                passiveSkillId, rangeType, ownerAttackWay);
            return 0;
        }

        long uid = identity != null ? identity.nextUniqueEffectId() : System.nanoTime();
        PassiveSkillInstance inst = effectChain.getEffectFactory()
            .createPassiveSkillInstance(cfg, effectChain, notifyGateway);
        inst.setUniqueId(uid);
        inst.setOwner(owner);

        // 注册触发索引（对齐 C++ AddPassiveSkill -> owner.AddPassiveSkill(eType, uniqueId)）
        for (PassiveSkillTriggerType t : passiveSkillConfigService.getTriggerTypes(cfg)) {
            if (t == null || t == PassiveSkillTriggerType.NONE) {
                continue;
            }
            var byOwner = ownerTriggerIndex.get(processGameUnitQueryDao.getObjectId(owner));
            if (byOwner == null) {
                byOwner = new EnumMap<>(PassiveSkillTriggerType.class);
                ownerTriggerIndex.put(processGameUnitQueryDao.getObjectId(owner), byOwner);
            }
            var byTrigger = byOwner.get(t);
            if (byTrigger == null) {
                byTrigger = new ArrayList<>();
                byOwner.put(t, byTrigger);
            }
            byTrigger.add(uid);
        }

        instances.put(uid, inst);
        inst.onAdd(nowMillis);
        return uid;
    }

    public long addPassiveSkill(GameUnit owner, int passiveSkillId) {
        long nowMillis = resolveBattleTime(owner, System.currentTimeMillis());
        return addPassiveSkill(owner, passiveSkillId, nowMillis);
    }

    public void removePassiveSkill(long passiveSkillUniqueId) {
        if (passiveSkillUniqueId <= 0) {
            return;
        }
        delayDelete.add(passiveSkillUniqueId);
    }

    public void removeAllForOwner(long ownerObjGuid, long nowMillis) {
        if (ownerObjGuid <= 0) {
            return;
        }
        EnumMap<PassiveSkillTriggerType, List<Long>> m = ownerTriggerIndex.get(ownerObjGuid);
        if (m == null || m.isEmpty()) {
            ownerTriggerIndex.remove(ownerObjGuid);
            switchRuntimes.remove(ownerObjGuid);
            return;
        }

        // 收集所有 uniqueId，统一删除
        List<Long> ids = new ArrayList<>();
        for (List<Long> l : m.values()) {
            if (l != null) {
                ids.addAll(l);
            }
        }
        for (Long id : ids) {
            if (id != null) {
                removePassiveSkill(id);
            }
        }

        // 本帧先清理索引，避免后续触发仍命中
        ownerTriggerIndex.remove(ownerObjGuid);
        switchRuntimes.remove(ownerObjGuid);

        // 立刻处理延迟删除，保证 unregister 后不残留
        tick(nowMillis, 0);
    }

    public void triggerHeartBeat(GameUnit owner, long nowMillis) {
        if (owner == null || processGameUnitQueryDao.getObjectId(owner) <= 0) {
            return;
        }
        EnumMap<PassiveSkillTriggerType, List<Long>> m =
            ownerTriggerIndex.get(processGameUnitQueryDao.getObjectId(owner));
        if (m == null) {
            return;
        }
        List<Long> ids = m.get(PassiveSkillTriggerType.HEART_BEAT);
        if (ids == null || ids.isEmpty()) {
            return;
        }

        List<Long> snapshot = new ArrayList<>(ids);
        for (Long uid : snapshot) {
            PassiveSkillInstance inst = instances.get(uid);
            if (inst == null) {
                continue;
            }
            GameUnit instOwner = inst.getOwner();
            if (instOwner == null
                || processGameUnitQueryDao.getObjectId(instOwner) != processGameUnitQueryDao.getObjectId(owner)) {
                continue;
            }
            inst.trigger(PassiveSkillTriggerType.HEART_BEAT, instOwner, 0, 0, 0, nowMillis, rng());
        }
    }

    public void tick(long nowMillis, int tickSpan) {
        // 1) 处理延迟删除
        if (!delayDelete.isEmpty()) {

            List<Long> deleting = new ArrayList<>(delayDelete);
            delayDelete.clear();

            for (Long uid : deleting) {
                if (uid == null || uid <= 0) {
                    continue;
                }
                PassiveSkillInstance inst = instances.remove(uid);
                if (inst == null) {
                    continue;
                }

                GameUnit owner = inst.getOwner();
                if (owner != null) {
                    EnumMap<PassiveSkillTriggerType, List<Long>> m =
                        ownerTriggerIndex.get(processGameUnitQueryDao.getObjectId(owner));
                    if (m != null) {
                        for (List<Long> list : m.values()) {
                            if (list != null) {
                                list.remove(uid);
                            }
                        }
                    }
                }

                try {
                    inst.onRemove(nowMillis);
                } catch (Exception e) {
                    LOGGER.debug("passive skill onRemove failed: uid={} now={}", uid, nowMillis, e);
                }
            }
        }

        // 2) keeped long-time effects：驱动 `SSPassitiveEffect_Relive` 等长时对象
        if (!instances.isEmpty()) {
            for (PassiveSkillInstance inst : new ArrayList<>(instances.values())) {
                if (inst == null) {
                    continue;
                }
                inst.onHeartBeat(nowMillis, tickSpan);
            }
        }
    }

    public void trigger(GameUnit owner,
        PassiveSkillTriggerType type,
        GameUnit target,
        int para1,
        int para2,
        int para3,
        long nowMillis) {
        if (owner == null || processGameUnitQueryDao.getObjectId(owner) <= 0) {
            return;
        }
        if (type == null || type == PassiveSkillTriggerType.NONE) {
            return;
        }
        EnumMap<PassiveSkillTriggerType, List<Long>> m =
            ownerTriggerIndex.get(processGameUnitQueryDao.getObjectId(owner));
        if (m == null) {
            return;
        }
        List<Long> ids = m.get(type);
        if (ids == null || ids.isEmpty()) {
            return;
        }

        List<Long> snapshot = new ArrayList<>(ids);
        for (Long uid : snapshot) {
            if (uid == null || uid <= 0) {
                continue;
            }
            PassiveSkillInstance inst = instances.get(uid);
            if (inst == null) {
                continue;
            }
            try {
                inst.trigger(type, target, para1, para2, para3, nowMillis, rng());

            } catch (Exception ex) {
                LOGGER.debug("passive trigger failed: uid={} type={} owner={} target={}", uid, type,
                    processGameUnitQueryDao.getObjectId(owner),
                    target != null ? processGameUnitQueryDao.getObjectId(target) : 0, ex);
            }
        }
    }

    public void trigger(GameUnit owner, PassiveSkillTriggerType type, GameUnit target, int para1) {
        long nowMillis = resolveBattleTime(owner, System.currentTimeMillis());
        trigger(owner, type, target, para1, 0, 0, nowMillis);
    }

    /**
     * 取持有者攻击方式；配置入口或单位配置缺失时返回 {@link #PassiveConsts.ATTACK_WAY_UNKNOWN}。
     * C++ 的 GetAttackWay() 恒有值，这里是 Java 侧特有的兜底，SHALL NOT 新增静态获取入口。
     */
    private int resolveOwnerAttackWay(GameUnit owner) {
        if (configLookup == null) {
            return PassiveConsts.ATTACK_WAY_UNKNOWN;
        }
        UnitConfigManager unitConfigManager = configLookup.getUnitConfig();
        if (unitConfigManager == null) {
            return PassiveConsts.ATTACK_WAY_UNKNOWN;
        }
        UnitConfig unitConfig = unitConfigManager.getConfig(owner);
        if (unitConfig == null) {
            return PassiveConsts.ATTACK_WAY_UNKNOWN;
        }
        return unitConfig.attackWay;
    }

    /**
     * 按 C++ SSPassiveSkillMgr.cpp:117-118 判定是否允许挂载：
     * rangeType 非 NEAR/RANGE（含非法值）或攻击方式无法判定时放行，其余按双条件过滤。
     */
    private boolean isRangeTypeAllowed(int rangeType, int ownerAttackWay) {
        int near = PassiveSkillRangeType.NEAR.getValue();
        int range = PassiveSkillRangeType.RANGE.getValue();
        if (rangeType != near && rangeType != range) {
            return true;
        }
        if (ownerAttackWay == PassiveConsts.ATTACK_WAY_UNKNOWN) {
            return true;
        }
        return !((ownerAttackWay != near && rangeType == near)
            || (ownerAttackWay != range && rangeType == range));
    }

    private long resolveBattleTime(GameUnit owner, long fallbackMillis) {
        BattleIdentityAccess battleSession = identity;
        if (battleSession == null && owner != null) {
            battleSession = processGameUnitQueryDao.getBattleSession(owner);
        }
        long battleNow = battleSession != null ? battleSession.getCurrentBattleTimeMillis() : 0L;
        return battleNow > 0L ? battleNow : fallbackMillis;
    }

    public Map<Long, PassiveSkillInstance> snapshotInstances() {
        return Collections.unmodifiableMap(instances);
    }

}
