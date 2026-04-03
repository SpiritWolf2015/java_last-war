package com.gzc.just.play.last.war.sceneserver.passive;

import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * 被动技能管理器（对齐 C++ CSSPassiveSkillMgr 的最小闭环）。
 * <p>
 * 能力：
 * - Add/Remove 被动技能实例（返回 uniqueId）
 * - 根据触发类型派发触发事件
 * - 心跳驱动：处理延迟删除 +（可选）心跳触发
 */
public class PassiveSkillManager {

    private static final Logger log = LoggerFactory.getLogger(PassiveSkillManager.class);

    private final BattleSession session;
    private final PassiveSkillConfigManager cfgMgr = PassiveSkillConfigManager.getInstance();

    /** uniqueId -> instance */
    private final Map<Long, PassiveSkillInstance> instances = new HashMap<>();

    /** 延迟删除列表（对齐 C++ m_DelayDeleteVec）。 */
    private final List<Long> delayDelete = new ArrayList<>();

    /** ownerObjGuid -> (triggerType -> [uniqueId]) */
    private final Map<Long, EnumMap<PassiveSkillTriggerType, List<Long>>> ownerTriggerIndex = new HashMap<>();

    /** Switch 运行时：ownerObjGuid -> effectId -> runtime */
    private final Map<Long, Map<Integer, SwitchRuntime>> switchRuntimes = new HashMap<>();

    private Random rng() {
        return session != null ? session.getRandom() : java.util.concurrent.ThreadLocalRandom.current();
    }


    public PassiveSkillManager(BattleSession session) {
        this.session = session;
    }

    public static final class SwitchRuntime {
        public boolean open;
        public final List<Long> passiveUniqueIds = new ArrayList<>();
    }

    public SwitchRuntime getOrCreateSwitchRuntime(long ownerObjGuid, int effectId) {
        if (ownerObjGuid <= 0 || effectId <= 0) {
            return null;
        }
        Map<Integer, SwitchRuntime> m = switchRuntimes.computeIfAbsent(ownerObjGuid, k -> new HashMap<>());
        return m.computeIfAbsent(effectId, k -> new SwitchRuntime());
    }

    public long addPassiveSkill(GameUnit owner, int passiveSkillId, long nowMillis) {
        if (owner == null || owner.getObjectId() <= 0 || passiveSkillId <= 0) {
            return 0;
        }
        PassiveSkillConfig cfg = cfgMgr.getConfig(passiveSkillId);
        if (cfg == null) {
            log.debug("passiveSkillCfg not found: id={}", passiveSkillId);
            return 0;
        }

        long uid = session != null ? session.nextUniqueEffectId() : System.nanoTime();
        PassiveSkillInstance inst = new PassiveSkillInstance(cfg, session);
        inst.setUniqueId(uid);
        inst.setOwner(owner);

        // 注册触发索引（对齐 C++ AddPassiveSkill -> owner.AddPassiveSkill(eType, uniqueId)）
        for (PassiveSkillTriggerType t : cfg.getTriggerTypes()) {
            if (t == null || t == PassiveSkillTriggerType.NONE) {
                continue;
            }
            ownerTriggerIndex
                    .computeIfAbsent(owner.getObjectId(), k -> new EnumMap<>(PassiveSkillTriggerType.class))
                    .computeIfAbsent(t, k -> new ArrayList<>())
                    .add(uid);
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
        if (owner == null || owner.getObjectId() <= 0) {
            return;
        }
        EnumMap<PassiveSkillTriggerType, List<Long>> m = ownerTriggerIndex.get(owner.getObjectId());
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
            if (instOwner == null || instOwner.getObjectId() != owner.getObjectId()) {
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
                    EnumMap<PassiveSkillTriggerType, List<Long>> m = ownerTriggerIndex.get(owner.getObjectId());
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
                    log.debug("passive skill onRemove failed: uid={} now={}", uid, nowMillis, e);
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
        if (owner == null || owner.getObjectId() <= 0) {
            return;
        }
        if (type == null || type == PassiveSkillTriggerType.NONE) {
            return;
        }
        EnumMap<PassiveSkillTriggerType, List<Long>> m = ownerTriggerIndex.get(owner.getObjectId());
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
                log.debug("passive trigger failed: uid={} type={} owner={} target={}", uid, type,
                        owner.getObjectId(), target != null ? target.getObjectId() : 0, ex);
            }
        }
    }

    public void trigger(GameUnit owner, PassiveSkillTriggerType type, GameUnit target, int para1) {
        long nowMillis = resolveBattleTime(owner, System.currentTimeMillis());
        trigger(owner, type, target, para1, 0, 0, nowMillis);
    }

    private long resolveBattleTime(GameUnit owner, long fallbackMillis) {
        BattleSession battleSession = session;
        if (battleSession == null && owner != null) {
            battleSession = BattleSession.getSessionByUnitId(owner.getObjectId());
        }
        long battleNow = battleSession != null ? battleSession.getCurrentBattleTimeMillis() : 0L;
        return battleNow > 0L ? battleNow : fallbackMillis;
    }


    public Map<Long, PassiveSkillInstance> snapshotInstances() {
        return Collections.unmodifiableMap(instances);
    }

    /**
     * 返回指定 owner 身上所有 hasStartEffect=true 的活跃被动实例（用于视野快照补发）。
     * <p>
     * 对齐 C++ `AddWatcherAndCheck` / `CheckObjectInSight`：新 watcher 进入视野时，
     * 需为每个持久化 ChildSightObject（被动技能）补发 {@code NotifyPassitiveSkillLoad}。
     */
    public List<PassiveSkillInstance> getActiveStartEffectPassivesForOwner(long ownerObjGuid) {
        if (ownerObjGuid <= 0 || instances.isEmpty()) {
            return Collections.emptyList();
        }
        List<PassiveSkillInstance> result = new ArrayList<>();
        for (PassiveSkillInstance inst : instances.values()) {
            if (inst == null || inst.isExpired()) {
                continue;
            }
            GameUnit owner = inst.getOwner();
            if (owner == null || owner.getObjectId() != ownerObjGuid) {
                continue;
            }
            PassiveSkillConfig cfg = inst.getCfg();
            if (cfg == null || !cfg.isHasStartEffect()) {
                continue;
            }
            if (inst.getUniqueId() <= 0) {
                continue;
            }
            result.add(inst);
        }
        return result;
    }
}
