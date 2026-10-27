package com.gzc.just.play.last.war.sceneserver.battle.system;

import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.buff.BuffInstance;

import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Vector3;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillInstance;
import com.gzc.just.play.last.war.sceneserver.sight.api.ISSightLight;
import com.gzc.just.play.last.war.sceneserver.sight.api.ISSightObject;
import com.gzc.just.play.last.war.sceneserver.sight.cssight.CssSightMgr;
import com.gzc.just.play.last.war.sceneserver.sight.cssight.CssSight;
import com.gzc.just.play.last.war.sceneserver.sight.cssight.SightMsgType;
import com.gzc.just.play.last.war.sceneserver.sight.cssight.SightType;
import com.gzc.just.play.last.war.sceneserver.sight.notify.SightNotifyService;
import com.gzc.just.play.last.war.sceneserver.sight.object.BuffSightObject;
import com.gzc.just.play.last.war.sceneserver.sight.object.GameUnitSightAdapter;
import com.gzc.just.play.last.war.sceneserver.sight.object.LinkSightObject;
import com.gzc.just.play.last.war.sceneserver.sight.object.PassiveSightObject;
import com.gzc.just.play.last.war.sceneserver.sight.object.RangeSightObject;
import com.gzc.just.play.last.war.sceneserver.sight.object.VirtualSightObject;
import com.gzc.just.play.last.war.sceneserver.sight.bridge.CssSightSourceAdapter;

import com.google.protobuf.Message;










import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;



/**
 * AOI/视野系统：负责可见集合增量 diff，输出 Appear/Disappear 事件，以及按"可见 watcher"定向发送。
 */
public class SightSystem {

    private static final long SIGHT_SYNC_INTERVAL_MS = 200;

    /** 对齐 C++：500ms 一次全量更新；非全量 tick 仅更新敏感对象（降低 O(players*units) 的压力）。 */
    private static final long SIGHT_FULL_UPDATE_INTERVAL_MS = 500;
    /** 对齐 C++ `GetLightDistance() = 3000`（SSGameUnit.h:154）。 */
    private static final double DEFAULT_SIGHT_RANGE = 3000.0;
    private static final double MAX_SIGHT_RANGE = 3000.0;

    private final BattleSession session;

    /** playerGuid -> 当前已"出现在客户端"的 objguid 集合（用于增量 diff）。 */
    private final ConcurrentHashMap<Long, Set<Long>> playerVisibleObjGuids = new ConcurrentHashMap<>();

    /** 对齐 C++ CSSightMgr 的视野系统（多Sight/child/敏感对象更新骨架）。 */
    private final CssSightMgr cssSightMgr = new CssSightMgr();

    /**
     * Range/场域"可见对象"注册表：对齐 C++ `CSSSkillEffect_Range` 作为 SightObject 的语义。
     * <p>
     * 注意：`CssSightMgr` 当前约束 objGuid 必须为正数，因此这里用一个"高位递减"的分配器，
     * 让 rangeObjGuid 与单位 objGuid（通常较小）自然区分。
     */
    private final AtomicLong rangeObjGuidSeq = new AtomicLong(Long.MAX_VALUE);

    private final ConcurrentHashMap<RangeKey, Long> rangeKeyToObjGuid = new ConcurrentHashMap<>();

    /** Link 作为 SightObject（对齐 C++ `CSSSkillEffect_Link`）的注册表。 */
    private final AtomicLong linkObjGuidSeq = new AtomicLong(Long.MAX_VALUE - 500_000_000L);
    private final ConcurrentHashMap<LinkKey, Long> linkKeyToObjGuid = new ConcurrentHashMap<>();

    /**
     * 对齐 C++ `CSSight::m_sightLishtMap`：每个 sight 的额外 Light（除了 watcher 的 observer 之外）。

     * <p>
     * 典型：Range/场域效果 `AddSightLight(effect, effect, camp)`。
     */
    // 已删除 sightExtraLights 字段：CssSight 已经有 lightSet 字段来存储光源集合

    /** 非 CAMP/OB 的专用 watcher sight 绑定（例如关卡脚本分组）。 */
    private final ConcurrentHashMap<Long, CssSight> watcherSightOverrides = new ConcurrentHashMap<>();

    /** 阵营 -> CAMP Sight 映射（对齐 C++ SightGroup.CAMP 的语义） */
    private final Map<Integer, CssSight> campToSight = new HashMap<>();

    /** 单位 objGuid -> CssSight 映射（对齐 C++ CSSightMgr::AddSightLight） */
    private final Map<Long, CssSight> unitToSight = new HashMap<>();

    /** 单位 objGuid -> camp 缓存（用于 onUnitRemoved 时获取阵营） */
    private final Map<Long, GameObjectCamp> unitCampCache = new HashMap<>();

    /** SPECIAL 分组 -> 共享 CssSight 映射（同一 specialGroup 的 watcher 共享同一 sight） */
    private final ConcurrentHashMap<Integer, CssSight> specialGroupToSight = new ConcurrentHashMap<>();

    /** OB 共享 sight 实例（所有 OB watcher 共享） */
    private final CssSight obSight = new CssSight();

    // ==================== 虚拟 SightObject（trap/私人特效/关卡物件） ====================



    /**
     * 虚拟对象的 objGuid 分配器（必须为正数且与单位/Range 尽量区分）。
     * <p>
     * Range 使用 Long.MAX_VALUE 递减；这里从更低的高位段开始，避免长期运行时发生碰撞。
     */
    private final AtomicLong virtualObjGuidSeq = new AtomicLong(Long.MAX_VALUE - 1_000_000_000L);

    private final ConcurrentHashMap<VirtualKey, Long> virtualKeyToObjGuid = new ConcurrentHashMap<>();

    /** 第五阶段 child 对象化：Buff/Passive 作为显式 child sight object 的 guid 分段与注册表。 */
    private final AtomicLong buffChildObjGuidSeq = new AtomicLong(Long.MAX_VALUE - 1_500_000_000L);
    private final AtomicLong passiveChildObjGuidSeq = new AtomicLong(Long.MAX_VALUE - 2_000_000_000L);
    private final ConcurrentHashMap<Integer, Long> buffIdToChildObjGuid = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<Long, BuffSightObject> buffChildObjects = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<Long, Long> passiveUniqueIdToChildObjGuid = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<Long, PassiveSightObject> passiveChildObjects = new ConcurrentHashMap<>();

    private volatile long lastSightSyncMillis = 0;

    private volatile long lastSightFullUpdateMillis = 0;


    /** 最近一次 tick 的时间戳（用于 Appear/Disappear 时发送 buff 剩余时间）。 */
    private volatile long lastTickNowMillis = 0;

    /** 断线 watcher 的临时退订集合；重连前不参与 AOI tick。 */
    private final Set<Long> disconnectedWatchers = ConcurrentHashMap.newKeySet();

    /** 延迟消息优先队列：按到期时间排序，由 tick 驱动发送到期消息。 */
    private final PriorityQueue<DelayedSendMsg> delayedSendMsgQueue = new PriorityQueue<>();

    /** 延迟消息数据结构：实现 Comparable，按到期时间排序（早到期的排在前面）。 */
    private static final class DelayedSendMsg implements Comparable<DelayedSendMsg> {
        final byte[] msgBytes;          // 序列化后的消息
        final int msgId;                // 消息 ID
        final long delayTimeMs;         // 延迟时间（毫秒）
        final long submitTimeMs;        // 提交时间（System.currentTimeMillis()）
        final Set<Long> targetPlayerGuids; // 目标玩家 GUID 集合

        DelayedSendMsg(byte[] msgBytes, int msgId, long delayTimeMs, Set<Long> targetPlayerGuids) {
            this.msgBytes = msgBytes;
            this.msgId = msgId;
            this.delayTimeMs = delayTimeMs;
            this.submitTimeMs = System.currentTimeMillis();
            this.targetPlayerGuids = targetPlayerGuids;
        }

        /** 按到期时间排序（早到期的排在前面）。 */
        @Override
        public int compareTo(DelayedSendMsg other) {
            long myReadyTime = this.submitTimeMs + this.delayTimeMs;
            long otherReadyTime = other.submitTimeMs + other.delayTimeMs;
            return Long.compare(myReadyTime, otherReadyTime);
        }

        /** 判断消息是否已到期。 */
        boolean isReady(long currentTimeMs) {
            return currentTimeMs >= submitTimeMs + delayTimeMs;
        }
    }

    /** 第一阶段接口化骨架：统一承载 guid -> sight object / sight light 注册。 */
    private final com.gzc.just.play.last.war.sceneserver.sight.registry.DefaultSightRegistryCenter sightRegistryCenter =
            new com.gzc.just.play.last.war.sceneserver.sight.registry.DefaultSightRegistryCenter();

    /** 第一阶段接口化骨架：为视野对象提供 battle/runtime 访问上下文。 */
    private final com.gzc.just.play.last.war.sceneserver.sight.api.SightContext sightContext;

    /** 第四阶段开始收口的通知服务：统一承接 Unit/Range/Link 的视野协议发送。 */
    private final SightNotifyService sightNotifyService;

    // 用于立即检查：存储当前的 watcher/object 快照（对齐 C++ AddWatcherAndCheck 的立即检查）
    private final List<Long> currentWatcherGuids = new ArrayList<>();
    private final List<Long> currentObjectGuids = new ArrayList<>();
    private ConcurrentHashMap<Long, Long> currentPlayerToHeroObjGuid = new ConcurrentHashMap<>();
    private ConcurrentHashMap<Long, GameUnit> currentUnits = new ConcurrentHashMap<>();

    // WatcherSource/ObjectSource/EventSink 作为字段，便于 addUserToSight() 触发立即检查
    private CssSightMgr.WatcherSource watcherSource;
    private CssSightMgr.ObjectSource objectSource;
    private CssSightMgr.EventSink legacySink;
    private CssSightSourceAdapter sourceAdapter;

    public SightSystem(BattleSession session) {

        this.session = session;
        this.sightContext = new com.gzc.just.play.last.war.sceneserver.sight.api.SightContext(session, () -> lastTickNowMillis);
        this.sightNotifyService = new SightNotifyService(session);
        this.cssSightMgr.setSightObjectRegistry(sightRegistryCenter);
        // 初始化 OB 共享 sight 实例
        this.obSight.setSightType(SightType.OB);

        // 初始化 watcherSource（引用 currentWatcherGuids / currentPlayerToHeroObjGuid / currentUnits）
        this.watcherSource = new CssSightMgr.WatcherSource() {
            @Override
            public Collection<Long> getWatcherGuids() {
                return new ArrayList<>(currentWatcherGuids);
            }

            @Override
            public long getObserverObjGuid(long watcherGuid) {
                Long hero = currentPlayerToHeroObjGuid.get(watcherGuid);
                return hero != null ? hero : 0L;
            }

            @Override
            public double getSightRange(long watcherGuid) {
                long heroObjGuid = getObserverObjGuid(watcherGuid);
                GameUnit observer = currentUnits.get(heroObjGuid);
                return SightSystem.this.getSightRange(observer);
            }

            @Override
            public boolean isObWatcher(long watcherGuid) {
                return session.isPlayerObserver(watcherGuid);
            }

            @Override
            public CssSight getSight(long watcherGuid) {
                if (isObWatcher(watcherGuid)) {
                    return obSight;
                }
                CssSight override = watcherSightOverrides.get(watcherGuid);
                if (override != null) {
                    return override;
                }
                long heroObjGuid = getObserverObjGuid(watcherGuid);
                GameUnit observer = currentUnits.get(heroObjGuid);
                GameObjectCamp camp = observer != null ? observer.getCamp() : null;
                if (camp != null && camp != GameObjectCamp.ALL_PEACE) {
                    return campToSight.computeIfAbsent(camp.getCode(), k -> {
                        CssSight s = new CssSight();
                        s.setCampSight(true);
                        s.setCamp(camp);
                        return s;
                    });
                }
                return new CssSight();
            }

            @Override
            public Set<Long> getOrCreateVisibleSet(long watcherGuid, Collection<Long> seedAllObjects) {
                if (watcherGuid <= 0) {
                    return null;
                }
                return playerVisibleObjGuids.compute(watcherGuid, (k, v) -> {
                    if (v != null) {
                        return v;
                    }
                    if (seedAllObjects != null && !seedAllObjects.isEmpty()) {
                        return new HashSet<>(seedAllObjects);
                    }
                    return new HashSet<>();
                });
            }

            @Override
            public boolean shouldSeedAllVisible(long watcherGuid) {
                return false;
            }
        };

        // 初始化 objectSource（引用 currentObjectGuids / currentUnits / sightRegistryCenter）
        this.objectSource = new CssSightMgr.ObjectSource() {
            @Override
            public Collection<Long> getObjectGuids() {
                return new ArrayList<>(currentObjectGuids);
            }

            @Override
            public double getX(long objGuid) {
                GameUnit u = currentUnits.get(objGuid);
                if (u != null) {
                    return u.getPosX();
                }
                ISSightObject sightObject = sightRegistryCenter.getObject(objGuid);
                if (sightObject != null) {
                    return sightObject.getSightX(sightContext);
                }
                return 0.0;
            }

            @Override
            public double getZ(long objGuid) {
                GameUnit u = currentUnits.get(objGuid);
                if (u != null) {
                    return u.getPosZ();
                }
                ISSightObject sightObject = sightRegistryCenter.getObject(objGuid);
                if (sightObject != null) {
                    return sightObject.getSightZ(sightContext);
                }
                return 0.0;
            }

            @Override
            public boolean isVisible(long objGuid) {
                GameUnit u = currentUnits.get(objGuid);
                if (u != null) {
                    return u.isVisible();
                }
                ISSightObject sightObject = sightRegistryCenter.getObject(objGuid);
                if (sightObject != null) {
                    return sightObject.isSightVisible(sightContext);
                }
                return false;
            }

            @Override
            public boolean isInvisible(long watcherGuid, long objGuid) {
                ISSightObject sightObject = sightRegistryCenter.getObject(objGuid);
                if (sightObject != null) {
                    return sightObject.isInvisibleTo(watcherGuid, sightContext);
                }
                return true;
            }

            @Override
            public boolean isInSightContainer(CssSight sight, long objGuid) {
                ISSightObject sightObject = sightRegistryCenter.getObject(objGuid);
                if (sightObject != null) {
                    return sightObject.isInSightContainer(sight, sightContext);
                }
                return false;
            }

            @Override
            public double getLightRange(long lightObjGuid) {
                GameUnit u = currentUnits.get(lightObjGuid);
                if (u != null) {
                    if (u.isDead() || !u.isVisible()) {
                        return 0.0;
                    }
                    return SightSystem.this.getSightRange(u);
                }
                ISSightLight lightObject = sightRegistryCenter.getLight(lightObjGuid);
                if (lightObject != null && lightObject instanceof RangeSightObject) {
                    return ((RangeSightObject) lightObject).getLightDistance(sightContext);
                }
                return 0.0;
            }

            @Override
            public Collection<Long> getExtraLights(CssSight sight) {
                if (sight == null) {
                    return Collections.emptyList();
                }
                Set<Long> result = new HashSet<>();
                for (ISSightLight light : sight.getLightSet()) {
                    if (light != null) {
                        result.add(light.getSightGuid());
                    }
                }
                return result;
            }

            @Override
            public boolean isAlwaysVisibleToWatcher(long watcherGuid, long objGuid) {
                if (watcherGuid <= 0 || objGuid <= 0) {
                    return false;
                }
                Long heroObjGuid = currentPlayerToHeroObjGuid.get(watcherGuid);
                long observerObjGuid = (heroObjGuid != null) ? heroObjGuid : 0L;
                if (observerObjGuid <= 0) {
                    return false;
                }
                ISSightObject sightObject = sightRegistryCenter.getObject(objGuid);
                if (sightObject != null) {
                    return sightObject.isAlwaysVisibleTo(watcherGuid, sightContext);
                }
                GameUnit target = currentUnits.get(objGuid);
                if (target != null) {
                    return target.getMasterGuid() == observerObjGuid;
                }
                return false;
            }

            @Override
            public boolean isSensitive(long objGuid) {
                GameUnit u = currentUnits.get(objGuid);
                if (u != null) {
                    return u.isHero() || u.isMoving() || u.isInvisibleForSight();
                }
                ISSightObject sightObject = sightRegistryCenter.getObject(objGuid);
                if (sightObject != null) {
                    return sightObject.isSensitive(sightContext);
                }
                return false;
            }
        };

        // 初始化 legacySink
        this.legacySink = new CssSightMgr.EventSink() {
            @Override
            public void onAppear(long watcherGuid, List<Long> objGuids) {
                sendAppear(watcherGuid, objGuids, currentUnits);
            }

            @Override
            public void onDisappear(long watcherGuid, List<Long> objGuids) {
                sendDisappear(watcherGuid, objGuids, currentUnits);
            }
        };

        // 初始化 sourceAdapter
        this.sourceAdapter = new com.gzc.just.play.last.war.sceneserver.sight.bridge.CssSightSourceAdapter(
                sightContext,
                sightRegistryCenter,
                sightRegistryCenter,
                watcherSource,
                objectSource,
                legacySink);
    }

    public void onPlayerRemoved(long playerGuid) {
        disconnectedWatchers.remove(playerGuid);
        clearWatcherVisibility(playerGuid, true);
    }

    /**
     * 对齐 C++ {@code CSSBattle::EnterBattle} 中的 {@code AddSightLight(pcGO, pcGO, pcGO->GetCampID())}。
     * <p>
     * 当单位的 {@code getLightDistance() > 0} 时，将单位注册为阵营 sight 的光源。
     * 每个阵营共享一个 {@code CssSight} 实例（对齐 C++ 的阵营 sight 语义）。
     */
    public void onUnitRegistered(GameUnit unit) {
        if (unit == null) {
            return;
        }
        long objGuid = unit.getObjectId();
        if (objGuid <= 0) {
            return;
        }
        GameUnitSightAdapter sightObject = new GameUnitSightAdapter(objGuid);
        
        // 对齐 C++ CSSightMgr::AddSightObject：注册为视野对象并立即向可见观察者发送 Appear 消息
        addSightObject(sightObject);
        
        sightRegistryCenter.registerLight(sightObject);

        // 对齐 C++ CSSBattle::AddSightLight(pcGO, pcGO, pcGO->GetCampID())：
        // 当 LightDistance > 0 时，将单位注册为阵营 sight 的光源
        // 注意：getLightDistance() 定义在 ISSightLight 接口中，通过 GameUnitSightAdapter 获取
        if (unit.getCamp() != null) {
            double lightDistance = sightObject.getLightDistance(sightContext);
            if (lightDistance > 0) {
                addSightLight(sightObject, sightObject, unit.getCamp());
                unitCampCache.put(objGuid, unit.getCamp());
            }
        }
    }

    /**
     * 对齐 C++ {@code CSSBattle::AddSightLight(ISSightLight* pLight, ISSightObject* pAsSightObj, EGameObjectCamp eCamp)}。
     * <p>
     * 将视野光源注册到指定阵营的 sight（对齐 C++ {@code CSSightMgr::AddSightLight}）。
     *
     * @param light       视野光源（实现 ISSightLight 接口）
     * @param asSightObj 作为视野对象注册的实体（实现 ISSightObject 接口）
     * @param camp       阵营枚举
     */
    public void addSightLight(ISSightLight light, ISSightObject asSightObj, GameObjectCamp camp) {
        if (light == null || camp == null) {
            return;
        }
        
        // 对齐 C++ CSSBattle::AddSightLight：GetSightByCamp(eCamp, true)
        CssSight sight = getSightByCamp(camp, true, false);
        if (sight == null) {
            return;
        }
        
        // 对齐 C++ CSSight::AddSightLight：pAsSightObj->SetOwner(this) + m_sightLishtMap.insert(pISightLight)
        cssSightMgr.addSightLight(sight, light);
    }

    /**
     * 对齐 C++ {@code CSSBattle::RemoveSightLight(ISSightLight* pLight, ISSightObject* pAsSightObj, EGameObjectCamp eCamp)}。
     * <p>
     * 将视野光源从指定阵营的 sight 中移除（对齐 C++ {@code CSSightMgr::RemoveSightLight}）。
     *
     * @param light       视野光源（实现 ISSightLight 接口）
     * @param asSightObj 作为视野对象注册的实体（实现 ISSightObject 接口）
     * @param camp       阵营枚举
     */
    public void removeSightLight(ISSightLight light, ISSightObject asSightObj, GameObjectCamp camp) {
        if (light == null || camp == null) {
            return;
        }
        
        // 对齐 C++ CSSBattle::RemoveSightLight：GetSightByCamp(eCamp, false, false)
        CssSight sight = getSightByCamp(camp, false, false);
        if (sight == null) {
            return;
        }
        
        // 对齐 C++ CSSight::RemoveSightLight：pAsSightObj->SetOwner(NULL) + m_sightLishtMap.remove(pISightLight)
        cssSightMgr.removeSightLight(sight, light);
    }

    public void registerBuffSightObject(BuffInstance buff, long nowMillis) {
        if (buff == null || buff.getBuffId() <= 0 || buff.getEffectConfig() == null || buff.getTarget() == null) {
            return;
        }
        int effectId = buff.getEffectConfig().getEffectId();
        long parentObjGuid = buff.getTarget().getObjectId();
        if (effectId <= 0 || parentObjGuid <= 0) {
            return;
        }

        long childObjGuid = buffIdToChildObjGuid.computeIfAbsent(buff.getBuffId(), key -> buffChildObjGuidSeq.getAndDecrement());
        BuffSightObject sightObject = new BuffSightObject(childObjGuid, buff);
        buffChildObjects.put(childObjGuid, sightObject);
        sightRegistryCenter.registerObject(sightObject);
        cssSightMgr.bindChild(parentObjGuid, childObjGuid);

        long notifyNowMillis = resolveSightNowMillis(nowMillis);
        Set<Long> trackedWatchers = collectImmediateWatchersForParent(parentObjGuid);
        for (Long watcherGuid : trackedWatchers) {
            long resolvedWatcherGuid = watcherGuid != null ? watcherGuid : 0L;
            if (resolvedWatcherGuid <= 0) {
                continue;
            }
            Set<Long> visible = playerVisibleObjGuids.computeIfAbsent(resolvedWatcherGuid, k -> new HashSet<>());
            if (addVisibleObjectForWatcher(resolvedWatcherGuid, childObjGuid, visible)) {
                sightNotifyService.sendBuffAppear(resolvedWatcherGuid, buff, notifyNowMillis);
            }
        }
        long ownerFallback = resolveOwnerWatcherFallback(parentObjGuid);
        if (ownerFallback > 0L && !trackedWatchers.contains(ownerFallback)) {
            sightNotifyService.sendBuffAppear(ownerFallback, buff, notifyNowMillis);
        }

    }

    public void refreshBuffSightObject(BuffInstance buff, long nowMillis) {
        if (buff == null || buff.getBuffId() <= 0 || buff.getTarget() == null || buff.getEffectConfig() == null) {
            return;
        }
        Long childObjGuid = buffIdToChildObjGuid.get(buff.getBuffId());
        if (childObjGuid == null || childObjGuid <= 0) {
            return;
        }
        long parentObjGuid = buff.getTarget().getObjectId();
        if (parentObjGuid <= 0) {
            return;
        }
        long notifyNowMillis = resolveSightNowMillis(nowMillis);
        Set<Long> trackedWatchers = collectImmediateWatchersForParent(parentObjGuid);
        for (Long watcherGuid : trackedWatchers) {
            long resolvedWatcherGuid = watcherGuid != null ? watcherGuid : 0L;
            if (resolvedWatcherGuid <= 0) {
                continue;
            }
            sightNotifyService.sendBuffAppear(resolvedWatcherGuid, buff, notifyNowMillis);
        }
        long ownerFallback = resolveOwnerWatcherFallback(parentObjGuid);
        if (ownerFallback > 0L && !trackedWatchers.contains(ownerFallback)) {
            sightNotifyService.sendBuffAppear(ownerFallback, buff, notifyNowMillis);
        }

    }

    public void unregisterBuffSightObject(BuffInstance buff) {
        if (buff == null || buff.getBuffId() <= 0 || buff.getTarget() == null) {
            return;
        }
        Long childObjGuid = buffIdToChildObjGuid.remove(buff.getBuffId());
        if (childObjGuid == null || childObjGuid <= 0) {
            return;
        }
        long parentObjGuid = buff.getTarget().getObjectId();
        unbindChildSightObject(parentObjGuid, childObjGuid, null);
        buffChildObjects.remove(childObjGuid);
        sightRegistryCenter.unregisterObject(childObjGuid);
    }

    public void registerPassiveSightObject(PassiveSkillInstance passive) {
        if (passive == null || passive.getUniqueId() <= 0 || passive.getOwner() == null || passive.getCfg() == null || !passive.getCfg().isHasStartEffect()) {
            return;
        }
        long parentObjGuid = passive.getOwner().getObjectId();
        if (parentObjGuid <= 0) {
            return;
        }
        long childObjGuid = passiveUniqueIdToChildObjGuid.computeIfAbsent(passive.getUniqueId(), key -> passiveChildObjGuidSeq.getAndDecrement());
        PassiveSightObject sightObject = new PassiveSightObject(childObjGuid, passive);
        passiveChildObjects.put(childObjGuid, sightObject);
        sightRegistryCenter.registerObject(sightObject);
        bindChildSightObject(parentObjGuid, childObjGuid, null);
    }

    public void unregisterPassiveSightObject(PassiveSkillInstance passive) {
        if (passive == null || passive.getUniqueId() <= 0 || passive.getOwner() == null) {
            return;
        }
        Long childObjGuid = passiveUniqueIdToChildObjGuid.remove(passive.getUniqueId());
        if (childObjGuid == null || childObjGuid <= 0) {
            return;
        }
        long parentObjGuid = passive.getOwner().getObjectId();
        unbindChildSightObject(parentObjGuid, childObjGuid, null);
        passiveChildObjects.remove(childObjGuid);
        sightRegistryCenter.unregisterObject(childObjGuid);
    }

    public void notifyBoundChildAppearForWatcher(long watcherGuid, long parentObjGuid) {
        if (watcherGuid <= 0 || parentObjGuid <= 0) {
            return;
        }
        Set<Long> visible = playerVisibleObjGuids.computeIfAbsent(watcherGuid, k -> new HashSet<>());
        for (Long childObjGuid : collectChildSightObjectSnapshot(parentObjGuid)) {
            long resolvedChildObjGuid = childObjGuid != null ? childObjGuid : 0L;
            if (resolvedChildObjGuid <= 0) {
                continue;
            }
            if (addVisibleObjectForWatcher(watcherGuid, resolvedChildObjGuid, visible)) {
                dispatchRegisteredSightObjectEvent(watcherGuid, resolvedChildObjGuid, true);
            }
        }
    }

    public void notifyBoundChildDisappearForWatcher(long watcherGuid, long parentObjGuid) {
        if (watcherGuid <= 0 || parentObjGuid <= 0) {
            return;
        }
        Set<Long> visible = playerVisibleObjGuids.get(watcherGuid);
        if (visible == null || visible.isEmpty()) {
            return;
        }
        for (Long childObjGuid : collectChildSightObjectSnapshot(parentObjGuid)) {
            long resolvedChildObjGuid = childObjGuid != null ? childObjGuid : 0L;
            if (resolvedChildObjGuid <= 0) {
                continue;
            }
            if (removeVisibleObjectForWatcher(watcherGuid, resolvedChildObjGuid, visible)) {
                dispatchRegisteredSightObjectEvent(watcherGuid, resolvedChildObjGuid, false);
            }
        }
    }

    /**

     * 对齐 C++ `OnUserOffline -> RemoveISSUserToSight(...)`：
     * 玩家断线后立即把 watcher 从当前 AOI 订阅中移除，但保留 battle 成员与 sight override，便于重连恢复。
     */
    public void onPlayerDisconnected(long playerGuid) {
        if (playerGuid <= 0) {
            return;
        }
        disconnectedWatchers.add(playerGuid);
        clearWatcherVisibility(playerGuid, false);
    }

    /**
     * 重连时强制重建指定 watcher 的可见集，并立即补发 GOAppear / HeroInfo / State 等世界快照。
     */

    public void rebuildWatcherVisibilityForReconnect(long watcherGuid,
                                                    ConcurrentHashMap<Long, Long> playerToHeroObjGuid,
                                                    ConcurrentHashMap<Long, GameUnit> units) {
        if (watcherGuid <= 0
                || playerToHeroObjGuid == null
                || units == null
                || !playerToHeroObjGuid.containsKey(watcherGuid)
                || session.getBattleUnicastOutboundInternal() == null) {
            return;
        }

        disconnectedWatchers.remove(watcherGuid);
        clearWatcherVisibility(watcherGuid, false);


        Long observerObjGuid = playerToHeroObjGuid.get(watcherGuid);
        if (observerObjGuid != null && observerObjGuid > 0) {
            GameUnit observer = units.get(observerObjGuid);
            if (observer != null && observer.isVisible()) {
                Set<Long> visible = playerVisibleObjGuids.computeIfAbsent(watcherGuid, k -> new HashSet<>());
                if (addVisibleObjectForWatcher(watcherGuid, observerObjGuid, visible)) {
                    ArrayList<Long> selfOnly = new ArrayList<>(1);
                    selfOnly.add(observerObjGuid);
                    sendAppear(watcherGuid, selfOnly, units);
                }

            }
        }

        long nowMillis = System.currentTimeMillis();
        lastSightSyncMillis = 0;
        lastSightFullUpdateMillis = 0;
        lastTickNowMillis = nowMillis;
        tick(nowMillis, playerToHeroObjGuid, units);
    }


    private void clearWatcherVisibility(long watcherGuid, boolean clearSightOverride) {
        if (watcherGuid <= 0) {
            return;
        }
        playerVisibleObjGuids.remove(watcherGuid);
        cssSightMgr.removeWatcher(watcherGuid);
        if (clearSightOverride) {
            watcherSightOverrides.remove(watcherGuid);
        }
    }

    private boolean addVisibleObjectForWatcher(long watcherGuid, long objGuid, Set<Long> visible) {
        return addVisibleObjectForWatcher(watcherGuid, objGuid, visible, getSightForWatcher(watcherGuid));
    }

    private boolean addVisibleObjectForWatcher(long watcherGuid, long objGuid, Set<Long> visible, CssSight sight) {
        if (watcherGuid <= 0 || objGuid <= 0 || visible == null) {
            return false;
        }
        if (!visible.add(objGuid)) {
            return false;
        }
        if (!cssSightMgr.onExternalVisibilityAdded(watcherGuid, objGuid, sight)) {
            visible.remove(objGuid);
            return false;
        }
        return true;
    }

    private boolean removeVisibleObjectForWatcher(long watcherGuid, long objGuid, Set<Long> visible) {
        if (watcherGuid <= 0 || objGuid <= 0 || visible == null) {
            return false;
        }
        if (!visible.remove(objGuid)) {
            return false;
        }
        CssSight sight = cssSightMgr.getSightForWatcher(watcherGuid);
        cssSightMgr.onExternalVisibilityRemoved(watcherGuid, objGuid, sight);
        return true;
    }

    /**
     * 绑定 watcher 到专用 sightKey（非 CAMP/OB）。
     */


    public void bindWatcherToSpecialSight(long watcherGuid, int specialGroup) {
        if (watcherGuid <= 0 || specialGroup <= 0) {
            return;
        }
        // 同一 specialGroup 共享同一个 CssSight
        CssSight sight = specialGroupToSight.computeIfAbsent(specialGroup, k -> {
            CssSight s = new CssSight();
            s.setSpecialGroup(specialGroup);
            return s;
        });
        watcherSightOverrides.put(watcherGuid, sight);

        // watcher 所属 sight 容器变化会影响可见性：强制下一次 tick 全量更新。
        lastSightFullUpdateMillis = 0;
    }

    public void clearWatcherSpecialSight(long watcherGuid) {
        if (watcherGuid <= 0) {
            return;
        }
        CssSight removed = watcherSightOverrides.remove(watcherGuid);

        // 检查是否还有其他 watcher 在使用同一个 specialGroup 的 CssSight
        if (removed != null && removed.getSpecialGroup() > 0) {
            boolean stillUsed = false;
            for (CssSight s : watcherSightOverrides.values()) {
                if (s == removed) {
                    stillUsed = true;
                    break;
                }
            }
            if (!stillUsed) {
                specialGroupToSight.remove(removed.getSpecialGroup());
            }
        }

        // watcher 所属 sight 容器变化会影响可见性：强制下一次 tick 全量更新。
        lastSightFullUpdateMillis = 0;
    }


    public void tick(long nowMillis,
                     ConcurrentHashMap<Long, Long> playerToHeroObjGuid,
                     ConcurrentHashMap<Long, GameUnit> units) {
        if (session.getBattleUnicastOutboundInternal() == null) {
            return;
        }
        if (nowMillis - lastSightSyncMillis < SIGHT_SYNC_INTERVAL_MS) {
            return;
        }
        lastSightSyncMillis = nowMillis;
        lastTickNowMillis = nowMillis;

        if (playerToHeroObjGuid.isEmpty() || units.isEmpty()) {
            return;
        }

        // 更新 current* 字段，供类级 watcherSource/objectSource 使用
        currentWatcherGuids.clear();
        for (Long watcherGuid : playerToHeroObjGuid.keySet()) {
            long resolvedWatcherGuid = watcherGuid != null ? watcherGuid : 0L;
            if (resolvedWatcherGuid <= 0 || disconnectedWatchers.contains(resolvedWatcherGuid)) {
                continue;
            }
            currentWatcherGuids.add(resolvedWatcherGuid);
        }

        currentObjectGuids.clear();
        currentObjectGuids.addAll(units.keySet());
        // 使用 sightRegistryCenter 获取所有已注册的 sight 对象
        currentObjectGuids.addAll(sightRegistryCenter.snapshotObjectGuids());

        // 更新 currentPlayerToHeroObjGuid 和 currentUnits
        currentPlayerToHeroObjGuid.clear();
        currentPlayerToHeroObjGuid.putAll(playerToHeroObjGuid);
        currentUnits.clear();
        currentUnits.putAll(units);

        // 使用类级 watcherSource/objectSource/legacySink/sourceAdapter 调用 tick
        // 对齐 C++：500ms 全量 diff，其余 tick 仅更新敏感对象。
        boolean fullUpdate = (nowMillis - lastSightFullUpdateMillis) >= SIGHT_FULL_UPDATE_INTERVAL_MS;
        if (fullUpdate) {
            lastSightFullUpdateMillis = nowMillis;
        }
        cssSightMgr.tick(nowMillis, fullUpdate, sourceAdapter, sourceAdapter, sourceAdapter, sightContext);

        // 处理到期延迟消息
        processDelayedMessages(nowMillis);
    }

    public void onUnitRemoved(long objGuid) {
        if (objGuid <= 0) {
            return;
        }

        // 对齐 C++ CSSightMgr::RemoveSightObject：先注销可见对象并发送 Disappear 消息
        ISSightObject sightObject = sightRegistryCenter.getObject(objGuid);
        if (sightObject != null) {
            removeSightObject(sightObject);
        }

        cleanupOwnedSightModelsOnUnitRemoved(objGuid);

        // 对齐 C++ CSSBattle::LeaveBattle 中的 RemoveSightLight(pcGO, pcGO, pcGO->GetCampID())
        GameObjectCamp camp = unitCampCache.remove(objGuid);
        if (camp != null) {
            ISSightLight light = sightRegistryCenter.getLight(objGuid);
            ISSightObject asSightObj = sightRegistryCenter.getObject(objGuid);
            if (light != null && asSightObj != null) {
                removeSightLight(light, asSightObj, camp);
            }
        }

        // 对齐 C++：如果该对象有 childSightObject，则 child 也随父对象一起消失。
        List<Long> childSnapshot = collectChildSightObjectSnapshot(objGuid);
        if (!childSnapshot.isEmpty()) {
            for (Long c : childSnapshot) {
                if (c != null && c > 0) {
                    cssSightMgr.unbindChild(c);
                }
            }
        }


        // Link 绑定到 caster/target 之一被移除时，链路对象也应回收。
        ArrayList<Long> linkSnapshot = new ArrayList<>();
        for (var e : linkKeyToObjGuid.entrySet()) {
            LinkKey key = e.getKey();
            if (key == null) {
                continue;
            }
            long linkObjGuid = e.getValue();
            if (linkObjGuid <= 0) {
                continue;
            }
            LinkSightObject lm = (LinkSightObject) sightRegistryCenter.getObject(linkObjGuid);
            if (lm == null) {
                continue;
            }
            if (lm.getCasterGuid() == objGuid || lm.getTargetGuid() == objGuid) {
                if (linkObjGuid > 0) {
                    linkSnapshot.add(linkObjGuid);
                }
            }
        }
        if (!linkSnapshot.isEmpty()) {
            for (Long lid : linkSnapshot) {
                if (lid == null || lid <= 0) {
                    continue;
                }
                LinkSightObject lm = (LinkSightObject) sightRegistryCenter.getObject(lid);
                if (lm != null) {
                    linkKeyToObjGuid.remove(new LinkKey(lm.getCasterGuid(), lm.getUniqueId()));
                }
                sightRegistryCenter.unregisterObject(lid);
            }
        }


        for (var e : playerVisibleObjGuids.entrySet()) {

            long playerGuid = e.getKey();
            Set<Long> visible = e.getValue();
            if (visible == null) {
                continue;
            }

            ArrayList<Long> toSend = new ArrayList<>();
            if (!childSnapshot.isEmpty()) {
                for (Long c : childSnapshot) {
                    if (c != null && removeVisibleObjectForWatcher(playerGuid, c, visible)) {
                        toSend.add(c);
                    }
                }
            }


            if (removeVisibleObjectForWatcher(playerGuid, objGuid, visible)) {
                toSend.add(objGuid);
            }


            if (!linkSnapshot.isEmpty()) {
                for (Long lid : linkSnapshot) {
                    if (lid == null || lid <= 0) {
                        continue;
                    }

            if (removeVisibleObjectForWatcher(playerGuid, lid, visible)) {
                // 从 sightRegistryCenter 获取 LinkSightObject（在 unregister 之前保存引用）
                LinkSightObject removedLink = (LinkSightObject) sightRegistryCenter.getObject(lid);
                if (removedLink != null) {
                    sightNotifyService.sendLinkDisappear(playerGuid, removedLink);
                }
            }
                }
            }


            if (!toSend.isEmpty()) {
                sendDisappear(playerGuid,
                        toSend,
                        session.getUnitRegistry() != null ? session.getUnitRegistry().getUnitsMap() : null);
            }

        }

        sightRegistryCenter.unregisterObject(objGuid);
        sightRegistryCenter.unregisterLight(objGuid);
        cleanupRemovedChildSightObjects(childSnapshot);

    }

    private void cleanupOwnedSightModelsOnUnitRemoved(long objGuid) {

        ArrayList<RangeKey> rangeKeysToRemove = new ArrayList<>();
        for (RangeKey key : rangeKeyToObjGuid.keySet()) {
            if (key != null && key.casterGuid() == objGuid) {
                rangeKeysToRemove.add(key);
            }
        }
        for (RangeKey key : rangeKeysToRemove) {
            unregisterRangeModelInternal(key.casterGuid(), key.uniqueId(), key.specialGroup());
        }

        ArrayList<VirtualKey> virtualKeysToRemove = new ArrayList<>();
        for (VirtualKey key : virtualKeyToObjGuid.keySet()) {
            if (key != null && key.ownerObjGuid() == objGuid) {
                virtualKeysToRemove.add(key);
            }
        }
        for (VirtualKey key : virtualKeysToRemove) {
            unregisterVirtualModel(key.category(), key.ownerObjGuid(), key.uniqueId(), key.specialGroup());
        }

        // 修复：清理以 objGuid 作为 targetGuid 的 Link 对象（对齐 C++ 行为）
        ArrayList<LinkKey> linkKeysToRemove = new ArrayList<>();
        for (var entry : linkKeyToObjGuid.entrySet()) {
            LinkKey key = entry.getKey();
            Long linkObjGuid = entry.getValue();
            if (linkObjGuid == null || linkObjGuid == 0L) {
                continue;
            }
            LinkSightObject linkObj = (LinkSightObject) sightRegistryCenter.getObject(linkObjGuid);
            if (linkObj != null && linkObj.getTargetGuid() == objGuid) {
                linkKeysToRemove.add(key);
            }
        }
        for (LinkKey key : linkKeysToRemove) {
            unregisterLinkModel(key.casterGuid(), key.uniqueId());
        }
    }

    public void onSummonAdded(GameUnit unit,

                             Set<Long> visibleSeedSnapshot,
                             ConcurrentHashMap<Long, Long> playerToHeroObjGuid,
                             ConcurrentHashMap<Long, GameUnit> units) {
        // 召唤物出生后，向当前在视野内的玩家定向发送 GOAppear（并更新 playerVisibleObjGuids）。
        if (unit == null || session.getBattleUnicastOutboundInternal() == null) {
            return;
        }
        long objGuid = unit.getObjectId();
        if (objGuid <= 0) {
            return;
        }
        if (!unit.isVisible()) {
            return;
        }
        if (playerToHeroObjGuid.isEmpty()) {
            return;
        }

        ArrayList<Long> single = new ArrayList<>(1);
        single.add(objGuid);

        for (var entry : playerToHeroObjGuid.entrySet()) {
            long playerGuid = entry.getKey();
            long heroObjGuid = entry.getValue() != null ? entry.getValue() : 0L;
            if (playerGuid <= 0) {
                continue;
            }

            boolean obWatcher = session.isPlayerObserver(playerGuid);

            GameUnit observer = heroObjGuid > 0 ? units.get(heroObjGuid) : null;
            if (!obWatcher) {
                // 非 OB watcher 必须有 observer。
                if (heroObjGuid <= 0 || observer == null) {
                    continue;
                }

                // 对齐 C++ `ISSightObject::IfInvisible` 的统一入口：
                // - 对敌方：默认不可见
                // - 对同阵营 sight：可见（由 CAMP 容器语义兜底）
                // - 若 watcher 显式具备反隐能力，则继续走正常距离判定
                if (unit.isInvisibleForSight()) {
                    GameObjectCamp oc = observer.getCamp();
                    GameObjectCamp tc = unit.getCamp();
                    if (oc != null && tc != null && GameObjectCamp.isEnemy(oc, tc)
                            && !observer.canRevealInvisibleForSight()) {
                        continue;
                    }
                }



                double range = getSightRange(observer);
                double r2 = range * range;

                double dx = unit.getPosX() - observer.getPosX();
                double dz = unit.getPosZ() - observer.getPosZ();
                double d2 = dx * dx + dz * dz;
                if (d2 > r2) {
                    continue;
                }
            }



            Set<Long> current = playerVisibleObjGuids.computeIfAbsent(playerGuid,
                    k -> (visibleSeedSnapshot != null ? new HashSet<>(visibleSeedSnapshot) : new HashSet<>()));

            if (addVisibleObjectForWatcher(playerGuid, objGuid, current)) {
                sendAppear(playerGuid, single, units);
            }
        }
    }

    public void bindChildSightObject(long parentObjGuid, long childObjGuid, ConcurrentHashMap<Long, GameUnit> units) {
        if (parentObjGuid <= 0 || childObjGuid <= 0) {
            return;
        }

        // 若 child 已绑定到其他 parent：先做一次"解绑+消失"，避免旧 watcher 残留。
        Long oldParent = cssSightMgr.getParentForChild(childObjGuid);
        if (oldParent != null && oldParent > 0 && oldParent != parentObjGuid) {
            unbindChildSightObject(oldParent, childObjGuid, units);
        }

        cssSightMgr.bindChild(parentObjGuid, childObjGuid);

        // 对齐 C++ AddChildSightObject：如果 parent 已在某些 watcher 视野内，则 child 立即对这些 watcher Appear。
        Set<Long> watchers = collectImmediateWatchersForParent(parentObjGuid);
        long ownerFallback = resolveOwnerWatcherFallback(parentObjGuid);
        if (watchers.isEmpty() && ownerFallback <= 0L) {
            return;
        }

        ArrayList<Long> single = new ArrayList<>(1);
        single.add(childObjGuid);
        for (Long watcherGuid : watchers) {
            if (watcherGuid == null || watcherGuid <= 0) {
                continue;
            }
            Set<Long> visible = playerVisibleObjGuids.computeIfAbsent(watcherGuid, k -> new HashSet<>());
            if (addVisibleObjectForWatcher(watcherGuid, childObjGuid, visible)) {
                sendAppear(watcherGuid, single, units);
            }
        }
        if (ownerFallback > 0L && !watchers.contains(ownerFallback)) {
            sendAppear(ownerFallback, single, units);
        }


    }

    public void unbindChildSightObject(long parentObjGuid, long childObjGuid, ConcurrentHashMap<Long, GameUnit> units) {
        if (parentObjGuid <= 0 || childObjGuid <= 0) {
            return;
        }

        // 先解绑关系，避免下一帧又被 expandAppearWithChildren 补回。
        cssSightMgr.unbindChild(childObjGuid);

        // 对齐 C++ RemoveChildSightObject：若 parent 当前在某些 watcher 视野内，则 child 立即对这些 watcher Disappear。
        Set<Long> watchers = collectImmediateWatchersForParent(parentObjGuid);
        long ownerFallback = resolveOwnerWatcherFallback(parentObjGuid);
        if (watchers.isEmpty() && ownerFallback <= 0L) {
            return;
        }

        ArrayList<Long> single = new ArrayList<>(1);
        single.add(childObjGuid);

        for (Long w : watchers) {
            long watcherGuid = (w != null) ? w : 0L;
            if (watcherGuid <= 0) {
                continue;
            }

            Set<Long> visible = playerVisibleObjGuids.get(watcherGuid);
            if (visible != null && removeVisibleObjectForWatcher(watcherGuid, childObjGuid, visible)) {
                sendDisappear(watcherGuid, single, units);
            }
        }
        if (ownerFallback > 0L && !watchers.contains(ownerFallback)) {
            sendDisappear(ownerFallback, single, units);
        }


    }

    private Set<Long> collectImmediateWatchersForParent(long parentObjGuid) {
        if (parentObjGuid <= 0) {
            return Collections.emptySet();
        }
        return new LinkedHashSet<>(cssSightMgr.getWatchersForObject(parentObjGuid));
    }

    private long resolveOwnerWatcherFallback(long parentObjGuid) {
        if (parentObjGuid <= 0) {
            return 0L;
        }
        Long ownerPlayerGuid = session.resolvePlayerGuidByHeroObjGuid(parentObjGuid);
        return ownerPlayerGuid != null && ownerPlayerGuid > 0 ? ownerPlayerGuid : 0L;
    }


    private List<Long> collectChildSightObjectSnapshot(long parentObjGuid) {
        if (parentObjGuid <= 0) {
            return Collections.emptyList();
        }
        LinkedHashSet<Long> out = new LinkedHashSet<>();
        ArrayList<Long> queue = new ArrayList<>();
        queue.add(parentObjGuid);
        for (int i = 0; i < queue.size(); i++) {
            Long parent = queue.get(i);
            if (parent == null || parent <= 0) {
                continue;
            }
            Set<Long> children = cssSightMgr.getChildrenSnapshot(parent);
            if (children == null || children.isEmpty()) {
                continue;
            }
            for (Long child : children) {
                if (child == null || child <= 0 || !out.add(child)) {
                    continue;
                }
                queue.add(child);
            }
        }
        return new ArrayList<>(out);
    }

    private void cleanupRemovedChildSightObjects(Collection<Long> childObjGuids) {
        if (childObjGuids == null || childObjGuids.isEmpty()) {
            return;
        }
        for (Long childObjGuid : childObjGuids) {
            long resolvedChildObjGuid = childObjGuid != null ? childObjGuid : 0L;
            if (resolvedChildObjGuid <= 0) {
                continue;
            }
            BuffSightObject removedBuff = buffChildObjects.remove(resolvedChildObjGuid);
            if (removedBuff != null) {
                buffIdToChildObjGuid.remove(removedBuff.getBuffId(), resolvedChildObjGuid);
            }
            PassiveSightObject removedPassive = passiveChildObjects.remove(resolvedChildObjGuid);
            if (removedPassive != null) {
                passiveUniqueIdToChildObjGuid.remove(removedPassive.getPassiveUniqueId(), resolvedChildObjGuid);
            }
            sightRegistryCenter.unregisterObject(resolvedChildObjGuid);
        }
    }

    private boolean dispatchRegisteredSightObjectEvent(long watcherGuid, long objGuid, boolean appear) {
        ISSightObject sightObject = sightRegistryCenter.getObject(objGuid);
        if (sightObject == null) {
            return false;
        }
        if (appear) {
            sightObject.onAppearInSight(watcherGuid, sightContext);
        } else {
            sightObject.onDisappearInSight(watcherGuid, sightContext);
        }
        return true;
    }

    private GameUnit resolveRegisteredUnitForDispatch(ISSightObject sightObject,
                                                      long objGuid,
                                                      ConcurrentHashMap<Long, GameUnit> units) {
        if (!(sightObject instanceof GameUnitSightAdapter) || objGuid <= 0) {
            return null;
        }
        GameUnit unit = units != null ? units.get(objGuid) : null;
        if (unit != null) {
            return unit;
        }
        return session.getUnitRegistry() != null ? session.getUnitRegistry().getUnit(objGuid) : null;
    }

    private long resolveSightNowMillis(long preferredNowMillis) {

        if (preferredNowMillis > 0L) {
            return preferredNowMillis;
        }
        long battleNow = session.getCurrentBattleTimeMillis();
        if (battleNow > 0L) {
            return battleNow;
        }
        if (lastTickNowMillis > 0L) {
            return lastTickNowMillis;
        }
        return System.currentTimeMillis();
    }

    /**
     * AOI 定向发送：把消息仅发送给"当前能看见该对象"的 watcher（对齐 C++ SendMsgToAllWatcher）。

     * <p>
     * 兜底：若尚未建立视野索引（或 unicast 不可用），则回退为全战斗广播。
     */
    public java.util.Set<Long> getWatchersForObject(long objGuid) {
        return cssSightMgr.getWatchersForObject(objGuid);
    }

    public SightNotifyService getSightNotifyService() {
        return sightNotifyService;
    }

    public com.gzc.just.play.last.war.sceneserver.sight.api.SightContext getSightContext() {
        return sightContext;
    }



    public com.gzc.just.play.last.war.sceneserver.sight.registry.SightObjectRegistry getSightObjectRegistry() {
        return sightRegistryCenter;
    }

    public com.gzc.just.play.last.war.sceneserver.sight.registry.SightLightRegistry getSightLightRegistry() {
        return sightRegistryCenter;
    }

    public void aoiSendToVisibleWatchers(long objGuid, int otherMsgId, Message msg) {
        if (objGuid <= 0 || msg == null) {
            return;
        }

        if (session.getBattleUnicastOutboundInternal() == null) {
            if (session.getBattleOutboundInternal() != null) {
                session.getBattleOutboundInternal().broadcast(session.getBattleId(), msg, otherMsgId);
            }
            return;
        }

        Set<Long> watchers = cssSightMgr.getWatchersForObject(objGuid);
        HashSet<Long> dst = watchers.isEmpty() ? new HashSet<>() : new HashSet<>(watchers);

        // SPECIAL 分组过滤：如果对象有 specialGroup，只向绑定了对应分组的 watcher 发送
        ISSightObject sightObject = sightRegistryCenter.getObject(objGuid);
        if (sightObject != null && sightObject.getSpecialGroup() > 0) {
            int objSpecialGroup = sightObject.getSpecialGroup();
            dst.removeIf(watcherGuid -> {
                CssSight override = watcherSightOverrides.get(watcherGuid);
                return override == null || override.getSpecialGroup() != objSpecialGroup;
            });
        }

        // 确保对象自己的 owner 至少能收到（例如视野未初始化的首帧）。
        Long owner = session.resolvePlayerGuidByHeroObjGuid(objGuid);
        if (owner != null && owner > 0) {
            // owner 也需要通过 specialGroup 检查
            if (sightObject != null && sightObject.getSpecialGroup() > 0) {
                CssSight override = watcherSightOverrides.get(owner);
                if (override == null || override.getSpecialGroup() != sightObject.getSpecialGroup()) {
                    owner = null; // 不添加 owner
                }
            }
            if (owner != null) {
                dst.add(owner);
            }
        }

        if (dst.isEmpty()) {
            return;
        }

        byte[] payload = msg.toByteArray();
        for (Long playerGuid : dst) {
            if (playerGuid == null || playerGuid <= 0) {
                continue;
            }
            session.getBattleUnicastOutboundInternal().sendToUser(playerGuid, otherMsgId, payload);
        }
    }

    // --------------------------------------------------------------------------
    // SendMsgToAllWatcher 两个重载 & 底层 sendMsgToWatchers
    // 对齐 C++ CSSBattle::SendMsgToAllWatcher / SendMsgToWatchers
    // --------------------------------------------------------------------------

    /**
     * 重载1：向能看见指定对象的 watcher 发送消息（对齐 C++ {@code SendMsgToAllWatcher(sMsg, n32MsgID, pGU)}）。
     * <p>
     * C++ 底层：{@code GetWatcher(pGU, watcherArray, length)} → 逐个 {@code PostMsgToGCLIULU}。
     * Java 底层：委托给 {@link #aoiSendToVisibleWatchers}。
     *
     * @param objGuid  对象的 GUID（能看见该对象的 watcher 才会收到消息）
     * @param msg      要发送的消息
     * @param msgId   消息 ID（protobuf MsgID 的 int 值）
     */
    public void sendMsgToAllWatcher(long objGuid, Message msg, int msgId) {
        aoiSendToVisibleWatchers(objGuid, msgId, msg);
    }

    /**
     * 重载2：向战斗中所有 watcher 广播消息（对齐 C++ {@code SendMsgToAllWatcher(sMsg, n32MsgID)}）。
     * <p>
     * C++ 底层：{@code GetAllWatcher(pWatcherVec)} → {@code SendMsgToWatchers}。
     * Java 底层：通过 {@link BattleSession.BattleOutbound#broadcast} 广播到整个战斗。
     * <p>
     * 注意：v1 不包含延迟发送（C++ 的 {@code dealyTime > 0} 分支），
     * 如需延迟发送，在调用侧自行控制时序。
     *
     * @param msg    要广播的消息
     * @param msgId 消息 ID（protobuf MsgID 的 int 值）
     */
    public void sendMsgToAllWatcher(Message msg, int msgId) {
        if (msg == null || msgId <= 0) {
            return;
        }
        if (session.getBattleOutboundInternal() != null) {
            session.getBattleOutboundInternal().broadcast(session.getBattleId(), msg, msgId);
        }
    }

    /**
     * 重载1（带延迟）：向能看见指定对象的 watcher 发送消息（对齐 C++ {@code SendMsgToAllWatcher(sMsg, n32MsgID, pGU)}）。
     * <p>
     * 如果 {@code delayTimeMs > 0}，则延迟发送；否则立即发送。
     *
     * @param objGuid      对象的 GUID（能看见该对象的 watcher 才会收到消息）
     * @param msg          要发送的消息
     * @param msgId       消息 ID（protobuf MsgID 的 int 值）
     * @param delayTimeMs 延迟时间（毫秒），0 或负数表示立即发送
     */
    public void sendMsgToAllWatcher(long objGuid, Message msg, int msgId, long delayTimeMs) {
        if (delayTimeMs > 0) {
            // 延迟发送：获取可见watcher列表，然后调用sendMsgToWatchers with delay
            Set<Long> visibleWatchers = getWatchersForObject(objGuid);
            sendMsgToWatchers(msg, msgId, visibleWatchers, delayTimeMs);
        } else {
            // 立即发送
            aoiSendToVisibleWatchers(objGuid, msgId, msg);
        }
    }

    /**
     * 重载2（带延迟）：向战斗中所有 watcher 广播消息（对齐 C++ {@code SendMsgToAllWatcher(sMsg, n32MsgID)}）。
     * <p>
     * 如果 {@code delayTimeMs > 0}，则延迟发送；否则立即广播。
     *
     * @param msg          要广播的消息
     * @param msgId       消息 ID（protobuf MsgID 的 int 值）
     * @param delayTimeMs 延迟时间（毫秒），0 或负数表示立即发送
     */
    public void sendMsgToAllWatcher(Message msg, int msgId, long delayTimeMs) {
        if (msg == null || msgId <= 0) {
            return;
        }
        if (delayTimeMs > 0) {
            // 延迟发送：获取所有watcher，然后调用sendMsgToWatchers with delay
            Set<Long> allWatchers = getAllWatcherGuids();
            sendMsgToWatchers(msg, msgId, allWatchers, delayTimeMs);
        } else {
            // 立即广播
            if (session.getBattleOutboundInternal() != null) {
                session.getBattleOutboundInternal().broadcast(session.getBattleId(), msg, msgId);
            }
        }
    }

    /**
     * 向指定的 watcher 集合发送消息（对齐 C++ {@code SendMsgToWatchers}）。
     * <p>
     * 可用于：向 OB 观众单独发送、向特定分组发送等场景。
     *
     * @param msg          要发送的消息
     * @param msgId       消息 ID（protobuf MsgID 的 int 值）
     * @param watcherGuids 目标 watcher 的 GUID 集合
     */
    public void sendMsgToWatchers(Message msg, int msgId, Set<Long> watcherGuids) {
        sendMsgToWatchers(msg, msgId, watcherGuids, 0);
    }

    /**
     * 向指定的 watcher 集合发送消息（对齐 C++ {@code SendMsgToWatchers}），支持延迟发送。
     * <p>
     * 如果 {@code delayTimeMs > 0}，消息将被加入延迟队列，由 {@code tick} 驱动发送；
     * 否则立即发送消息。
     *
     * @param msg          要发送的消息
     * @param msgId       消息 ID（protobuf MsgID 的 int 值）
     * @param watcherGuids 目标 watcher 的 GUID 集合
     * @param delayTimeMs 延迟时间（毫秒），0 或负数表示立即发送
     */
    public void sendMsgToWatchers(Message msg, int msgId, Set<Long> watcherGuids, long delayTimeMs) {
        if (msg == null || msgId <= 0 || watcherGuids == null || watcherGuids.isEmpty()) {
            return;
        }
        if (session.getBattleUnicastOutboundInternal() == null) {
            return;
        }

        // 延迟发送：将消息加入延迟队列
        if (delayTimeMs > 0) {
            byte[] payload = msg.toByteArray();
            Set<Long> targetPlayerGuids = new HashSet<>(watcherGuids);
            DelayedSendMsg delayedMsg = new DelayedSendMsg(payload, msgId, delayTimeMs, targetPlayerGuids);
            delayedSendMsgQueue.offer(delayedMsg);
            return;
        }

        // 立即发送
        byte[] payload = msg.toByteArray();
        for (Long watcherGuid : watcherGuids) {
            if (watcherGuid == null || watcherGuid <= 0) {
                continue;
            }
            session.getBattleUnicastOutboundInternal().sendToUser(watcherGuid, msgId, payload);
        }
    }

    /**
     * 处理到期延迟消息（由 {@code tick} 驱动调用）。
     * <p>
     * 遍历 {@code delayedSendMsgQueue}，发送所有已到期的消息。
     * 由于 {@code PriorityQueue} 按到期时间排序，如果头部消息未到期，则后续消息都未到期。
     *
     * @param nowMillis 当前时间戳（毫秒）
     */
    public void processDelayedMessages(long nowMillis) {
        while (!delayedSendMsgQueue.isEmpty()) {
            DelayedSendMsg msg = delayedSendMsgQueue.peek();
            if (msg != null && msg.isReady(nowMillis)) {
                delayedSendMsgQueue.poll(); // 移除并发送
                if (session.getBattleUnicastOutboundInternal() == null) {
                    continue;
                }
                for (Long watcherGuid : msg.targetPlayerGuids) {
                    if (watcherGuid == null || watcherGuid <= 0) {
                        continue;
                    }
                    session.getBattleUnicastOutboundInternal().sendToUser(watcherGuid, msg.msgId, msg.msgBytes);
                }
            } else {
                break; // 后续消息都未到期
            }
        }
    }

    /**
     * 获取所有 OB 观众（对齐 C++ 获取 OB 观众列表的逻辑）。
     * <p>
     * 遍历所有 watcher，通过 {@code watcherSource.isObWatcher()} 判断是否为 OB 观众。
     *
     * @return OB 观众 GUID 集合
     */
    public Set<Long> getObWatchers() {
        Set<Long> obWatchers = new HashSet<>();
        if (session == null || session.getPlayerRegistry() == null) {
            return obWatchers;
        }
        // 直接从 PlayerRegistry 获取 OB 观众，不依赖 currentWatcherGuids（tick 时序）
        // 对齐 C++：OB 观众无论是否在 AOI watcher 列表里，都应收到 SendMsgToSelfAndOB 消息
        for (Long playerGuid : session.getPlayerRegistry().getPlayerToHeroObjGuidMap().keySet()) {
            if (playerGuid != null && playerGuid > 0 && session.isPlayerObserver(playerGuid)) {
                obWatchers.add(playerGuid);
            }
        }
        return obWatchers;
    }

    /**
     * 清空延迟消息队列（用于战斗结束或系统关闭时清理资源）。
     * <p>
     * 对齐 C++ 中释放 {@code CSSBattle} 时的清理逻辑。
     */
    public void clearDelayedMessages() {
        delayedSendMsgQueue.clear();
    }

    /**
     * 获取所有 watcher 的 GUID 集合（对齐 C++ {@code GetAllWatcher}）。
     *
     * @return 所有 watcher 的 GUID 集合
     */
    public Set<Long> getAllWatcherGuids() {
        Set<Long> allWatchers = new HashSet<>();
        if (watcherSource == null) {
            return allWatchers;
        }
        Collection<Long> watcherGuids = watcherSource.getWatcherGuids();
        if (watcherGuids == null) {
            return allWatchers;
        }
        for (Long watcherGuid : watcherGuids) {
            if (watcherGuid != null && watcherGuid > 0) {
                allWatchers.add(watcherGuid);
            }
        }
        return allWatchers;
    }

    /**
     * 按类型发送消息（对齐 C++ {@code SendMsgToWatchersByType}）。
     * <p>
     * 根据 {@code SightMsgType} 类型决定行为：
     * - {@code ALL} 和 {@code SELF_AND_OB}：调用 {@code sendMsgToWatchers}
     * - {@code OB_ONLY}：什么都不做（C++ 中此类型的消息不通过此方法发送）
     * - {@code DEFAULT}：调用 {@code sendMsgToWatchers}
     *
     * @param sightType   消息发送类型
     * @param msg         要发送的消息
     * @param msgId      消息 ID（protobuf MsgID 的 int 值）
     * @param watcherGuids 目标 watcher 的 GUID 集合
     * @param delayTimeMs 延迟时间（毫秒），0 或负数表示立即发送
     */
    public void sendMsgToWatchersByType(SightMsgType sightType, Message msg, int msgId,
                                         Set<Long> watcherGuids, long delayTimeMs) {
        if (sightType == null) {
            return;
        }
        switch (sightType) {
            case ALL:
            case SELF_AND_OB:
            case DEFAULT:
                sendMsgToWatchers(msg, msgId, watcherGuids, delayTimeMs);
                break;
            case OB_ONLY:
                // C++ 中 OB_ONLY 类型的消息不通过此方法发送
                break;
        }
    }

    /**
     * 向自身玩家和 OB 观众发送消息（对齐 C++ {@code SendMsgToSelfAndOB}）。
     *
     * @param msg           要发送的消息
     * @param msgId        消息 ID（protobuf MsgID 的 int 值）
     * @param selfUserGuid 自身玩家 GUID
     */
    public void sendMsgToSelfAndOB(Message msg, int msgId, long selfUserGuid) {
        Set<Long> watchers = getObWatchers();
        if (selfUserGuid > 0) {
            watchers.add(selfUserGuid);
        }
        sendMsgToWatchers(msg, msgId, watchers, 0);
    }

    /**
     * 仅向 OB 观众发送消息（对齐 C++ {@code SendMsgToOB}）。
     *
     * @param msg   要发送的消息
     * @param msgId 消息 ID（protobuf MsgID 的 int 值）
     */
    public void sendMsgToOB(Message msg, int msgId) {
        Set<Long> watchers = getObWatchers();
        sendMsgToWatchers(msg, msgId, watchers, 0);
    }

    private boolean isWatcherEligibleForAoi(long watcherGuid) {
        return watcherGuid > 0 && !disconnectedWatchers.contains(watcherGuid);
    }

    private double getSightLightRange(long lightObjGuid, ConcurrentHashMap<Long, GameUnit> units) {
        if (lightObjGuid <= 0) {
            return 0.0;
        }
        ISSightLight lightObject = sightRegistryCenter.getLight(lightObjGuid);
        if (lightObject == null) {
            return 0.0;
        }
        return lightObject.getLightDistance(sightContext);
    }

    private double getSightLightX(long lightObjGuid, ConcurrentHashMap<Long, GameUnit> units) {
        ISSightObject sightObject = sightRegistryCenter.getObject(lightObjGuid);
        if (sightObject == null) {
            return 0.0;
        }
        return sightObject.getSightX(sightContext);
    }

    private double getSightLightZ(long lightObjGuid, ConcurrentHashMap<Long, GameUnit> units) {
        ISSightObject sightObject = sightRegistryCenter.getObject(lightObjGuid);
        if (sightObject == null) {
            return 0.0;
        }
        return sightObject.getSightZ(sightContext);
    }

    private boolean isPointCoveredBySightLight(Position pos, long lightObjGuid, ConcurrentHashMap<Long, GameUnit> units) {
        if (pos == null || lightObjGuid <= 0) {
            return false;
        }

        double r = getSightLightRange(lightObjGuid, units);
        if (r <= 0) {
            return false;
        }

        double dx = pos.getX() - getSightLightX(lightObjGuid, units);
        double dz = pos.getZ() - getSightLightZ(lightObjGuid, units);
        return (dx * dx + dz * dz) <= (r * r);
    }

    /**
     * 计算"能看见某个坐标点"的 watcher 列表。
     * <p>
     * 用于对齐 C++：某些非单位对象（例如场域/范围特效）并不一定与施法者可见性绑定，
     * 应按其自身空间位置决定是否对 watcher 可见。
     */
    public Set<Long> getWatchersForPosition(Position pos) {
        if (pos == null) {
            return Collections.emptySet();
        }

        var playerToHero = session.getPlayerRegistry() != null ? session.getPlayerRegistry().getPlayerToHeroObjGuidMap() : null;
        var units = session.getUnitRegistry() != null ? session.getUnitRegistry().getUnitsMap() : null;
        if (playerToHero == null || playerToHero.isEmpty() || units == null || units.isEmpty()) {
            return Collections.emptySet();
        }

        // 对齐 tick：CAMP watcher 的可见性由"友方英雄 light + sightExtraLights"并集共同决定。
        Map<GameObjectCamp, Set<Long>> campToLights = new HashMap<>();
        for (var e : playerToHero.entrySet()) {
            Long heroGuid = e.getValue();
            if (heroGuid == null || heroGuid <= 0) {
                continue;
            }
            GameUnit hero = units.get(heroGuid);
            if (hero == null || hero.isDead() || !hero.isVisible()) {
                continue;
            }
            GameObjectCamp camp = hero.getCamp();
            if (camp == null || camp == GameObjectCamp.ALL_PEACE) {
                continue;
            }
            campToLights.computeIfAbsent(camp, k -> new HashSet<>()).add(heroGuid);
        }
        // 收集 CAMP sight 的光源（用于"多 light 并集"的视野判定）
        for (CssSight sight : cssSightMgr.getSightList()) {
            if (sight == null || !sight.isCampSight()) {
                continue;
            }
            GameObjectCamp camp = sight.getCamp();
            if (camp == null || camp == GameObjectCamp.ALL_PEACE) {
                continue;
            }
            // 从 CssSight 的 lightSet 中提取 objGuid 集合
            Set<Long> lights = new HashSet<>();
            for (ISSightLight light : sight.getLightSet()) {
                if (light instanceof GameUnitSightAdapter) {
                    lights.add(((GameUnitSightAdapter) light).getObserverObjGuid());
                } else if (light instanceof RangeSightObject) {
                    lights.add(((RangeSightObject) light).getObjGuid());
                } // 根据需要添加其他 ISSightLight 实现
            }
            if (lights.isEmpty()) {
                continue;
            }
            campToLights.computeIfAbsent(camp, k -> new HashSet<>()).addAll(lights);
        }

        double px = pos.getX();
        double pz = pos.getZ();

        HashSet<Long> out = new HashSet<>();
        for (var e : playerToHero.entrySet()) {
            long playerGuid = e.getKey() != null ? e.getKey() : 0L;
            if (!isWatcherEligibleForAoi(playerGuid)) {
                continue;
            }

            // OB：上帝视角全图可见
            if (session.isPlayerObserver(playerGuid)) {
                out.add(playerGuid);
                continue;
            }

            Long heroGuid = e.getValue();
            if (heroGuid == null || heroGuid <= 0) {
                continue;
            }

            GameUnit observer = units.get(heroGuid);
            if (observer == null || observer.isDead() || !observer.isVisible()) {
                continue;
            }

            GameObjectCamp camp = observer.getCamp();

            boolean ok = false;
            if (camp != null && camp != GameObjectCamp.ALL_PEACE) {
                Set<Long> lights = campToLights.get(camp);
                if (lights != null && !lights.isEmpty()) {
                    for (Long lightGuid : lights) {
                        if (lightGuid == null || lightGuid <= 0) {
                            continue;
                        }
                        if (isPointCoveredBySightLight(pos, lightGuid, units)) {
                            ok = true;
                            break;
                        }
                    }
                }
            }

            if (!ok) {
                double r = getSightRange(observer);
                double dx = px - observer.getPosX();
                double dz = pz - observer.getPosZ();
                ok = (dx * dx + dz * dz) <= (r * r);
            }

            if (ok) {
                out.add(playerGuid);
            }
        }

        return out.isEmpty() ? Collections.emptySet() : out;
    }

    private double getSightRange(GameUnit observer) {
        if (observer == null) {
            return DEFAULT_SIGHT_RANGE;
        }
        long r = observer.getVisibilityRange();
        if (r <= 0) {
            return DEFAULT_SIGHT_RANGE;
        }
        // 对齐 C++ `GetLightDistance() = 3000`（SSGameUnit.h:154）：不再收敛到 200
        return Math.min((double) r, MAX_SIGHT_RANGE);
    }

    /**
     * Range/场域对象唯一键：同一施法者的 uniqueId 在同一场战斗里视为唯一。
     * <p>
     * 说明：这里不直接用 uniqueId 当 objGuid，是为了避免冲突以及与单位 objGuid 混淆。
     */
    private record RangeKey(long casterGuid, int uniqueId, int specialGroup) {
    }


    private record LinkKey(long casterGuid, int uniqueId) {
    }



    /**
     * 注册/更新一个普通 Range（非 SPECIAL 分组）。
     */
    public void registerOrUpdateRangeModel(long casterGuid, int effectId, int uniqueId, Vector3 dir, Position pos) {
        registerOrUpdateRangeModelInternal(casterGuid, effectId, uniqueId, dir, pos, 0);
    }

    /**
     * 注册/更新一个 SPECIAL 分组的 Range（非 CAMP/OB）。
     */
    public long registerOrUpdateSpecialRangeModel(int specialGroup,
                                                  long casterGuid,
                                                  int effectId,
                                                  int uniqueId,
                                                  Vector3 dir,
                                                  Position pos) {
        if (specialGroup <= 0) {
            return 0L;
        }
        return registerOrUpdateRangeModelInternal(casterGuid, effectId, uniqueId, dir, pos, specialGroup);
    }

    private long registerOrUpdateRangeModelInternal(long casterGuid,
                                                    int effectId,
                                                    int uniqueId,
                                                    Vector3 dir,
                                                    Position pos,
                                                    int specialGroup) {
        if (casterGuid <= 0 || effectId <= 0 || uniqueId <= 0 || pos == null) {
            return 0L;
        }

        RangeKey key = new RangeKey(casterGuid, uniqueId, specialGroup);
        long rangeObjGuid = rangeKeyToObjGuid.computeIfAbsent(key, k -> rangeObjGuidSeq.getAndDecrement());

        // 对齐 C++ AddSightLight(effect, effect, camp)：普通 Range 可作为 camp sight 的 Light。
        // SPECIAL 分组 Range 不挂载 CAMP Light，避免跨容器泄漏。
        int campGroup = 0;
        if (specialGroup == 0 && session != null && session.getUnitRegistry() != null) {
            GameUnit caster = session.getUnitRegistry().getUnitsMap().get(casterGuid);
            GameObjectCamp camp = caster != null ? caster.getCamp() : null;
            if (camp != null && camp != GameObjectCamp.ALL_PEACE) {
                campGroup = camp.getCode();
            }
        }

        final int resolvedCampGroup = campGroup;

        // 获取旧的 RangeSightObject（替代从 rangeObjGuidToModel 获取旧 Model）
        RangeSightObject prev = (RangeSightObject) sightRegistryCenter.getObject(rangeObjGuid);
        RangeSightObject sightObject = new RangeSightObject(
                rangeObjGuid,
                casterGuid,
                effectId,
                uniqueId,
                dir,
                pos,
                campGroup,
                specialGroup);
        sightRegistryCenter.registerObject(sightObject);
        sightRegistryCenter.registerLight(sightObject);

        if (prev == null) {
            // 对齐 C++ CSSkillEffect_Range::Begin：注册为可见对象并发送 Appear 消息
            addSightObject(sightObject);
            
            if (resolvedCampGroup > 0) {
                // 添加到阵营 sight 中
                GameObjectCamp campForSight = GameObjectCamp.fromCode(resolvedCampGroup);
                CssSight sight = getSightByCamp(campForSight, true, false);
                if (sight != null) {
                    ISSightLight light = sightRegistryCenter.getLight(rangeObjGuid);
                    if (light != null) {
                        sight.addSightLight(light);
                    }
                }
            }
            seedRangeToCurrentWatchers(sightObject);
        } else {
            // 更新现有对象：如果阵营发生变化，需要更新光源
            if (prev.getCampGroup() != resolvedCampGroup) {
                if (prev.getCampGroup() > 0) {
                    // 从旧阵营 sight 中移除光源
                    CssSight oldSight = campToSight.get(prev.getCampGroup());
                    if (oldSight != null) {
                        ISSightLight light = sightRegistryCenter.getLight(rangeObjGuid);
                        if (light != null) {
                            oldSight.removeSightLight(light);
                        }
                    }
                }
                if (resolvedCampGroup > 0) {
                    // 添加到新阵营 sight 中
                    GameObjectCamp campForSight = GameObjectCamp.fromCode(resolvedCampGroup);
                    CssSight sight = getSightByCamp(campForSight, true, false);
                    if (sight != null) {
                        ISSightLight light = sightRegistryCenter.getLight(rangeObjGuid);
                        if (light != null) {
                            sight.addSightLight(light);
                        }
                    }
                }
            }
        }

        // Range 作为 extra light 会影响 camp sight 对敌方对象的判定，下一拍强制全量刷新。
        lastSightFullUpdateMillis = 0;
        return rangeObjGuid;
    }

    /**
     * 取消注册一个普通 Range（非 SPECIAL 分组）。
     */
    public boolean unregisterRangeModel(long casterGuid, int uniqueId) {
        return unregisterRangeModelInternal(casterGuid, uniqueId, /*scopedSightGroup=*/0);
    }

    public boolean unregisterSpecialRangeModel(int specialGroup, long casterGuid, int uniqueId) {
        if (specialGroup <= 0) {
            return false;
        }
        return unregisterRangeModelInternal(casterGuid, uniqueId, specialGroup);
    }

    private boolean unregisterRangeModelInternal(long casterGuid, int uniqueId, int scopedSightGroup) {
        if (casterGuid <= 0 || uniqueId <= 0) {
            return false;
        }

        RangeKey key = new RangeKey(casterGuid, uniqueId, scopedSightGroup);
        Long rangeObjGuid = rangeKeyToObjGuid.remove(key);
        if (rangeObjGuid == null) {
            return false;
        }

        // 从 sightRegistryCenter 获取 RangeSightObject（替代从 rangeObjGuidToModel 获取 Model）
        RangeSightObject sightObject = (RangeSightObject) sightRegistryCenter.getObject(rangeObjGuid);
        ISSightLight registeredLight = sightRegistryCenter.getLight(rangeObjGuid);
        if (sightObject == null) {
            sightRegistryCenter.unregisterObject(rangeObjGuid);
            sightRegistryCenter.unregisterLight(rangeObjGuid);
            // 仍尝试把残留的可见集合清掉（保险）。
            for (var e : playerVisibleObjGuids.entrySet()) {
                long watcherGuid = e.getKey();
                Set<Long> visible = e.getValue();
                if (visible != null) {
                    removeVisibleObjectForWatcher(watcherGuid, rangeObjGuid, visible);
                }
            }
            lastSightFullUpdateMillis = 0;
            return true;
        }

        // 对齐 C++ CSSkillEffect_Range::End：注销可见对象并发送 Disappear 消息
        if (sightObject != null) {
            removeSightObject(sightObject);
        }

        // 回收 SightLight（对齐 C++ RemoveSightLight）。
        if (sightObject != null && sightObject.getCampGroup() > 0) {
            // 从阵营 sight 中移除光源
            CssSight sight = campToSight.get(sightObject.getCampGroup());
            if (sight != null && registeredLight != null) {
                sight.removeSightLight(registeredLight);
            }
        }

        sightRegistryCenter.unregisterObject(rangeObjGuid);
        sightRegistryCenter.unregisterLight(rangeObjGuid);

        // 逐玩家清理可见集合并发送 RangeEnd（精确可见集合）。
        for (var e : playerVisibleObjGuids.entrySet()) {
            long watcherGuid = e.getKey();
            Set<Long> visible = e.getValue();
            if (watcherGuid <= 0 || visible == null) {
                continue;
            }
            if (removeVisibleObjectForWatcher(watcherGuid, rangeObjGuid, visible)) {
                if (sightObject != null) {
                    sightNotifyService.sendRangeDisappear(watcherGuid, sightObject);
                }
            }
        }

        // Range light 被回收后，下一拍需要重新全量校正由其揭示的非 Sensitive 目标。
        lastSightFullUpdateMillis = 0;
        return true;
    }

    private Set<Long> getWatchersBySpecialGroup(int specialGroup) {
        if (specialGroup <= 0) {
            return Collections.emptySet();
        }
        var playerToHero = session.getPlayerRegistry() != null ? session.getPlayerRegistry().getPlayerToHeroObjGuidMap() : null;
        if (playerToHero == null || playerToHero.isEmpty()) {
            return Collections.emptySet();
        }

        HashSet<Long> out = new HashSet<>();
        for (Long wg : playerToHero.keySet()) {
            long watcherGuid = (wg != null) ? wg : 0L;
            if (!isWatcherEligibleForAoi(watcherGuid)) {
                continue;
            }
            CssSight wk = watcherSightOverrides.get(watcherGuid);
            if (wk != null && wk.getSpecialGroup() == specialGroup) {
                out.add(watcherGuid);
            }
        }

        return out.isEmpty() ? Collections.emptySet() : out;
    }

    private void seedRangeToCurrentWatchers(RangeSightObject sightObject) {
        if (sightObject == null || sightObject.getPos() == null) {
            return;
        }
        if (session.getBattleUnicastOutboundInternal() == null) {
            return;
        }

        Set<Long> watchers = new LinkedHashSet<>();
        if (sightObject.getSpecialGroup() > 0) {
            watchers.addAll(getWatchersBySpecialGroup(sightObject.getSpecialGroup()));
        } else {
            var playerToHero = session.getPlayerRegistry() != null
                    ? session.getPlayerRegistry().getPlayerToHeroObjGuidMap()
                    : null;
            if (playerToHero != null && !playerToHero.isEmpty()) {
                for (Long w : playerToHero.keySet()) {
                    long watcherGuid = w != null ? w : 0L;
                    if (!isWatcherEligibleForAoi(watcherGuid)) {
                        continue;
                    }
                    CssSight sight = getSightForWatcher(watcherGuid);
                    if (sightObject.isInSightContainer(sight, sightContext)) {
                        watchers.add(watcherGuid);
                    }
                }
            }
            watchers.addAll(getWatchersForPosition(sightObject.getPos()));
            Long owner = session.resolvePlayerGuidByHeroObjGuid(sightObject.getCasterGuid());
            if (owner != null && isWatcherEligibleForAoi(owner)) {
                watchers.add(owner);
            }
        }
        if (watchers.isEmpty()) {
            return;
        }

        // 对齐 C++ AddSightLight(effect, effect, camp)：普通 Range 可作为 camp sight 的 Light。
        // 强制执行 MAX_SIGHTS_PER_OBJECT 限制，但允许同一 sight 内的多个 watcher 共享同一个对象。
        // 收集所有需要接收消息的观察者，然后批量发送。
        Set<Long> needSendWatchers = new LinkedHashSet<>();
        for (Long w : watchers) {
            long watcherGuid = w != null ? w : 0L;
            if (watcherGuid <= 0) {
                continue;
            }

            CssSight sight = getSightForWatcher(watcherGuid);
            Set<CssSight> tracked = cssSightMgr.getTrackedSightsForObject(sightObject.getSightGuid());
            if (tracked != null && tracked.size() >= CssSightMgr.MAX_SIGHTS_PER_OBJECT && !tracked.contains(sight)) {
                continue;
            }

            Set<Long> visible = playerVisibleObjGuids.computeIfAbsent(watcherGuid, k -> new HashSet<>());
            if (addVisibleObjectForWatcher(watcherGuid, sightObject.getSightGuid(), visible, sight)) {
                needSendWatchers.add(watcherGuid);
            }
        }

        // 批量发送 Range 出现消息
        if (!needSendWatchers.isEmpty()) {
            sightNotifyService.sendRangeAppearToWatchers(needSendWatchers, sightObject);
        }
    }

    /**
     * 根据 watcherGuid 获取其所在的 CssSight（对齐 C++ 的 sight 容器语义）。
     */
    private CssSight getSightForWatcher(long watcherGuid) {
        if (watcherGuid <= 0) {
            return cssSightMgr.getDefaultSight();
        }

        // 优先从 watcherToSightMap 获取（由 doSightDiff 维护）
        CssSight sight = cssSightMgr.getSightForWatcher(watcherGuid);
        if (sight != null && sight != cssSightMgr.getDefaultSight()) {
            return sight;
        }

        // fallback：优先 SPECIAL / OB，再回落 CAMP/DEFAULT，保持与 tick 路径一致。
        if (session.isPlayerObserver(watcherGuid)) {
            return obSight;
        }

        CssSight specialSight = watcherSightOverrides.get(watcherGuid);
        if (specialSight != null) {
            return specialSight;
        }

        Long heroObjGuid = session.getPlayerRegistry() != null
                ? session.getPlayerRegistry().getPlayerToHeroObjGuidMap().get(watcherGuid)
                : null;
        if (heroObjGuid != null && heroObjGuid > 0) {
            GameUnit hero = session.getUnitRegistry() != null
                    ? session.getUnitRegistry().getUnitsMap().get(heroObjGuid)
                    : null;
            if (hero != null) {
                GameObjectCamp camp = hero.getCamp();
                if (camp != null && camp != GameObjectCamp.ALL_PEACE) {
                    // 对齐 C++：复用 getSightByCamp 获取/创建阵营视野
                    CssSight campSight = getSightByCamp(camp, true, false);
                    if (campSight != null) {
                        return campSight;
                    }
                }
            }
        }

        return cssSightMgr.getDefaultSight();
    }




    /**
     * 对齐 C++ {@code CSSBattle::GetSightByCamp(EGameObjectCamp eCamp, bool bIfAutoBuild, bool bIfOBSight)}。
     *
     * <ul>
     *   <li>若找到且 {@code ifOBSight == true}，设置视野类型为 {@link SightType#OB} 并返回</li>
     *   <li>若未找到且 {@code ifAutoBuild == true} 且阵营不是 {@link GameObjectCamp#ALL_ENEMY}，自动创建新 {@link CssSight} 并返回</li>
     *   <li>若未找到且 {@code ifAutoBuild == false}，返回 {@code null}</li>
     * </ul>
     *
     * @param camp          阵营（对应 C++ {@code EGameObjectCamp}）
     * @param ifAutoBuild   当阵营视野不存在时，是否自动创建
     * @param ifOBSight    是否设置为 OB 视野类型
     * @return 对应阵营的 {@link CssSight}，若不存在且不允许自动创建则返回 {@code null}
     */
    public CssSight getSightByCamp(GameObjectCamp camp, boolean ifAutoBuild, boolean ifOBSight) {
        if (camp == null) {
            return null;
        }

        Integer campCode = camp.getCode();
        CssSight sight = campToSight.get(campCode);

        if (sight != null) {
            if (ifOBSight) {
                sight.setSightType(SightType.OB);
            }
            return sight;
        }

        if (ifAutoBuild && camp != GameObjectCamp.ALL_ENEMY) {
            CssSight newSight = new CssSight();
            newSight.setCampSight(true);
            newSight.setCamp(camp);
            if (ifOBSight) {
                newSight.setSightType(SightType.OB);
            }
            campToSight.put(campCode, newSight);
            return newSight;
        }

        return null;
    }

    /**
     * 对齐 C++ {@code CSSBattle::RemoveSightByCamp(EGameObjectCamp eCamp)}。
     *
     * <p>移除指定阵营的视野：
     * <ul>
     *   <li>若 {@code camp} 为 {@code null}，直接返回（无操作）</li>
     *   <li>若指定阵营的视野存在，从 {@code CssSightMgr} 中删除该视野，并从 {@code campToSight} Map中移除引用</li>
     *   <li>若指定阵营的视野不存在，直接返回（无操作）</li>
     * </ul>
     *
     * @param camp 阵营（对应 C++ {@code EGameObjectCamp}）
     */
    public void removeSightByCamp(GameObjectCamp camp) {
        // 对齐 C++：如果 camp 为 null，直接返回
        if (camp == null) {
            return;
        }

        Integer campCode = camp.getCode();
        CssSight sight = campToSight.get(campCode);

        // 对齐 C++：如果视野不存在，直接返回（无操作）
        if (sight == null) {
            return;
        }

        // 决策3：先从 CssSightMgr 中删除视野
        cssSightMgr.removeSight(sight);

        // 再从 campToSight Map 中移除引用
        campToSight.remove(campCode);
    }

    /**
     * 对齐 C++ {@code CSSBattle::AddISSUserToSight(CSSUser* pIUser, EGameObjectCamp eCamp, bool bIfOBSight)}。
     *
     * <p>将玩家添加到指定阵营的视野中：
     * <ul>
     *   <li>若 {@code camp} 为 {@code null} 或 {@code playerGuid <= 0}，直接返回（无操作）</li>
     *   <li>通过 {@link #getSightByCamp} 获取或创建阵营视野</li>
     *   <li>将玩家添加到 {@code watcherSightOverrides}，使其在下一次 {@code tick()} 时使用该阵营视野</li>
     *   <li>将玩家添加为视野的观察者（调用 {@code CssSight.addWatcher}）</li>
     *   <li>重置 {@code lastSightFullUpdateMillis} 以强制下一次 tick 进行全量更新</li>
     * </ul>
     *
     * @param playerGuid 玩家 GUID（对应 C++ {@code CSSUser*}）
     * @param camp       阵营（对应 C++ {@code EGameObjectCamp}）
     * @param ifOBSight  是否设置为 OB 视野类型
     */
    public void addUserToSight(long playerGuid, GameObjectCamp camp, boolean ifOBSight) {
        // 对齐 C++：如果 camp 为 null 或 playerGuid 无效，直接返回
        if (camp == null || playerGuid <= 0) {
            return;
        }

        // 获取或创建阵营视野（对齐 C++ bIfAutoBuild=TRUE）
        CssSight sight = getSightByCamp(camp, true, ifOBSight);
        if (sight == null) {
            return;
        }

        // 将玩家添加到 watcherSightOverrides，使其使用此阵营视野
        watcherSightOverrides.put(playerGuid, sight);

        // 将玩家添加为视野的观察者
        sight.addWatcher(playerGuid);

        // 对齐 C++ AddWatcherAndCheck()：立即检查所有现有视野对象并发送 Appear 消息
        // 而不是延迟到下一次 tick
        triggerImmediateCheckForWatcher(playerGuid);
    }

    /**
     * 对齐 C++ AddWatcherAndCheck()：为新添加的观察者立即执行一次视野检查。
     * <p>
     * 该方法会检查所有现有视野对象，将新观察者可见的对象立即标记为 Appear。
     */
    private void triggerImmediateCheckForWatcher(long playerGuid) {
        if (playerGuid <= 0 || session.getBattleUnicastOutboundInternal() == null) {
            return;
        }

        // 获取当前的 playerToHeroObjGuid 和 units
        var playerToHeroObjGuid = session.getPlayerRegistry() != null 
                ? session.getPlayerRegistry().getPlayerToHeroObjGuidMap() 
                : null;
        var units = session.getUnitRegistry() != null 
                ? session.getUnitRegistry().getUnitsMap() 
                : null;

        if (playerToHeroObjGuid == null || units == null) {
            return;
        }

        // 更新 current* 字段，供类级 watcherSource/objectSource 使用
        currentWatcherGuids.clear();
        currentWatcherGuids.add(playerGuid);  // 只检查新观察者

        currentObjectGuids.clear();
        currentObjectGuids.addAll(units.keySet());
        currentObjectGuids.addAll(sightRegistryCenter.snapshotObjectGuids());

        currentPlayerToHeroObjGuid.clear();
        currentPlayerToHeroObjGuid.putAll(playerToHeroObjGuid);

        currentUnits.clear();
        currentUnits.putAll(units);

        // 调用 cssSightMgr.tick() 对新观察者执行立即检查
        long nowMillis = System.currentTimeMillis();
        boolean fullUpdate = true;  // 新观察者需要全量更新
        cssSightMgr.tick(nowMillis, fullUpdate, sourceAdapter, sourceAdapter, sourceAdapter, sightContext);

        // 恢复 currentWatcherGuids 为所有观察者（供后续正常 tick 使用）
        currentWatcherGuids.clear();
        for (Long watcherGuid : playerToHeroObjGuid.keySet()) {
            long resolvedWatcherGuid = watcherGuid != null ? watcherGuid : 0L;
            if (resolvedWatcherGuid <= 0 || disconnectedWatchers.contains(resolvedWatcherGuid)) {
                continue;
            }
            currentWatcherGuids.add(resolvedWatcherGuid);
        }
    }

    /**
     * 对齐 C++ {@code CSSBattle::RemoveISSUserToSight(EGameObjectCamp eCamp, CSSUser* pWatcher)}。
     *
     * <p>从指定阵营的视野中移除玩家观察者（{@code addUserToSight} 的逆操作）：
     * <ul>
     *   <li>若 {@code camp} 为 {@code null} 或 {@code playerGuid <= 0}，直接返回（无操作）</li>
     *   <li>通过 {@link #getSightByCamp} 获取阵营视野（不自动创建）</li>
     *   <li>若视野存在，调用 {@code CssSight.removeWatcher(playerGuid)} 移除观察者</li>
     *   <li>清理 {@code watcherSightOverrides} 中的玩家-视野绑定关系</li>
     * </ul>
     *
     * @param playerGuid 玩家 GUID（对应 C++ {@code CSSUser*}）
     * @param camp       阵营（对应 C++ {@code EGameObjectCamp}）
     */
    public void removeUserFromSight(long playerGuid, GameObjectCamp camp) {
        // 对齐 C++：如果 camp 为 null 或 playerGuid 无效，直接返回
        if (camp == null || playerGuid <= 0) {
            return;
        }

        // 获取阵营视野（对齐 C++ bIfAutoBuild=FALSE，不自动创建）
        CssSight sight = getSightByCamp(camp, false, false);
        if (sight == null) {
            // 视野不存在，说明已被清理，直接返回
            return;
        }

        // 从视野中移除观察者（对齐 C++ pSight->RemoveWatcher(pWatcher)）
        sight.removeWatcher(playerGuid);

        // 清理 watcherSightOverrides 中的玩家-视野绑定（对齐 C++ 行为）
        watcherSightOverrides.remove(playerGuid);
    }

    /**
     * 对齐 C++ {@code CSSightMgr::AddSightObject}：
     * 将视野对象注册到视野系统，并立即向可见观察者发送 Appear 消息。
     *
     * @param obj 视野对象（如 GameUnit、RangeSightObject 等）
     */
    public void addSightObject(ISSightObject obj) {
        if (obj == null) {
            return;
        }

        // 遍历所有 CssSight（对齐 C++ m_SightVec）
        for (CssSight sight : cssSightMgr.getSightList()) {
            if (sight == null) {
                continue;
            }

            // 判断对象是否在该 sight 中可见（对齐 C++ pObject->GetOwner() == pSight || pSight->IsInSight(pObject)）
            boolean visible = obj.isInSightContainer(sight, sightContext)
                    || sight.isInSight(sightContext, obj);
            if (!visible) {
                continue;
            }

            // 对齐 C++ pSight->HasWatcher()：若该 sight 有观察者，立即发送 Appear
            if (sight.hasWatcher()) {
                // getWatchers() 返回 Map<watcherGuid, Set<childObjGuid>>
                for (Long watcherGuid : sight.getWatchers().keySet()) {
                    if (watcherGuid == null || watcherGuid <= 0) {
                        continue;
                    }
                    try {
                        obj.onAppearInSight(watcherGuid, sightContext);
                    } catch (Exception e) {
                        // 记录日志，不抛出异常
                    }
                }
            }
        }

        // 对齐 C++ m_SightObjectMap.insert(pair(pObject, info))：注册到 sightRegistryCenter
        sightRegistryCenter.registerObject(obj);
    }

    /**
     * 对齐 C++ {@code CSSightMgr::RemoveSightObject}：
     * 将视野对象从视野系统注销，并立即向观察者发送 Disappear 消息。
     *
     * @param obj 视野对象（如 GameUnit、RangeSightObject 等）
     */
    public void removeSightObject(ISSightObject obj) {
        if (obj == null) {
            return;
        }

        long objGuid = obj.getSightGuid();

        // 对齐 C++ m_SightObjectMap.find(pObject)：获取对象当前可见的 sight 集合
        Set<CssSight> trackedSights = cssSightMgr.getTrackedSightsForObject(objGuid);

        if (trackedSights != null) {
            for (CssSight sight : trackedSights) {
                if (sight == null) {
                    continue;
                }

                // 对齐 C++ pInfo->childSet：先对子对象发送 OnDisappearInSight
                Set<Long> children = cssSightMgr.getChildrenSnapshot(objGuid);
                if (children != null) {
                    for (Long childObjGuid : children) {
                        if (childObjGuid == null || childObjGuid <= 0) {
                            continue;
                        }
                        ISSightObject child = sightRegistryCenter.getObject(childObjGuid);
                        if (child != null && sight.hasWatcher()) {
                            // getWatchers() 返回 Map<watcherGuid, Set<childObjGuid>>
                            for (Long watcherGuid : sight.getWatchers().keySet()) {
                                if (watcherGuid == null || watcherGuid <= 0) {
                                    continue;
                                }
                                try {
                                    child.onDisappearInSight(watcherGuid, sightContext);
                                } catch (Exception e) {
                                    // 记录日志，不抛出异常
                                }
                            }
                        }
                    }
                }

                // 对齐 C++ pObject->OnDisappearInSight(pSight->GetWatchers())
                if (sight.hasWatcher()) {
                    // getWatchers() 返回 Map<watcherGuid, Set<childObjGuid>>
                    for (Long watcherGuid : sight.getWatchers().keySet()) {
                        if (watcherGuid == null || watcherGuid <= 0) {
                            continue;
                        }
                        try {
                            obj.onDisappearInSight(watcherGuid, sightContext);
                        } catch (Exception e) {
                            // 记录日志，不抛出异常
                        }
                    }
                }
            }
        }

        // 对齐 C++ m_SightObjectMap.erase(iter)：将对象从 sightRegistryCenter 注销
        sightRegistryCenter.unregisterObject(objGuid);
    }

    public long registerOrUpdateLinkModel(long casterGuid,
                                          Position beginPos,
                                          long targetGuid,
                                          int effectId,
                                          int uniqueId,
                                          boolean useCasterPosAsStartPoint) {
        if (casterGuid <= 0 || targetGuid <= 0 || effectId <= 0 || uniqueId <= 0) {
            return 0L;
        }

        LinkKey key = new LinkKey(casterGuid, uniqueId);
        long linkObjGuid = linkKeyToObjGuid.computeIfAbsent(key, k -> linkObjGuidSeq.getAndDecrement());
        // 获取旧的 LinkSightObject（替代从 linkObjGuidToModel 获取旧 Model）
        LinkSightObject prev = (LinkSightObject) sightRegistryCenter.getObject(linkObjGuid);
        LinkSightObject sightObject = new LinkSightObject(
                linkObjGuid,
                casterGuid,
                targetGuid,
                effectId,
                uniqueId,
                beginPos,
                useCasterPosAsStartPoint);
        sightRegistryCenter.registerObject(sightObject);
        // 对齐 C++ CSSkillEffect_Link::Begin()：将 Link 注册为 target 的 child sight object
        bindChildSightObject(targetGuid, linkObjGuid, null);
        if (prev == null) {
            seedLinkToCurrentWatchers(sightObject);
        }
        return linkObjGuid;
    }

    public boolean unregisterLinkModel(long casterGuid, int uniqueId) {
        if (casterGuid <= 0 || uniqueId <= 0) {
            return false;
        }

        LinkKey key = new LinkKey(casterGuid, uniqueId);
        Long linkObjGuid = linkKeyToObjGuid.remove(key);
        if (linkObjGuid == null) {
            return false;
        }

        // 从 sightRegistryCenter 获取 LinkSightObject（替代从 linkObjGuidToModel 获取 Model）
        LinkSightObject sightObject = (LinkSightObject) sightRegistryCenter.getObject(linkObjGuid);
        // 对齐 C++ CSSkillEffect_Link::End()：先解绑 child sight object，再注销
        if (sightObject != null) {
            unbindChildSightObject(sightObject.getTargetGuid(), linkObjGuid, null);
        }
        sightRegistryCenter.unregisterObject(linkObjGuid);
        if (sightObject == null) {
            for (var e : playerVisibleObjGuids.entrySet()) {
                long watcherGuid = e.getKey();
                Set<Long> visible = e.getValue();
                if (removeVisibleObjectForWatcher(watcherGuid, linkObjGuid, visible)) {
                }

            }
            return true;
        }

        // 收集所有需要接收消息的观察者，然后批量发送
        Set<Long> needSendWatchers = new LinkedHashSet<>();
        for (var e : playerVisibleObjGuids.entrySet()) {
            long watcherGuid = e.getKey();
            Set<Long> visible = e.getValue();
            if (watcherGuid <= 0 || visible == null) {
                continue;
            }
            if (removeVisibleObjectForWatcher(watcherGuid, linkObjGuid, visible)) {
                needSendWatchers.add(watcherGuid);
            }
        }

        // 批量发送 Link 消失消息
        if (!needSendWatchers.isEmpty()) {
            sightNotifyService.sendLinkDisappearToWatchers(needSendWatchers, sightObject);
        }

        return true;
    }

    private void seedLinkToCurrentWatchers(LinkSightObject sightObject) {
        if (sightObject == null || sightObject.getTargetGuid() <= 0) {
            return;
        }
        if (session.getBattleUnicastOutboundInternal() == null) {
            return;
        }

        Set<Long> watchers = getWatchersByVisibleObject(sightObject.getTargetGuid());
        if (watchers.isEmpty()) {
            return;
        }

        // 收集所有需要接收消息的观察者，然后批量发送
        Set<Long> needSendWatchers = new LinkedHashSet<>();
        for (Long w : watchers) {
            long watcherGuid = w != null ? w : 0L;
            if (watcherGuid <= 0) {
                continue;
            }
            Set<Long> visible = playerVisibleObjGuids.computeIfAbsent(watcherGuid, k -> new HashSet<>());
            if (addVisibleObjectForWatcher(watcherGuid, sightObject.getSightGuid(), visible)) {
                needSendWatchers.add(watcherGuid);
            }
        }

        // 批量发送 Link 出现消息
        if (!needSendWatchers.isEmpty()) {
            sightNotifyService.sendLinkAppearToWatchers(needSendWatchers, sightObject);
        }
    }

    private Set<Long> getWatchersByVisibleObject(long objGuid) {
        if (objGuid <= 0) {
            return Collections.emptySet();
        }
        HashSet<Long> out = new HashSet<>();
        for (var e : playerVisibleObjGuids.entrySet()) {
            long watcherGuid = e.getKey();
            Set<Long> visible = e.getValue();
            if (watcherGuid <= 0 || visible == null) {
                continue;
            }
            if (visible.contains(objGuid)) {
                out.add(watcherGuid);
            }
        }
        return out.isEmpty() ? Collections.emptySet() : out;
    }



    // ==================== 虚拟 SightObject（trap/私人特效/关卡物件） ====================


    private enum VirtualCategory {
        /** 典型：陷阱/地雷/机关（只对 owner 可见，且对 owner 恒可见）。 */
        TRAP,
        /** 典型：仅自己可见的特效/提示（只对 owner 可见，且对 owner 恒可见）。 */
        PRIVATE_EFFECT,
        /** 典型：关卡物件/地图机关（对所有 watcher 恒可见）。 */
        LEVEL_OBJECT
    }

    private record VirtualKey(VirtualCategory category, long ownerObjGuid, int uniqueId, int specialGroup) {
    }


    public long registerOrUpdateTrapModel(long ownerObjGuid, int trapId, int uniqueId, Position pos) {
        return registerOrUpdateVirtualModel(VirtualCategory.TRAP, ownerObjGuid, trapId, uniqueId, pos, 0);
    }


    public boolean unregisterTrapModel(long ownerObjGuid, int uniqueId) {
        return unregisterVirtualModel(VirtualCategory.TRAP, ownerObjGuid, uniqueId, /*scopedSightGroup=*/0);
    }


    public long registerOrUpdatePrivateEffectModel(long ownerObjGuid, int effectId, int uniqueId, Position pos) {
        return registerOrUpdateVirtualModel(VirtualCategory.PRIVATE_EFFECT, ownerObjGuid, effectId, uniqueId, pos, 0);
    }


    public boolean unregisterPrivateEffectModel(long ownerObjGuid, int uniqueId) {
        return unregisterVirtualModel(VirtualCategory.PRIVATE_EFFECT, ownerObjGuid, uniqueId, /*scopedSightGroup=*/0);
    }


    public long registerOrUpdateLevelObjectModel(int objectId, int uniqueId, Position pos) {
        // LEVEL_OBJECT 不强制要求 owner。
        return registerOrUpdateVirtualModel(VirtualCategory.LEVEL_OBJECT, /*ownerObjGuid=*/0L, objectId, uniqueId, pos, 0);
    }

    /**
     * 非 CAMP/OB 的专用 sightKey 场景：把 LEVEL_OBJECT 绑定到 SPECIAL sight 容器。
     */
    public long registerOrUpdateSpecialLevelObjectModel(int specialGroup, int objectId, int uniqueId, Position pos) {
        if (specialGroup <= 0) {
            return 0L;
        }
        return registerOrUpdateVirtualModel(VirtualCategory.LEVEL_OBJECT, /*ownerObjGuid=*/0L, objectId, uniqueId, pos, specialGroup);
    }

    public boolean unregisterLevelObjectModel(int uniqueId) {
        return unregisterVirtualModel(VirtualCategory.LEVEL_OBJECT, /*ownerObjGuid=*/0L, uniqueId, /*scopedSightGroup=*/0);
    }

    public boolean unregisterSpecialLevelObjectModel(int specialGroup, int uniqueId) {
        if (specialGroup <= 0) {
            return false;
        }
        return unregisterVirtualModel(VirtualCategory.LEVEL_OBJECT, /*ownerObjGuid=*/0L, uniqueId, specialGroup);
    }

    private long registerOrUpdateVirtualModel(VirtualCategory category,
                                              long ownerObjGuid,
                                              int typeId,
                                              int uniqueId,
                                              Position pos,
                                              int specialGroup) {
        if (category == null || uniqueId <= 0 || pos == null) {
            return 0L;
        }
        if ((category == VirtualCategory.TRAP || category == VirtualCategory.PRIVATE_EFFECT) && ownerObjGuid <= 0) {
            return 0L;
        }

        int scopedGroup = specialGroup;
        VirtualKey key = new VirtualKey(category, ownerObjGuid, uniqueId, scopedGroup);
        long objGuid = virtualKeyToObjGuid.computeIfAbsent(key, k -> virtualObjGuidSeq.getAndDecrement());

        // 获取旧的 VirtualSightObject（替代从 virtualObjGuidToModel 获取旧 Model）
        VirtualSightObject prev = (VirtualSightObject) sightRegistryCenter.getObject(objGuid);
        VirtualSightObject sightObject = new VirtualSightObject(
                objGuid,
                VirtualSightObject.Category.valueOf(category.name()),
                ownerObjGuid,
                typeId,
                uniqueId,
                pos,
                specialGroup);
        sightRegistryCenter.registerObject(sightObject);

        // 对齐 C++ AddSightObject：新对象加入时尽量让 owner 能立即定向发送（不等下一次 tick）。
        if (prev == null) {
            seedVirtualVisibility(sightObject);
        }

        return objGuid;

    }


    private void seedVirtualVisibility(VirtualSightObject sightObject) {
        if (sightObject == null || sightObject.getSightGuid() <= 0) {
            return;
        }

        // LEVEL_OBJECT：
        // - 全局对象：对所有 watcher 恒可见
        // - SPECIAL 分组对象：仅对匹配专用 sight 的 watcher 可见
        if (sightObject.getCategory() == VirtualSightObject.Category.LEVEL_OBJECT) {
            var playerToHero = session.getPlayerRegistry() != null ? session.getPlayerRegistry().getPlayerToHeroObjGuidMap() : null;
            if (playerToHero != null && !playerToHero.isEmpty()) {
                for (Long wg : playerToHero.keySet()) {
                    long watcherGuid = (wg != null) ? wg : 0L;
                    if (!isWatcherEligibleForAoi(watcherGuid)) {
                        continue;
                    }
                    if (sightObject.getSpecialGroup() > 0) {
                        CssSight wk = watcherSightOverrides.get(watcherGuid);
                        if (wk == null || wk.getSpecialGroup() != sightObject.getSpecialGroup()) {
                            continue;
                        }
                    }

                    Set<Long> visible = playerVisibleObjGuids.computeIfAbsent(watcherGuid, k -> new HashSet<>());
                    if (addVisibleObjectForWatcher(watcherGuid, sightObject.getSightGuid(), visible)) {
                    }

                }
            }
            return;
        }


        // owner-only：把对象先 seed 到 owner 的 visible 集合里。
        if (sightObject.getCategory() == VirtualSightObject.Category.TRAP || sightObject.getCategory() == VirtualSightObject.Category.PRIVATE_EFFECT) {
            Long playerGuid = session.resolvePlayerGuidByHeroObjGuid(sightObject.getOwnerObjGuid());
            if (playerGuid != null && isWatcherEligibleForAoi(playerGuid)) {
                Set<Long> visible = playerVisibleObjGuids.computeIfAbsent(playerGuid, k -> new HashSet<>());
                addVisibleObjectForWatcher(playerGuid, sightObject.getSightGuid(), visible);
            }
        }
    }


    private boolean unregisterVirtualModel(VirtualCategory category, long ownerObjGuid, int uniqueId, int scopedSightGroup) {
        if (category == null || uniqueId <= 0) {
            return false;
        }

        VirtualKey key = new VirtualKey(category, ownerObjGuid, uniqueId, scopedSightGroup);
        Long objGuid = virtualKeyToObjGuid.remove(key);

        if (objGuid == null) {
            return false;
        }

        // 直接使用 sightRegistryCenter 管理对象生命周期
        sightRegistryCenter.unregisterObject(objGuid);

        // 清理所有 watcher 的可见集合（对齐 Range 的清理方式，但不发协议）。
        for (var e : playerVisibleObjGuids.entrySet()) {
            long watcherGuid = e.getKey();
            Set<Long> visible = e.getValue();
            if (watcherGuid <= 0 || visible == null) {
                continue;
            }
            if (removeVisibleObjectForWatcher(watcherGuid, objGuid, visible)) {
            }

        }

        return true;
    }

    private void sendDisappear(long playerGuid, List<Long> objGuids, ConcurrentHashMap<Long, GameUnit> units) {
        if (objGuids == null || objGuids.isEmpty()) {
            return;
        }

        ArrayList<GameUnit> resolvedUnits = new ArrayList<>();
        for (Long id : objGuids) {
            long objGuid = id != null ? id : 0L;
            if (objGuid <= 0) {
                continue;
            }

            ISSightObject sightObject = sightRegistryCenter.getObject(objGuid);
            if (sightObject == null) {
                continue;
            }

            GameUnit unit = resolveRegisteredUnitForDispatch(sightObject, objGuid, units);
            if (unit != null) {
                resolvedUnits.add(unit);
                continue;
            }

            sightObject.onDisappearInSight(playerGuid, sightContext);
        }

        if (!resolvedUnits.isEmpty()) {
            sightNotifyService.sendUnitsDisappear(playerGuid, resolvedUnits, resolveSightNowMillis(lastTickNowMillis));
        }
    }

    private void sendAppear(long playerGuid, List<Long> objGuids, ConcurrentHashMap<Long, GameUnit> units) {
        sendAppear(playerGuid, objGuids, units, /*includeSummonLifeSnapshot=*/true);
    }

    private void sendAppear(long playerGuid,
                            List<Long> objGuids,
                            ConcurrentHashMap<Long, GameUnit> units,
                            boolean includeSummonLifeSnapshot) {
        if (objGuids == null || objGuids.isEmpty()) {
            return;
        }

        ArrayList<GameUnit> resolvedUnits = new ArrayList<>();
        for (Long id : objGuids) {
            long objGuid = id != null ? id : 0L;
            if (objGuid <= 0) {
                continue;
            }

            ISSightObject sightObject = sightRegistryCenter.getObject(objGuid);
            if (sightObject == null) {
                continue;
            }

            GameUnit unit = resolveRegisteredUnitForDispatch(sightObject, objGuid, units);
            if (unit != null) {
                resolvedUnits.add(unit);
                continue;
            }

            sightObject.onAppearInSight(playerGuid, sightContext);
        }

        if (!resolvedUnits.isEmpty()) {
            sightNotifyService.sendUnitsAppear(playerGuid,
                    resolvedUnits,
                    resolveSightNowMillis(lastTickNowMillis),
                    includeSummonLifeSnapshot);
        }
    }

    /**
     * 销毁视野系统，清理所有资源。
     * 对齐 C++ CSSBattle 销毁时调用 RemoveISSUserToSight 清理所有玩家视野注册。
     */
    public void destroy() {
        // 清理所有 player 的视野注册
        for (Long playerGuid : new HashSet<>(watcherSightOverrides.keySet())) {
            CssSight sight = watcherSightOverrides.get(playerGuid);
            if (sight != null) {
                GameObjectCamp camp = sight.getCamp();
                if (camp != null) {
                    removeUserFromSight(playerGuid, camp);
                }
            }
        }

        // 清理主要数据结构
        playerVisibleObjGuids.clear();
        campToSight.clear();
        unitToSight.clear();
        specialGroupToSight.clear();
        watcherSightOverrides.clear();
        disconnectedWatchers.clear();

        // 清理虚拟对象注册表
        rangeKeyToObjGuid.clear();
        linkKeyToObjGuid.clear();
        virtualKeyToObjGuid.clear();
        buffIdToChildObjGuid.clear();
        buffChildObjects.clear();
        passiveUniqueIdToChildObjGuid.clear();
        passiveChildObjects.clear();

        // 清理 CssSightMgr
        cssSightMgr.cleanup();

        // 重置序列号
        rangeObjGuidSeq.set(Long.MAX_VALUE);
        linkObjGuidSeq.set(Long.MAX_VALUE - 500_000_000L);
        virtualObjGuidSeq.set(Long.MAX_VALUE - 1_000_000_000L);
        buffChildObjGuidSeq.set(Long.MAX_VALUE - 1_500_000_000L);
        passiveChildObjGuidSeq.set(Long.MAX_VALUE - 2_000_000_000L);

        // 重置时间戳
        lastSightSyncMillis = 0;
        lastSightFullUpdateMillis = 0;
        lastTickNowMillis = 0;
    }

}

