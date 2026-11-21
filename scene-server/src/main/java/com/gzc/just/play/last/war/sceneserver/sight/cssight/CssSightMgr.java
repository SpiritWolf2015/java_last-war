package com.gzc.just.play.last.war.sceneserver.sight.cssight;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.sight.api.ISSightLight;
import com.gzc.just.play.last.war.sceneserver.sight.api.ISSightObject;
import com.gzc.just.play.last.war.sceneserver.sight.api.SightContext;
import com.gzc.just.play.last.war.sceneserver.sight.registry.SightObjectRegistry;

/**
 * Java 版的 CSSightMgr（对齐 C++ SceneServer/SSBattleMgr/SSightMgr.* 的结构）。
 *
 * 目标：
 * - 维护多 Sight（预留最多 3 个 sight 的对象归属）
 * - 维护 watcher 的"当前可见集合"并做差分（Appear/Disappear）
 * - 维护 parent-child（ChildSightObject）关系（后续步骤补齐联动）
 * - 维护敏感对象分层更新（后续步骤补齐调度策略）
 *
 * 当前阶段（Step1）只提供可运行骨架：
 * - 默认 sight 的距离判定 diff
 * - 反向索引：objGuid -> watchers（用于后续 AOI 定向发送）
 */
public final class CssSightMgr implements InBattleService {

    public static final int MAX_SIGHTS_PER_OBJECT = 3;

    public interface WatcherSource {
        Collection<Long> getWatcherGuids();

        /** watcher 的"观察实体"（通常是玩家英雄 objGuid）。 */
        long getObserverObjGuid(long watcherGuid);

        /** watcher 的视野半径。 */
        double getSightRange(long watcherGuid);

        /** 是否为 OB/上帝视角（全图可见）。 */
        boolean isObWatcher(long watcherGuid);

        /**
         * watcher 所在 sight（默认阶段统一返回 defaultSight）。
         * 对齐 C++：调用者直接持有 {@code CSSight*} 指针。
         */
        default CssSight getSight(long watcherGuid) {
            return null;
        }

        /**
         * 复用外部的"可见集合"存储（例如 BattleSession 原有的 playerVisibleObjGuids），用于兼容/平滑迁移。
         *
         * @param seedAllObjects 若需要全量 seed（见 {@link #shouldSeedAllVisible(long)}），则传入全量对象快照；否则为 null。
         */
        default Set<Long> getOrCreateVisibleSet(long watcherGuid, Collection<Long> seedAllObjects) {
            return null;
        }

        /** 是否需要将可见集合初始化为"全量已出现"（用于兼容启动阶段先全量 GOAppear 再 Disappear 的链路）。 */
        default boolean shouldSeedAllVisible(long watcherGuid) {
            return true;
        }
    }

    public interface ObjectSource {
        Collection<Long> getObjectGuids();

        double getX(long objGuid);

        double getZ(long objGuid);

        boolean isVisible(long objGuid);

        /**
         * 隐身/不可见（按 watcher 判定）：即使在距离内也不进入视野。
         * <p>
         * 对齐语义：典型用法是"对敌方隐身"，因此需要 watcherGuid 参与判断。
         */
        boolean isInvisible(long watcherGuid, long objGuid);

        /**
         * 对齐 C++ owner/sight：对象若"属于该 sight 容器"，则强制可见（不受距离/隐身影响）。
         * <p>
         * 常见用法：阵营 sight（同阵营对象恒可见）、特殊观战/关卡 sight 等。
         */
        default boolean isInSightContainer(CssSight sight, long objGuid) {
            return false;
        }

        /**
         * 对齐 C++ `ISSightLight`：给定 light（通常是英雄/单位）返回其视野半径。
         * <p>
         * 用于实现"多 light 并集"的视野判定：敌方对象只要进入任意一个 light 的范围就应被看到。
         */
        default double getLightRange(long lightObjGuid) {
            return 0.0;
        }

        /**
         * 对齐 C++ `CSSight::m_sightLightSet`：某个 sight 的"额外 light"。
         * <p>
         * 典型用法：Range/场域效果自身提供视野（C++ `AddSightLight(effect, effect, camp)`），
         * 这些 light 不一定是 watcher 的 observer（英雄）。
         */
        default Collection<Long> getExtraLights(CssSight sight) {
            return Collections.emptyList();
        }

        /**
         * 对齐 C++ owner/sight 规则：即使不在距离内，也应当强制可见（按 watcher 维度）。
         * <p>
         * 说明：这是 {@link #isInSightContainer(CssSight, long)} 的 watcher 版本，便于平滑迁移。
         */
        default boolean isAlwaysVisibleToWatcher(long watcherGuid, long objGuid) {
            return false;
        }

        /** 是否敏感对象（对齐 C++ ESSSightObjectType_Sensitive）。 */
        boolean isSensitive(long objGuid);

    }

    public interface EventSink {
        void onAppear(long watcherGuid, List<Long> objGuids);

        void onDisappear(long watcherGuid, List<Long> objGuids);
    }

    /** 对齐 C++ m_SightVec：所有 CssSight 实例（对齐 C++ CSSight* 指针） */
    private final List<CssSight> sightList = new ArrayList<>();

    /** 默认 sight（当 WatcherSource.getSight() 返回 null 时使用） */
    private final CssSight defaultSight = new CssSight();

    /** 获取所有 CssSight 实例（供外部遍历） */
    public List<CssSight> getSightList() {
        return sightList;
    }

    /** 快速查找：watcherGuid -> CssSight（用于 addWatcherAndCheck 等） */
    private final Map<Long, CssSight> watcherToSightMap = new HashMap<>();

    /** 反向索引：object -> watchers（聚合所有已建立的 sight 可见关系）。 */
    private final Map<Long, Set<Long>> objectToWatchers = new HashMap<>();

    /**
     * 对齐 C++ {@code SSightObjectInfo::sightArray}：
     * object -> 当前正在追踪该对象的 CssSight 集合（最多 {@link #MAX_SIGHTS_PER_OBJECT} 个）。
     */
    private final Map<Long, Set<CssSight>> objectToSights = new HashMap<>();

    /** 对齐 C++ `ISSightObject` 注册表：用于根据 objGuid 获取 `ISSightObject` 实例。 */
    private SightObjectRegistry sightObjectRegistry;

    /** parentObjGuid -> childObjGuid 集合（对齐 C++ SSightMgr::childSet）。 */
    private final Map<Long, Set<Long>> parentToChildren = new HashMap<>();

    /** childObjGuid -> parentObjGuid（便于解绑/清理）。 */
    private final Map<Long, Long> childToParent = new HashMap<>();

    public CssSightMgr() {
    }

    public void setSightObjectRegistry(SightObjectRegistry sightObjectRegistry) {
        this.sightObjectRegistry = sightObjectRegistry;
    }

    /**
     * 清理所有资源，重置为初始状态。
     * 对齐 C++ CSSightMgr 销毁时的清理逻辑。
     */
    public void cleanup() {
        sightList.clear();
        watcherToSightMap.clear();
        objectToWatchers.clear();
        objectToSights.clear();
        parentToChildren.clear();
        childToParent.clear();
        sightObjectRegistry = null;
        // 重新初始化 defaultSight
        defaultSight.clear();
    }

    /**
     * 对齐 C++ `CSSightMgr::AddSightLight()`：为指定 sight 添加光源。
     *
     * @param sight 视野容器对象（对齐 C++ CSSight* 指针）
     * @param light 光源对象（实现 `ISSightLight` 接口）
     */
    public void addSightLight(CssSight sight, ISSightLight light) {
        if (sight == null || light == null) {
            return;
        }
        sight.addSightLight(light);
    }

    /**
     * 对齐 C++ `CSSightMgr::RemoveSightLight()`：从指定 sight 移除光源。
     *
     * @param sight 视野容器对象（对齐 C++ CSSight* 指针）
     * @param light 光源对象（实现 `ISSightLight` 接口）
     */
    public void removeSightLight(CssSight sight, ISSightLight light) {
        if (sight == null || light == null) {
            return;
        }
        sight.removeSightLight(light);
    }

    /**
     * 对齐 C++ {@code CSSightMgr::RemoveSight(CSSight*)}：
     * 从管理器中移除指定视野。
     *
     * @param sight 要移除的视野（对齐 C++ {@code CSSight*} 指针）
     */
    public void removeSight(CssSight sight) {
        if (sight == null) {
            return;
        }
        // 从 sightList 中移除视野（sightList 会在下次 tick 时重建，此处用于立即清理）
        sightList.remove(sight);
    }

    // ==================== ChildSightObject（父子可见性联动） ====================

    /**
     * 绑定 child 到 parent：child 将跟随 parent 的可见性变化一起 Appear/Disappear。
     */
    public void bindChild(long parentObjGuid, long childObjGuid) {
        if (parentObjGuid <= 0 || childObjGuid <= 0) {
            return;
        }
        if (parentObjGuid == childObjGuid) {
            return;
        }

        // child 只能绑定一个 parent（对齐 C++ 的 childSet 语义，避免重复挂载）。
        Long oldParent = childToParent.put(childObjGuid, parentObjGuid);
        if (oldParent != null && oldParent > 0 && oldParent != parentObjGuid) {
            Set<Long> oldSet = parentToChildren.get(oldParent);
            if (oldSet != null) {
                oldSet.remove(childObjGuid);
                if (oldSet.isEmpty()) {
                    parentToChildren.remove(oldParent);
                }
            }
        }

        var childSet = parentToChildren.get(parentObjGuid);
        if (childSet == null) {
            childSet = new HashSet<>();
            parentToChildren.put(parentObjGuid, childSet);
        }
        childSet.add(childObjGuid);
    }

    public void unbindChild(long childObjGuid) {
        if (childObjGuid <= 0) {
            return;
        }
        Long parent = childToParent.remove(childObjGuid);
        if (parent == null || parent <= 0) {
            return;
        }
        Set<Long> set = parentToChildren.get(parent);
        if (set != null) {
            set.remove(childObjGuid);
            if (set.isEmpty()) {
                parentToChildren.remove(parent);
            }
        }
    }

    /**
     * 查询 child 当前绑定的 parent（若无则返回 null）。
     */
    public Long getParentForChild(long childObjGuid) {
        if (childObjGuid <= 0) {
            return null;
        }
        Long p = childToParent.get(childObjGuid);
        return (p != null && p > 0) ? p : null;
    }

    public Set<Long> getChildrenSnapshot(long parentObjGuid) {
        Set<Long> s = parentToChildren.get(parentObjGuid);
        if (s == null || s.isEmpty()) {
            return Collections.emptySet();
        }
        return new HashSet<>(s);
    }

    public Map<Long, Set<Long>> getObjectToWatchersView() {
        return Collections.unmodifiableMap(objectToWatchers);
    }

    /**
     * 获取"当前能看见该对象"的 watcher 集合快照。
     */
    public Set<Long> getWatchersForObject(long objGuid) {
        Set<Long> s = objectToWatchers.get(objGuid);
        if (s == null || s.isEmpty()) {
            return Collections.emptySet();
        }
        return new HashSet<>(s);
    }

    /**
     * 主动移除一个 watcher 的全部视野状态（用于断线重连后强制重建 AOI）。
     */
    public void removeWatcher(long watcherGuid) {
        if (watcherGuid <= 0) {
            return;
        }
        // 优先使用 watcherToSightMap 查找 watcher 所在的 sight
        CssSight knownSight = watcherToSightMap.get(watcherGuid);
        if (knownSight != null) {
            removeWatcherFromSight(watcherGuid, knownSight);
            watcherToSightMap.remove(watcherGuid);
        }

        // 兜底：遍历 sightList（由 tick 维护）确保所有实例都被清理
        if (!sightList.isEmpty()) {
            for (CssSight sight : sightList) {
                if (sight == null || sight.getWatchers().isEmpty()) {
                    continue;
                }
                removeWatcherFromSight(watcherGuid, sight);
            }
        }
    }

    private void removeWatcherFromSight(long watcherGuid, CssSight sight) {
        Set<Long> removed = sight.getWatchers().remove(watcherGuid);
        if (removed == null || removed.isEmpty()) {
            return;
        }
        for (Long obj : removed) {
            if (obj != null && obj > 0) {
                removeWatcherFromObjIndex(obj, watcherGuid);
            }
        }
    }

    /**
     * 执行一次视野 diff。

     *
     * @param nowMillis   当前时间戳
     * @param fullUpdate  true=全量 diff；false=仅更新敏感对象（insensitive 的 diff 延迟到下一次 fullUpdate）
     * @param ctx         视野上下文（对齐 C++ `CSSight::IsInSight` 需要的上下文）
     */
    public void tick(long nowMillis, boolean fullUpdate, WatcherSource watcherSource, ObjectSource objectSource,
        EventSink sink, SightContext ctx) {
        if (watcherSource == null || objectSource == null || sink == null) {
            return;
        }

        Collection<Long> watchers = watcherSource.getWatcherGuids();
        if (watchers == null || watchers.isEmpty()) {
            return;
        }

        Collection<Long> objectsAll = objectSource.getObjectGuids();
        if (objectsAll == null || objectsAll.isEmpty()) {
            return;
        }

        // 1) 按 CssSight 组织 watcher（对齐 C++ CSSight* 指针）
        Map<CssSight, List<Long>> sightToWatchers = new LinkedHashMap<>();
        for (Long wg : watchers) {
            if (wg == null || wg <= 0) {
                continue;
            }
            CssSight sight = watcherSource.getSight(wg);
            if (sight == null) {
                sight = defaultSight;
            }
            var sightWatchers = sightToWatchers.get(sight);
            if (sightWatchers == null) {
                sightWatchers = new ArrayList<>();
                sightToWatchers.put(sight, sightWatchers);
            }
            sightWatchers.add(wg);
        }

        // 同步 sightList（供 removeWatcher / getSightList 使用）
        sightList.clear();
        sightList.addAll(sightToWatchers.keySet());

        // 2) 对每个 sight 做 diff
        for (var e : sightToWatchers.entrySet()) {
            CssSight sight = e.getKey();
            List<Long> ws = e.getValue();
            if (ws == null || ws.isEmpty()) {
                continue;
            }

            doSightDiff(nowMillis, fullUpdate, sight, ws, watcherSource, objectSource, objectsAll, sink, ctx);
        }
    }

    private void doSightDiff(long nowMillis,
        boolean fullUpdate,
        CssSight sight,
        List<Long> watcherGuids,
        WatcherSource watcherSource,
        ObjectSource objectSource,
        Collection<Long> objectsAll,
        EventSink sink,
        SightContext ctx) {

        // 简化：每 tick 用 watcherGuids 作为"当前存在 watcher 集合"，清理离开的 watcher。
        // battle 线程内调用，不考虑并发。
        if (!sight.getWatchers().isEmpty()) {
            java.util.ArrayList<Long> toRemoveWatchers = new java.util.ArrayList<>();
            for (Long existing : sight.getWatchers().keySet()) {
                if (existing != null && !watcherGuids.contains(existing)) {
                    toRemoveWatchers.add(existing);
                }
            }
            for (Long wg : toRemoveWatchers) {
                Set<Long> removed = sight.getWatchers().remove(wg);
                if (removed != null && !removed.isEmpty()) {
                    for (Long obj : removed) {
                        if (obj != null && obj > 0) {
                            removeWatcherFromObjIndex(obj, wg);
                        }
                    }
                }
            }
        }

        // 构造 obj 列表：全量 or 仅敏感
        List<Long> iterObjects;
        if (fullUpdate) {
            iterObjects = new ArrayList<>(objectsAll);
        } else {
            iterObjects = new ArrayList<>();
            for (Long id : objectsAll) {
                if (id != null && id > 0 && objectSource.isSensitive(id)) {
                    iterObjects.add(id);
                }
            }
        }

        for (Long wgBoxed : watcherGuids) {
            if (wgBoxed == null || wgBoxed <= 0) {
                continue;
            }
            long watcherGuid = wgBoxed;

            // 无条件维护 watcher -> sight 映射（供 removeWatcher 使用）
            watcherToSightMap.put(watcherGuid, sight);

            Set<Long> st = sight.getWatchers().get(watcherGuid);
            boolean newWatcher = false;
            if (st == null) {
                newWatcher = true;

                Collection<Long> seedAll = watcherSource.shouldSeedAllVisible(watcherGuid) ? objectsAll : null;
                Set<Long> external = watcherSource.getOrCreateVisibleSet(watcherGuid, seedAll);
                if (external == null) {
                    external = new HashSet<>();
                }
                st = external;
                sight.getWatchers().put(watcherGuid, st);
                watcherToSightMap.put(watcherGuid, sight);

                // 反向索引初始化：把当前 visible 集合挂上，并统一走 sight 槽位约束。
                if (!st.isEmpty()) {
                    for (Long id : new ArrayList<>(st)) {
                        if (id == null || id <= 0) {
                            st.remove(id);
                            continue;
                        }
                        if (!onExternalVisibilityAdded(watcherGuid, id, sight)) {
                            st.remove(id);
                        }
                    }
                } else if (seedAll != null) {
                    // 若外部未提供 seed，则在 mgr 内部做全量 seed。
                    for (Long id : seedAll) {
                        if (id == null || id <= 0) {
                            continue;
                        }
                        trackVisibleObject(sight, st, watcherGuid, id);
                    }
                }
            }

            boolean ob = watcherSource.isObWatcher(watcherGuid) || sight.getSightType() == SightType.OB;

            long observerObjGuid = watcherSource.getObserverObjGuid(watcherGuid);
            if (observerObjGuid <= 0 && !ob) {
                // 非 OB watcher 必须有 observer（通常是玩家英雄）。
                continue;
            }

            // CAMP sight：对齐 C++ CSSight 的"多 light 并集"语义（同一阵营内多个英雄共同提供视野）。
            final boolean isCampSight = sight.isCampSight();
            java.util.List<Long> campLights = null;
            if (isCampSight) {
                java.util.LinkedHashSet<Long> tmp = new java.util.LinkedHashSet<>();
                for (Long w2 : watcherGuids) {
                    if (w2 == null || w2 <= 0) {
                        continue;
                    }
                    long o2 = watcherSource.getObserverObjGuid(w2);
                    if (o2 > 0) {
                        tmp.add(o2);
                    }
                }

                Collection<Long> extra = objectSource.getExtraLights(sight);
                if (extra != null && !extra.isEmpty()) {
                    tmp.addAll(extra);
                }

                campLights = new java.util.ArrayList<>(tmp);
            }

            double ox = 0.0;
            double oz = 0.0;
            double range = 0.0;
            double r2 = 0.0;

            if (observerObjGuid > 0) {
                // observer 永远可见（对齐 Java 旧逻辑）
                trackVisibleObject(sight, st, watcherGuid, observerObjGuid);

                ox = objectSource.getX(observerObjGuid);
                oz = objectSource.getZ(observerObjGuid);
                range = watcherSource.getSightRange(watcherGuid);
                r2 = range * range;
            }

            // 预清理：ChildSightObject 不允许"父不可见、子仍可见"的孤儿状态。
            // 这通常来自：外部强行 add 可见集合、或历史逻辑遗留。
            if (!st.isEmpty() && !childToParent.isEmpty()) {
                java.util.ArrayList<Long> orphans = null;
                for (Long vid : new java.util.ArrayList<>(st)) {
                    if (vid == null || vid <= 0) {
                        continue;
                    }
                    Long parent = childToParent.get(vid);
                    if (parent != null && parent > 0 && !st.contains(parent)) {
                        if (orphans == null) {
                            orphans = new java.util.ArrayList<>();
                        }
                        orphans.add(vid);
                    }
                }
                if (orphans != null && !orphans.isEmpty()) {
                    ArrayList<Long> actualOrphans = new ArrayList<>();
                    for (Long c : orphans) {
                        if (c != null && untrackVisibleObject(sight, st, watcherGuid, c)) {
                            actualOrphans.add(c);
                        }
                    }
                    if (!actualOrphans.isEmpty()) {
                        sink.onDisappear(watcherGuid, actualOrphans);
                    }
                }
            }

            // 针对 iterObjects 做 diff（全量 or 敏感）
            // 对齐 C++ AddWatcherAndCheck：新 watcher 第一次进入时必须做一次"全量检查"，不受敏感对象节流影响。
            List<Long> iterObjectsForWatcher = newWatcher ? new ArrayList<>(objectsAll) : iterObjects;

            ArrayList<Long> toRemove = new ArrayList<>();
            ArrayList<Long> toAdd = new ArrayList<>();

            for (Long idBoxed : iterObjectsForWatcher) {

                if (idBoxed == null || idBoxed <= 0) {
                    continue;
                }
                long objGuid = idBoxed;

                // ChildSightObject：子对象不独立做可见性判定（对齐 C++ AddChildSightObject 语义）。
                if (childToParent.containsKey(objGuid)) {
                    continue;
                }

                // observer 自己跳过（已强制可见）
                if (objGuid == observerObjGuid) {
                    continue;
                }

                boolean shouldBeVisible;
                if (!objectSource.isVisible(objGuid)) {
                    shouldBeVisible = false;
                } else if (ob) {
                    // OB/上帝视角：默认全图可见（包括隐身目标，便于观战/调试）。
                    shouldBeVisible = true;
                } else if (objectSource.isInSightContainer(sight, objGuid)
                    || objectSource.isAlwaysVisibleToWatcher(watcherGuid, objGuid)) {
                    // 对齐 C++ owner/sight：同 sight 的对象强制可见（不受距离/隐身影响）。
                    shouldBeVisible = true;
                } else if (objectSource.isInvisible(watcherGuid, objGuid)) {
                    shouldBeVisible = false;
                } else {
                    if (isCampSight && campLights != null && !campLights.isEmpty()) {
                        boolean ok = false;
                        double objX = objectSource.getX(objGuid);
                        double objZ = objectSource.getZ(objGuid);
                        for (Long light : campLights) {
                            if (light == null || light <= 0) {
                                continue;
                            }
                            double lr = objectSource.getLightRange(light);
                            if (lr <= 0) {
                                continue;
                            }
                            double lx = objectSource.getX(light);
                            double lz = objectSource.getZ(light);
                            double dx = objX - lx;
                            double dz = objZ - lz;
                            if ((dx * dx + dz * dz) <= (lr * lr)) {
                                ok = true;
                                break;
                            }
                        }
                        shouldBeVisible = ok;
                    } else {
                        // 对齐 C++ CSSight::IsInSight()：使用 ISSightLight.isInSight() 判定
                        ISSightObject pObject =
                            sightObjectRegistry != null ? sightObjectRegistry.getObject(objGuid) : null;
                        if (pObject != null && !sight.getLightSet().isEmpty()) {
                            shouldBeVisible = sight.isInSight(ctx, pObject);
                        } else {
                            // fallback 到原有坐标计算（保证兼容性）
                            double dx = objectSource.getX(objGuid) - ox;
                            double dz = objectSource.getZ(objGuid) - oz;
                            shouldBeVisible = (dx * dx + dz * dz) <= r2;
                        }
                    }
                }

                boolean currentlyVisible = st.contains(objGuid);
                if (shouldBeVisible && !currentlyVisible) {
                    toAdd.add(objGuid);
                } else if (!shouldBeVisible && currentlyVisible) {
                    toRemove.add(objGuid);
                }
            }

            if (!toRemove.isEmpty()) {
                java.util.List<Long> expanded = expandDisappearWithChildren(st, toRemove);
                ArrayList<Long> actualRemoved = new ArrayList<>();
                for (Long id : expanded) {
                    if (id != null && untrackVisibleObject(sight, st, watcherGuid, id)) {
                        actualRemoved.add(id);
                    }
                }
                if (!actualRemoved.isEmpty()) {
                    sink.onDisappear(watcherGuid, actualRemoved);
                }
            }

            if (!toAdd.isEmpty()) {
                java.util.List<Long> expanded = expandAppearWithChildren(st, toAdd);
                ArrayList<Long> actualAdded = new ArrayList<>();
                for (Long id : expanded) {
                    if (id != null && trackVisibleObject(sight, st, watcherGuid, id)) {
                        actualAdded.add(id);
                    }
                }
                if (!actualAdded.isEmpty()) {
                    sink.onAppear(watcherGuid, actualAdded);
                }
            }
        }
    }

    private java.util.List<Long> expandAppearWithChildren(Set<Long> visible, java.util.List<Long> baseToAdd) {
        if (baseToAdd == null || baseToAdd.isEmpty()) {
            return java.util.Collections.emptyList();
        }
        java.util.LinkedHashSet<Long> out = new java.util.LinkedHashSet<>(baseToAdd);
        java.util.ArrayDeque<Long> q = new java.util.ArrayDeque<>(baseToAdd);
        while (!q.isEmpty()) {
            Long parent = q.poll();
            if (parent == null || parent <= 0) {
                continue;
            }
            Set<Long> children = parentToChildren.get(parent);
            if (children == null || children.isEmpty()) {
                continue;
            }
            for (Long child : children) {
                if (child == null || child <= 0) {
                    continue;
                }
                // child 若已可见则无需重复 appear。
                if (visible.contains(child)) {
                    continue;
                }
                if (out.add(child)) {
                    q.add(child);
                }
            }
        }
        return new java.util.ArrayList<>(out);
    }

    private java.util.List<Long> expandDisappearWithChildren(Set<Long> visible, java.util.List<Long> baseToRemove) {
        if (baseToRemove == null || baseToRemove.isEmpty()) {
            return java.util.Collections.emptyList();
        }

        java.util.LinkedHashSet<Long> out = new java.util.LinkedHashSet<>();

        // 先 child 后 parent（对齐 C++ RemoveSightObject / CheckObjectInSight 的触发顺序）。
        for (Long parent : baseToRemove) {
            if (parent == null || parent <= 0) {
                continue;
            }
            collectVisibleChildrenRecursively(visible, parent, out);
        }
        for (Long parent : baseToRemove) {
            if (parent != null && parent > 0) {
                out.add(parent);
            }
        }
        return new java.util.ArrayList<>(out);
    }

    private void collectVisibleChildrenRecursively(Set<Long> visible, long parent, java.util.LinkedHashSet<Long> out) {
        java.util.ArrayDeque<Long> q = new java.util.ArrayDeque<>();
        q.add(parent);
        while (!q.isEmpty()) {
            Long p = q.poll();
            if (p == null || p <= 0) {
                continue;
            }
            Set<Long> children = parentToChildren.get(p);
            if (children == null || children.isEmpty()) {
                continue;
            }
            for (Long child : children) {
                if (child == null || child <= 0) {
                    continue;
                }
                if (!visible.contains(child)) {
                    continue;
                }
                if (out.add(child)) {
                    q.add(child);
                }
            }
        }
    }

    /**
     * 对齐 C++ {@code SSightObjectInfo::sightArray}：返回对象当前所属的所有 CssSight 实例。
     */
    public Set<CssSight> getTrackedSightsForObject(long objGuid) {
        Set<CssSight> result = objectToSights.get(objGuid);
        if (result == null || result.isEmpty()) {
            return Collections.emptySet();
        }
        return new HashSet<>(result);
    }

    /**
     * 将 objGuid 加入 watcher 在指定 sight 中的可见集合，并维护 objectToSights 映射。
     * 强制执行 {@link #MAX_SIGHTS_PER_OBJECT} 限制。
     *
     * @param sight       当前所在的 CssSight（必须为非 null）
     * @param visible     watcher 的可见集合（即 sight.getWatchers().get(watcherGuid)）
     * @param watcherGuid 观察者 GUID
     * @param objGuid     对象 GUID
     * @return 如果成功加入可见集合则返回 true；若达到 max 限制被拒绝则返回 false
     */
    private boolean trackVisibleObject(CssSight sight, Set<Long> visible, long watcherGuid, long objGuid) {
        if (sight == null || visible == null || watcherGuid <= 0 || objGuid <= 0) {
            return false;
        }
        if (!visible.add(objGuid)) {
            // 已在可见集合中，无需重复添加，但需确保 objectToSights 中有记录
            var sights = objectToSights.get(objGuid);
            if (sights == null) {
                sights = new HashSet<>();
                objectToSights.put(objGuid, sights);
            }
            sights.add(sight);
            return false;
        }

        // 检查 MAX_SIGHTS_PER_OBJECT 限制
        Set<CssSight> sighted = objectToSights.get(objGuid);
        if (sighted == null) {
            sighted = new HashSet<>();
            objectToSights.put(objGuid, sighted);
        }
        if (!sighted.contains(sight)) {
            // 该对象尚未在这个 sight 中，检查是否达到上限
            if (sighted.size() >= MAX_SIGHTS_PER_OBJECT) {
                visible.remove(objGuid);
                return false;
            }
            sighted.add(sight);
        }

        if (!onExternalVisibilityAdded(watcherGuid, objGuid, sight)) {
            visible.remove(objGuid);
            // 如果这是该 sight 中最后一个引用，清理 objectToSights
            removeSightFromObject(objGuid, sight);
            return false;
        }
        return true;
    }

    /**
     * 将 objGuid 从 watcher 在指定 sight 中的可见集合移除，并维护 objectToSights 映射。
     */
    private boolean untrackVisibleObject(CssSight sight, Set<Long> visible, long watcherGuid, long objGuid) {
        if (sight == null || visible == null || watcherGuid <= 0 || objGuid <= 0) {
            return false;
        }
        if (!visible.remove(objGuid)) {
            return false;
        }
        onExternalVisibilityRemoved(watcherGuid, objGuid, sight);
        removeSightFromObject(objGuid, sight);
        return true;
    }

    /** 从 objectToSights 中移除 sight 引用，若为空则清理整个条目。 */
    private void removeSightFromObject(long objGuid, CssSight sight) {
        Set<CssSight> sighted = objectToSights.get(objGuid);
        if (sighted != null) {
            sighted.remove(sight);
            if (sighted.isEmpty()) {
                objectToSights.remove(objGuid);
            }
        }
    }

    private void addWatcherToObjIndex(long objGuid, long watcherGuid) {
        var objWatchers = objectToWatchers.get(objGuid);
        if (objWatchers == null) {
            objWatchers = new HashSet<>();
            objectToWatchers.put(objGuid, objWatchers);
        }
        objWatchers.add(watcherGuid);
    }

    /**
     * 供外部做"即时 appear/disappear"时同步反向索引（例如召唤物出生立即向可见玩家定向发送）。
     *
     * 注意：该方法只更新反向索引；可见集合的真实存储由 {@link WatcherSource#getOrCreateVisibleSet(long, Collection)} 决定。
     */
    public boolean onExternalVisibilityAdded(long watcherGuid, long objGuid, CssSight sight) {
        if (watcherGuid <= 0 || objGuid <= 0) {
            return false;
        }

        // 强制执行 MAX_SIGHTS_PER_OBJECT 限制
        if (sight != null) {
            Set<CssSight> sighted = objectToSights.get(objGuid);
            if (sighted == null) {
                sighted = new HashSet<>();
                objectToSights.put(objGuid, sighted);
            }
            if (!sighted.contains(sight)) {
                if (sighted.size() >= MAX_SIGHTS_PER_OBJECT) {
                    // 诊断日志
                    System.err.println("[CssSightMgr] REJECTED: objGuid=" + objGuid +
                        ", sight.hash=" + System.identityHashCode(sight) +
                        ", sighted.size()=" + sighted.size() + " (max=" + MAX_SIGHTS_PER_OBJECT + ")");
                    return false; // 达到上限，拒绝加入
                }
                sighted.add(sight);
            }
        }

        addWatcherToObjIndex(objGuid, watcherGuid);
        return true;
    }

    /**
     * 供外部做"即时 disappear/移除"时同步反向索引。
     */
    public void onExternalVisibilityRemoved(long watcherGuid, long objGuid, CssSight sight) {
        if (watcherGuid <= 0 || objGuid <= 0) {
            return;
        }
        removeWatcherFromObjIndex(objGuid, watcherGuid);

        // 维护 objectToSights
        if (sight != null) {
            removeSightFromObject(objGuid, sight);
        }
    }

    public CssSight getDefaultSight() {
        return defaultSight;
    }

    /**
     * 返回指定 watcher 所在的 CssSight。
     * 若 watcher 尚未绑定到任何 sight，返回 {@link #getDefaultSight()}。
     */
    public CssSight getSightForWatcher(long watcherGuid) {
        if (watcherGuid <= 0) {
            return defaultSight;
        }
        return watcherToSightMap.getOrDefault(watcherGuid, defaultSight);
    }

    private void removeWatcherFromObjIndex(long objGuid, long watcherGuid) {

        Set<Long> s = objectToWatchers.get(objGuid);
        if (s == null) {
            return;
        }
        s.remove(watcherGuid);
        if (s.isEmpty()) {
            objectToWatchers.remove(objGuid);
        }
    }
}
