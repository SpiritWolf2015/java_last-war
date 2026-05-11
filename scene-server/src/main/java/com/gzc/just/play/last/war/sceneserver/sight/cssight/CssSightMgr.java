package com.gzc.just.play.last.war.sceneserver.sight.cssight;

import com.gzc.just.play.last.war.sceneserver.sight.api.ISSightLight;
import com.gzc.just.play.last.war.sceneserver.sight.api.ISSightObject;
import com.gzc.just.play.last.war.sceneserver.sight.api.SightContext;
import com.gzc.just.play.last.war.sceneserver.sight.registry.SightObjectRegistry;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;


/**
 * Java 版的 CSSightMgr（对齐 C++ SceneServer/SSBattleMgr/SSightMgr.* 的结构）。
 *
 * 目标：
 * - 维护多 Sight（预留最多 3 个 sight 的对象归属）
 * - 维护 watcher 的“当前可见集合”并做差分（Appear/Disappear）
 * - 维护 parent-child（ChildSightObject）关系（后续步骤补齐联动）
 * - 维护敏感对象分层更新（后续步骤补齐调度策略）
 *
 * 当前阶段（Step1）只提供可运行骨架：
 * - 默认 sight 的距离判定 diff
 * - 反向索引：objGuid -> watchers（用于后续 AOI 定向发送）
 */
public final class CssSightMgr {

    public static final int MAX_SIGHTS_PER_OBJECT = 3;

    public interface WatcherSource {
        Collection<Long> getWatcherGuids();

        /** watcher 的“观察实体”（通常是玩家英雄 objGuid）。 */
        long getObserverObjGuid(long watcherGuid);

        /** watcher 的视野半径。 */
        double getSightRange(long watcherGuid);

        /** 是否为 OB/上帝视角（全图可见）。 */
        boolean isObWatcher(long watcherGuid);

        /** watcher 所在 sight（默认阶段统一返回 DEFAULT）。 */
        default SightKey getSightKey(long watcherGuid) {
            return new SightKey(SightType.DEFAULT, 0);
        }

        /**
         * 复用外部的“可见集合”存储（例如 BattleSession 原有的 playerVisibleObjGuids），用于兼容/平滑迁移。
         *
         * @param seedAllObjects 若需要全量 seed（见 {@link #shouldSeedAllVisible(long)}），则传入全量对象快照；否则为 null。
         */
        default Set<Long> getOrCreateVisibleSet(long watcherGuid, Collection<Long> seedAllObjects) {
            return null;
        }

        /** 是否需要将可见集合初始化为“全量已出现”（用于兼容启动阶段先全量 GOAppear 再 Disappear 的链路）。 */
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
         * 对齐语义：典型用法是“对敌方隐身”，因此需要 watcherGuid 参与判断。
         */
        boolean isInvisible(long watcherGuid, long objGuid);

        /**
         * 对齐 C++ owner/sight：对象若“属于该 sight 容器”，则强制可见（不受距离/隐身影响）。
         * <p>
         * 常见用法：阵营 sight（同阵营对象恒可见）、特殊观战/关卡 sight 等。
         */
        default boolean isInSightContainer(SightKey sightKey, long objGuid) {
            return false;
        }

        /**
         * 对齐 C++ `ISSightLight`：给定 light（通常是英雄/单位）返回其视野半径。
         * <p>
         * 用于实现“多 light 并集”的视野判定：敌方对象只要进入任意一个 light 的范围就应被看到。
         */
        default double getLightRange(long lightObjGuid) {
            return 0.0;
        }

        /**
         * 对齐 C++ `CSSight::m_sightLishtMap`：某个 sight 的“额外 light”。
         * <p>
         * 典型用法：Range/场域效果自身提供视野（C++ `AddSightLight(effect, effect, camp)`），
         * 这些 light 不一定是 watcher 的 observer（英雄）。
         */
        default Collection<Long> getExtraLights(SightKey sightKey) {
            return Collections.emptyList();
        }

        /**
         * 对齐 C++ owner/sight 规则：即使不在距离内，也应当强制可见（按 watcher 维度）。
         * <p>
         * 说明：这是 {@link #isInSightContainer(SightKey, long)} 的 watcher 版本，便于平滑迁移。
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

    private static final class WatcherState {
        private final long watcherGuid;
        /** 当前对该 watcher 已在客户端“出现过”的 objGuid 集合。 */
        private final Set<Long> visible;

        private WatcherState(long watcherGuid, Set<Long> visible) {
            this.watcherGuid = watcherGuid;
            this.visible = visible != null ? visible : new HashSet<>();
        }
    }

    private static final class Sight {
        private final SightKey key;
        private final Map<Long, WatcherState> watchers = new HashMap<>();
        private final Set<ISSightLight> lightSet = new HashSet<>();
        private SightType sightType = SightType.DEFAULT;

        private Sight(SightKey key) {
            this.key = key;
            this.sightType = key != null ? key.getType() : SightType.DEFAULT;
        }

        boolean hasWatcher() {
            return !watchers.isEmpty();
        }

        void addSightLight(ISSightLight light) {
            if (light != null) {
                lightSet.add(light);
            }
        }

        void removeSightLight(ISSightLight light) {
            if (light != null) {
                lightSet.remove(light);
            }
        }

        void clear() {
            watchers.clear();
            lightSet.clear();
        }

        /**
         * 对应 C++ {@code CSSight::IsInSight(ISSightObject* pSObject)}。
         * <p>
         * 判断一个对象是否在该 sight 的视野内。遍历所有光源，只要有一个光源能看到该对象，就返回 true。
         *
         * @param ctx     视野上下文
         * @param pObject 被观察对象
         * @return 是否在视野内
         */
        boolean isInSight(SightContext ctx, ISSightObject pObject) {
            if (!hasWatcher()) {
                return false;
            }

            // OB 系统具有全视野
            if (sightType == SightType.OB) {
                return true;
            }

            if (pObject == null || ctx == null) {
                return false;
            }

            // 遍历所有光源，只要有一个能看到该对象，就返回 true
            double x = pObject.getSightX(ctx);
            double y = pObject.getSightZ(ctx);  // C++ 的 Y 对应 Java 的 Z

            for (ISSightLight light : lightSet) {
                if (light != null && light.isInSight(x, y, ctx)) {
                    return true;
                }
            }

            return false;
        }
    }

    /** per sight 的 watcher 状态。 */
    private final Map<SightKey, Sight> sights = new HashMap<>();

    /** 反向索引：object -> watchers（聚合所有已建立的 sight 可见关系）。 */
    private final Map<Long, Set<Long>> objectToWatchers = new HashMap<>();

    /** object -> sight -> watcher 引用计数：对齐 C++ `sightArray[3]` 的最多 3 个 sight 槽位语义。 */
    private final Map<Long, LinkedHashMap<SightKey, Integer>> objectToSightRefs = new HashMap<>();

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
     * 对齐 C++ `CSSightMgr::AddSightLight()`：为指定 sight 添加光源。
     *
     * @param key   sight 键值
     * @param light 光源对象（实现 `ISSightLight` 接口）
     */
    public void addSightLight(SightKey key, ISSightLight light) {
        if (key == null || light == null) {
            return;
        }
        Sight sight = sights.computeIfAbsent(key, Sight::new);
        sight.addSightLight(light);
    }

    /**
     * 对齐 C++ `CSSightMgr::RemoveSightLight()`：从指定 sight 移除光源。
     *
     * @param key   sight 键值
     * @param light 光源对象（实现 `ISSightLight` 接口）
     */
    public void removeSightLight(SightKey key, ISSightLight light) {
        if (key == null || light == null) {
            return;
        }
        Sight sight = sights.get(key);
        if (sight != null) {
            sight.removeSightLight(light);
        }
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

        parentToChildren.computeIfAbsent(parentObjGuid, k -> new HashSet<>()).add(childObjGuid);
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
     * 获取“当前能看见该对象”的 watcher 集合快照。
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
        if (watcherGuid <= 0 || sights.isEmpty()) {
            return;
        }
        for (Sight sight : sights.values()) {
            if (sight == null || sight.watchers.isEmpty()) {
                continue;
            }
            WatcherState removed = sight.watchers.remove(watcherGuid);
            if (removed == null || removed.visible == null || removed.visible.isEmpty()) {
                continue;
            }
            for (Long obj : removed.visible) {
                if (obj != null && obj > 0) {
                    removeWatcherFromObjIndex(obj, watcherGuid);
                }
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
    public void tick(long nowMillis, boolean fullUpdate, WatcherSource watcherSource, ObjectSource objectSource, EventSink sink, SightContext ctx) {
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

        // 1) 按 sightKey 组织 watcher（预留多 sight 结构）
        Map<SightKey, List<Long>> sightToWatchers = new LinkedHashMap<>();
        for (Long wg : watchers) {
            if (wg == null || wg <= 0) {
                continue;
            }
            SightKey k = watcherSource.getSightKey(wg);
            sightToWatchers.computeIfAbsent(k, kk -> new ArrayList<>()).add(wg);
        }

        // 2) 对每个 sight 做 diff
        for (var e : sightToWatchers.entrySet()) {
            SightKey key = e.getKey();
            List<Long> ws = e.getValue();
            if (ws == null || ws.isEmpty()) {
                continue;
            }

            Sight sight = sights.computeIfAbsent(key, Sight::new);
            doSightDiff(nowMillis, fullUpdate, sight, ws, watcherSource, objectSource, objectsAll, sink, ctx);
        }
    }

    private void doSightDiff(long nowMillis,
                            boolean fullUpdate,
                            Sight sight,
                            List<Long> watcherGuids,
                            WatcherSource watcherSource,
                            ObjectSource objectSource,
                            Collection<Long> objectsAll,
                            EventSink sink,
                            SightContext ctx) {

        // 简化：每 tick 用 watcherGuids 作为“当前存在 watcher 集合”，清理离开的 watcher。
        // battle 线程内调用，不考虑并发。
        if (!sight.watchers.isEmpty()) {
            java.util.ArrayList<Long> toRemoveWatchers = new java.util.ArrayList<>();
            for (Long existing : sight.watchers.keySet()) {
                if (existing != null && !watcherGuids.contains(existing)) {
                    toRemoveWatchers.add(existing);
                }
            }
            for (Long wg : toRemoveWatchers) {
                WatcherState removed = sight.watchers.remove(wg);
                if (removed != null && removed.visible != null && !removed.visible.isEmpty()) {
                    for (Long obj : removed.visible) {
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

            WatcherState st = sight.watchers.get(watcherGuid);
            boolean newWatcher = false;
            if (st == null) {
                newWatcher = true;

                Collection<Long> seedAll = watcherSource.shouldSeedAllVisible(watcherGuid) ? objectsAll : null;
                Set<Long> external = watcherSource.getOrCreateVisibleSet(watcherGuid, seedAll);
                st = new WatcherState(watcherGuid, external);
                sight.watchers.put(watcherGuid, st);

                // 反向索引初始化：把当前 visible 集合挂上，并统一走 sight 槽位约束。
                if (!st.visible.isEmpty()) {
                    for (Long id : new ArrayList<>(st.visible)) {
                        if (id == null || id <= 0) {
                            st.visible.remove(id);
                            continue;
                        }
                        if (!onExternalVisibilityAdded(watcherGuid, id, sight.key)) {
                            st.visible.remove(id);
                        }
                    }
                } else if (seedAll != null) {
                    // 若外部未提供 seed，则在 mgr 内部做全量 seed。
                    for (Long id : seedAll) {
                        if (id == null || id <= 0) {
                            continue;
                        }
                        trackVisibleObject(st.visible, watcherGuid, id, sight.key);
                    }
                }
            }


            boolean ob = watcherSource.isObWatcher(watcherGuid) || sight.key.getType() == SightType.OB;

            long observerObjGuid = watcherSource.getObserverObjGuid(watcherGuid);
            if (observerObjGuid <= 0 && !ob) {
                // 非 OB watcher 必须有 observer（通常是玩家英雄）。
                continue;
            }

            // CAMP sight：对齐 C++ CSSight 的“多 light 并集”语义（同一阵营内多个英雄共同提供视野）。
            final boolean campSight = sight.key.getType() == SightType.CAMP;
            java.util.List<Long> campLights = null;
            if (campSight) {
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

                Collection<Long> extra = objectSource.getExtraLights(sight.key);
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
                trackVisibleObject(st.visible, watcherGuid, observerObjGuid, sight.key);

                ox = objectSource.getX(observerObjGuid);
                oz = objectSource.getZ(observerObjGuid);
                range = watcherSource.getSightRange(watcherGuid);
                r2 = range * range;
            }



            // 预清理：ChildSightObject 不允许“父不可见、子仍可见”的孤儿状态。
            // 这通常来自：外部强行 add 可见集合、或历史逻辑遗留。
            if (!st.visible.isEmpty() && !childToParent.isEmpty()) {
                java.util.ArrayList<Long> orphans = null;
                for (Long vid : new java.util.ArrayList<>(st.visible)) {
                    if (vid == null || vid <= 0) {
                        continue;
                    }
                    Long parent = childToParent.get(vid);
                    if (parent != null && parent > 0 && !st.visible.contains(parent)) {
                        if (orphans == null) {
                            orphans = new java.util.ArrayList<>();
                        }
                        orphans.add(vid);
                    }
                }
                if (orphans != null && !orphans.isEmpty()) {
                    ArrayList<Long> actualOrphans = new ArrayList<>();
                    for (Long c : orphans) {
                        if (c != null && untrackVisibleObject(st.visible, watcherGuid, c, sight.key)) {
                            actualOrphans.add(c);
                        }
                    }
                    if (!actualOrphans.isEmpty()) {
                        sink.onDisappear(watcherGuid, actualOrphans);
                    }
                }
            }

            // 针对 iterObjects 做 diff（全量 or 敏感）
            // 对齐 C++ AddWatcherAndCheck：新 watcher 第一次进入时必须做一次“全量检查”，不受敏感对象节流影响。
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
                } else if (objectSource.isInSightContainer(sight.key, objGuid) || objectSource.isAlwaysVisibleToWatcher(watcherGuid, objGuid)) {
                    // 对齐 C++ owner/sight：同 sight 的对象强制可见（不受距离/隐身影响）。
                    shouldBeVisible = true;
                } else if (objectSource.isInvisible(watcherGuid, objGuid)) {
                    shouldBeVisible = false;
                } else {
                    if (campSight && campLights != null && !campLights.isEmpty()) {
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
                        ISSightObject pObject = sightObjectRegistry != null ? sightObjectRegistry.getObject(objGuid) : null;
                        if (pObject != null && !sight.lightSet.isEmpty()) {
                            shouldBeVisible = sight.isInSight(ctx, pObject);
                        } else {
                            // fallback 到原有坐标计算（保证兼容性）
                            double dx = objectSource.getX(objGuid) - ox;
                            double dz = objectSource.getZ(objGuid) - oz;
                            shouldBeVisible = (dx * dx + dz * dz) <= r2;
                        }
                    }
                }




                boolean currentlyVisible = st.visible.contains(objGuid);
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
                    if (id != null && untrackVisibleObject(st.visible, watcherGuid, id, sight.key)) {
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
                    if (id != null && trackVisibleObject(st.visible, watcherGuid, id, sight.key)) {
                        actualAdded.add(id);
                    }
                }
                if (!actualAdded.isEmpty()) {
                    sink.onAppear(watcherGuid, actualAdded);
                }
            }
        }
    }

    private java.util.List<Long> expandAppearWithChildren(WatcherState st, java.util.List<Long> baseToAdd) {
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
                if (st.visible.contains(child)) {
                    continue;
                }
                if (out.add(child)) {
                    q.add(child);
                }
            }
        }
        return new java.util.ArrayList<>(out);
    }

    private java.util.List<Long> expandDisappearWithChildren(WatcherState st, java.util.List<Long> baseToRemove) {
        if (baseToRemove == null || baseToRemove.isEmpty()) {
            return java.util.Collections.emptyList();
        }

        java.util.LinkedHashSet<Long> out = new java.util.LinkedHashSet<>();

        // 先 child 后 parent（对齐 C++ RemoveSightObject / CheckObjectInSight 的触发顺序）。
        for (Long parent : baseToRemove) {
            if (parent == null || parent <= 0) {
                continue;
            }
            collectVisibleChildrenRecursively(st, parent, out);
        }
        for (Long parent : baseToRemove) {
            if (parent != null && parent > 0) {
                out.add(parent);
            }
        }
        return new java.util.ArrayList<>(out);
    }

    private void collectVisibleChildrenRecursively(WatcherState st, long parent, java.util.LinkedHashSet<Long> out) {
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
                if (!st.visible.contains(child)) {
                    continue;
                }
                if (out.add(child)) {
                    q.add(child);
                }
            }
        }
    }

    private boolean tryAcquireSightSlot(long objGuid, SightKey sightKey) {
        if (objGuid <= 0 || sightKey == null) {
            return false;
        }
        LinkedHashMap<SightKey, Integer> refs = objectToSightRefs.computeIfAbsent(objGuid, k -> new LinkedHashMap<>());
        Integer existing = refs.get(sightKey);
        if (existing != null) {
            refs.put(sightKey, existing + 1);
            return true;
        }
        if (refs.size() >= MAX_SIGHTS_PER_OBJECT) {
            return false;
        }
        refs.put(sightKey, 1);
        return true;
    }

    private void releaseSightSlot(long objGuid, SightKey sightKey) {
        if (objGuid <= 0 || sightKey == null) {
            return;
        }
        LinkedHashMap<SightKey, Integer> refs = objectToSightRefs.get(objGuid);
        if (refs == null || refs.isEmpty()) {
            return;
        }
        Integer existing = refs.get(sightKey);
        if (existing == null) {
            return;
        }
        if (existing <= 1) {
            refs.remove(sightKey);
        } else {
            refs.put(sightKey, existing - 1);
        }
        if (refs.isEmpty()) {
            objectToSightRefs.remove(objGuid);
        }
    }

    Set<SightKey> getTrackedSightKeysForObject(long objGuid) {
        LinkedHashMap<SightKey, Integer> refs = objectToSightRefs.get(objGuid);
        if (refs == null || refs.isEmpty()) {
            return Collections.emptySet();
        }
        return new java.util.LinkedHashSet<>(refs.keySet());
    }

    private boolean trackVisibleObject(Set<Long> visible, long watcherGuid, long objGuid, SightKey sightKey) {
        if (visible == null || watcherGuid <= 0 || objGuid <= 0) {
            return false;
        }
        if (!visible.add(objGuid)) {
            return false;
        }
        if (!onExternalVisibilityAdded(watcherGuid, objGuid, sightKey)) {
            visible.remove(objGuid);
            return false;
        }
        return true;
    }

    private boolean untrackVisibleObject(Set<Long> visible, long watcherGuid, long objGuid, SightKey sightKey) {
        if (visible == null || watcherGuid <= 0 || objGuid <= 0) {
            return false;
        }
        if (!visible.remove(objGuid)) {
            return false;
        }
        onExternalVisibilityRemoved(watcherGuid, objGuid, sightKey);
        return true;
    }

    private void addWatcherToObjIndex(long objGuid, long watcherGuid) {
        objectToWatchers.computeIfAbsent(objGuid, k -> new HashSet<>()).add(watcherGuid);
    }

    /**
     * 供外部做“即时 appear/disappear”时同步反向索引（例如召唤物出生立即向可见玩家定向发送）。
     *
     * 注意：该方法只更新反向索引；可见集合的真实存储由 {@link WatcherSource#getOrCreateVisibleSet(long, Collection)} 决定。
     */
    public void onExternalVisibilityAdded(long watcherGuid, long objGuid) {
        onExternalVisibilityAdded(watcherGuid, objGuid, null);
    }

    public boolean onExternalVisibilityAdded(long watcherGuid, long objGuid, SightKey sightKey) {
        if (watcherGuid <= 0 || objGuid <= 0) {
            return false;
        }
        if (sightKey != null && !tryAcquireSightSlot(objGuid, sightKey)) {
            return false;
        }
        addWatcherToObjIndex(objGuid, watcherGuid);
        return true;
    }

    /**
     * 供外部做“即时 disappear/移除”时同步反向索引。
     */
    public void onExternalVisibilityRemoved(long watcherGuid, long objGuid) {
        onExternalVisibilityRemoved(watcherGuid, objGuid, null);
    }

    public void onExternalVisibilityRemoved(long watcherGuid, long objGuid, SightKey sightKey) {
        if (watcherGuid <= 0 || objGuid <= 0) {
            return;
        }
        if (sightKey != null) {
            releaseSightSlot(objGuid, sightKey);
        }
        removeWatcherFromObjIndex(objGuid, watcherGuid);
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
