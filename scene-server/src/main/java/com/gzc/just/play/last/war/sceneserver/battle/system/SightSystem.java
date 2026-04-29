package com.gzc.just.play.last.war.sceneserver.battle.system;

import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.util.BattleMath;
import com.gzc.just.play.last.war.sceneserver.config.EffectConfig;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Vector3;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.sight.cssight.CssSightMgr;
import com.gzc.just.play.last.war.sceneserver.sight.object.GameUnitSightAdapter;
import com.gzc.just.play.last.war.sceneserver.sight.object.LinkSightObject;
import com.gzc.just.play.last.war.sceneserver.sight.object.RangeSightObject;
import com.gzc.just.play.last.war.sceneserver.sight.object.VirtualSightObject;
import com.google.protobuf.Message;



import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;



/**
 * AOI/视野系统：负责可见集合增量 diff，输出 Appear/Disappear 事件，以及按“可见 watcher”定向发送。
 */
public class SightSystem {

    private static final long SIGHT_SYNC_INTERVAL_MS = 200;

    /** 对齐 C++：500ms 一次全量更新；非全量 tick 仅更新敏感对象（降低 O(players*units) 的压力）。 */
    private static final long SIGHT_FULL_UPDATE_INTERVAL_MS = 500;
    private static final double DEFAULT_SIGHT_RANGE = 35.0;

    private final BattleSession session;

    /** playerGuid -> 当前已“出现在客户端”的 objguid 集合（用于增量 diff）。 */
    private final ConcurrentHashMap<Long, Set<Long>> playerVisibleObjGuids = new ConcurrentHashMap<>();

    /** 对齐 C++ CSSightMgr 的视野系统（多Sight/child/敏感对象更新骨架）。 */
    private final CssSightMgr cssSightMgr = new CssSightMgr();

    /**
     * Range/场域“可见对象”注册表：对齐 C++ `CSSSkillEffect_Range` 作为 SightObject 的语义。
     * <p>
     * 注意：`CssSightMgr` 当前约束 objGuid 必须为正数，因此这里用一个“高位递减”的分配器，
     * 让 rangeObjGuid 与单位 objGuid（通常较小）自然区分。
     */
    private final AtomicLong rangeObjGuidSeq = new AtomicLong(Long.MAX_VALUE);

    private final ConcurrentHashMap<RangeKey, Long> rangeKeyToObjGuid = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<Long, RangeSightModel> rangeObjGuidToModel = new ConcurrentHashMap<>();

    /** Link 作为 SightObject（对齐 C++ `CSSSkillEffect_Link`）的注册表。 */
    private final AtomicLong linkObjGuidSeq = new AtomicLong(Long.MAX_VALUE - 500_000_000L);
    private final ConcurrentHashMap<LinkKey, Long> linkKeyToObjGuid = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<Long, LinkSightModel> linkObjGuidToModel = new ConcurrentHashMap<>();

    /**
     * 对齐 C++ `CSSight::m_sightLishtMap`：每个 sight 的额外 Light（除了 watcher 的 observer 之外）。

     * <p>
     * 典型：Range/场域效果 `AddSightLight(effect, effect, camp)`。
     */
    private final ConcurrentHashMap<com.gzc.just.play.last.war.sceneserver.sight.cssight.SightKey, Set<Long>> sightExtraLights = new ConcurrentHashMap<>();

    /** 非 CAMP/OB 的专用 watcher sightKey 绑定（例如关卡脚本分组）。 */
    private final ConcurrentHashMap<Long, com.gzc.just.play.last.war.sceneserver.sight.cssight.SightKey> watcherSightOverrides = new ConcurrentHashMap<>();

    // ==================== 虚拟 SightObject（trap/私人特效/关卡物件） ====================



    /**
     * 虚拟对象的 objGuid 分配器（必须为正数且与单位/Range 尽量区分）。
     * <p>
     * Range 使用 Long.MAX_VALUE 递减；这里从更低的高位段开始，避免长期运行时发生碰撞。
     */
    private final AtomicLong virtualObjGuidSeq = new AtomicLong(Long.MAX_VALUE - 1_000_000_000L);

    private final ConcurrentHashMap<VirtualKey, Long> virtualKeyToObjGuid = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<Long, VirtualSightModel> virtualObjGuidToModel = new ConcurrentHashMap<>();


    private volatile long lastSightSyncMillis = 0;
    private volatile long lastSightFullUpdateMillis = 0;


    /** 最近一次 tick 的时间戳（用于 Appear/Disappear 时发送 buff 剩余时间）。 */
    private volatile long lastTickNowMillis = 0;

    /** 断线 watcher 的临时退订集合；重连前不参与 AOI tick。 */
    private final Set<Long> disconnectedWatchers = ConcurrentHashMap.newKeySet();

    /** 第一阶段接口化骨架：统一承载 guid -> sight object / sight light 注册。 */
    private final com.gzc.just.play.last.war.sceneserver.sight.registry.DefaultSightRegistryCenter sightRegistryCenter =
            new com.gzc.just.play.last.war.sceneserver.sight.registry.DefaultSightRegistryCenter();

    /** 第一阶段接口化骨架：为视野对象提供 battle/runtime 访问上下文。 */
    private final com.gzc.just.play.last.war.sceneserver.sight.api.SightContext sightContext;

    public SightSystem(BattleSession session) {

        this.session = session;
        this.sightContext = new com.gzc.just.play.last.war.sceneserver.sight.api.SightContext(session, () -> lastTickNowMillis);
    }

    public void onPlayerRemoved(long playerGuid) {
        disconnectedWatchers.remove(playerGuid);
        clearWatcherVisibility(playerGuid, true);
    }

    public void onUnitRegistered(GameUnit unit) {
        if (unit == null) {
            return;
        }
        long objGuid = unit.getObjectId();
        if (objGuid <= 0) {
            return;
        }
        GameUnitSightAdapter sightObject = new GameUnitSightAdapter(objGuid);
        sightRegistryCenter.registerObject(sightObject);
        sightRegistryCenter.registerLight(sightObject);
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

    private com.gzc.just.play.last.war.sceneserver.sight.cssight.SightKey resolveWatcherSightKey(long watcherGuid) {
        if (watcherGuid <= 0) {
            return new com.gzc.just.play.last.war.sceneserver.sight.cssight.SightKey(
                    com.gzc.just.play.last.war.sceneserver.sight.cssight.SightType.DEFAULT, 0);
        }
        if (session.isPlayerObserver(watcherGuid)) {
            return new com.gzc.just.play.last.war.sceneserver.sight.cssight.SightKey(
                    com.gzc.just.play.last.war.sceneserver.sight.cssight.SightType.OB, 0);
        }
        com.gzc.just.play.last.war.sceneserver.sight.cssight.SightKey override = watcherSightOverrides.get(watcherGuid);
        if (override != null) {
            return override;
        }
        var playerToHero = session.getPlayerRegistry() != null ? session.getPlayerRegistry().getPlayerToHeroObjGuidMap() : null;
        var units = session.getUnitRegistry() != null ? session.getUnitRegistry().getUnitsMap() : null;
        Long heroObjGuid = playerToHero != null ? playerToHero.get(watcherGuid) : null;
        GameUnit observer = (heroObjGuid != null && heroObjGuid > 0 && units != null) ? units.get(heroObjGuid) : null;
        GameObjectCamp camp = observer != null ? observer.getCamp() : null;
        if (camp != null && camp != GameObjectCamp.NEUTRAL) {
            return new com.gzc.just.play.last.war.sceneserver.sight.cssight.SightKey(
                    com.gzc.just.play.last.war.sceneserver.sight.cssight.SightType.CAMP,
                    camp.getCode());
        }
        return new com.gzc.just.play.last.war.sceneserver.sight.cssight.SightKey(
                com.gzc.just.play.last.war.sceneserver.sight.cssight.SightType.DEFAULT, 0);
    }

    private boolean addVisibleObjectForWatcher(long watcherGuid, long objGuid, Set<Long> visible) {
        if (watcherGuid <= 0 || objGuid <= 0 || visible == null) {
            return false;
        }
        if (!visible.add(objGuid)) {
            return false;
        }
        if (!cssSightMgr.onExternalVisibilityAdded(watcherGuid, objGuid, resolveWatcherSightKey(watcherGuid))) {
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
        cssSightMgr.onExternalVisibilityRemoved(watcherGuid, objGuid, resolveWatcherSightKey(watcherGuid));
        return true;
    }

    /**
     * 绑定 watcher 到专用 sightKey（非 CAMP/OB）。
     */


    public void bindWatcherToSpecialSight(long watcherGuid, int specialGroup) {
        if (watcherGuid <= 0 || specialGroup <= 0) {
            return;
        }
        watcherSightOverrides.put(
                watcherGuid,
                new com.gzc.just.play.last.war.sceneserver.sight.cssight.SightKey(
                        com.gzc.just.play.last.war.sceneserver.sight.cssight.SightType.SPECIAL,
                        specialGroup));

        // watcher 所属 sight 容器变化会影响可见性：强制下一次 tick 全量更新。
        lastSightFullUpdateMillis = 0;
    }

    public void clearWatcherSpecialSight(long watcherGuid) {
        if (watcherGuid <= 0) {
            return;
        }
        watcherSightOverrides.remove(watcherGuid);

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


        // 统一在 tick 时做一次快照，避免并发 map 在遍历时抖动。
        final ArrayList<Long> watcherSnapshot = new ArrayList<>();
        for (Long watcherGuid : playerToHeroObjGuid.keySet()) {
            long resolvedWatcherGuid = watcherGuid != null ? watcherGuid : 0L;
            if (resolvedWatcherGuid <= 0 || disconnectedWatchers.contains(resolvedWatcherGuid)) {
                continue;
            }
            watcherSnapshot.add(resolvedWatcherGuid);
        }


        final ArrayList<Long> objSnapshot = new ArrayList<>(units.keySet());
        if (!rangeObjGuidToModel.isEmpty()) {
            objSnapshot.addAll(new ArrayList<>(rangeObjGuidToModel.keySet()));
        }
        if (!linkObjGuidToModel.isEmpty()) {
            objSnapshot.addAll(new ArrayList<>(linkObjGuidToModel.keySet()));
        }
        if (!virtualObjGuidToModel.isEmpty()) {
            objSnapshot.addAll(new ArrayList<>(virtualObjGuidToModel.keySet()));
        }




        CssSightMgr.WatcherSource watcherSource = new CssSightMgr.WatcherSource() {
            @Override
            public Collection<Long> getWatcherGuids() {
                return watcherSnapshot;
            }

            @Override
            public long getObserverObjGuid(long watcherGuid) {
                Long hero = playerToHeroObjGuid.get(watcherGuid);
                return hero != null ? hero : 0L;
            }

            @Override
            public double getSightRange(long watcherGuid) {
                long heroObjGuid = getObserverObjGuid(watcherGuid);
                GameUnit observer = units.get(heroObjGuid);
                return SightSystem.this.getSightRange(observer);
            }

            @Override
            public boolean isObWatcher(long watcherGuid) {
                return session.isPlayerObserver(watcherGuid);
            }

            @Override
            public com.gzc.just.play.last.war.sceneserver.sight.cssight.SightKey getSightKey(long watcherGuid) {
                if (isObWatcher(watcherGuid)) {
                    return new com.gzc.just.play.last.war.sceneserver.sight.cssight.SightKey(
                            com.gzc.just.play.last.war.sceneserver.sight.cssight.SightType.OB, 0);
                }

                // 非 CAMP/OB 的专用 sightKey 绑定（优先于 camp/default）。
                com.gzc.just.play.last.war.sceneserver.sight.cssight.SightKey override = watcherSightOverrides.get(watcherGuid);
                if (override != null) {
                    return override;
                }

                long heroObjGuid = getObserverObjGuid(watcherGuid);
                GameUnit observer = units.get(heroObjGuid);
                GameObjectCamp camp = observer != null ? observer.getCamp() : null;
                if (camp != null && camp != GameObjectCamp.NEUTRAL) {
                    // 对齐 C++：按阵营拆分 sight 容器，让同阵营 watcher 共享“多 light 并集”。
                    return new com.gzc.just.play.last.war.sceneserver.sight.cssight.SightKey(
                            com.gzc.just.play.last.war.sceneserver.sight.cssight.SightType.CAMP,
                            camp.getCode());
                }

                return new com.gzc.just.play.last.war.sceneserver.sight.cssight.SightKey(
                        com.gzc.just.play.last.war.sceneserver.sight.cssight.SightType.DEFAULT, 0);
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
                // 视野系统本身负责 Appear/Disappear 增量同步；默认不做“全量 seed”。
                return false;
            }
        };


        CssSightMgr.ObjectSource objectSource = new CssSightMgr.ObjectSource() {
            @Override
            public Collection<Long> getObjectGuids() {
                return objSnapshot;
            }

            @Override
            public double getX(long objGuid) {
                GameUnit u = units.get(objGuid);
                if (u != null) {
                    return u.getPosX();
                }
                RangeSightModel rm = rangeObjGuidToModel.get(objGuid);
                Position p = rm != null ? rm.pos : null;
                if (p != null) {
                    return p.getX();
                }
                LinkSightModel lm = linkObjGuidToModel.get(objGuid);
                if (lm != null) {
                    GameUnit linkTarget = units.get(lm.targetGuid);
                    if (linkTarget != null) {
                        return linkTarget.getPosX();
                    }
                    return lm.beginPos != null ? lm.beginPos.getX() : 0.0;
                }
                VirtualSightModel vm = virtualObjGuidToModel.get(objGuid);
                Position vp = vm != null ? vm.pos : null;
                return vp != null ? vp.getX() : 0.0;

            }

            @Override
            public double getZ(long objGuid) {
                GameUnit u = units.get(objGuid);
                if (u != null) {
                    return u.getPosZ();
                }
                RangeSightModel rm = rangeObjGuidToModel.get(objGuid);
                Position p = rm != null ? rm.pos : null;
                if (p != null) {
                    return p.getZ();
                }
                LinkSightModel lm = linkObjGuidToModel.get(objGuid);
                if (lm != null) {
                    GameUnit linkTarget = units.get(lm.targetGuid);
                    if (linkTarget != null) {
                        return linkTarget.getPosZ();
                    }
                    return lm.beginPos != null ? lm.beginPos.getZ() : 0.0;
                }
                VirtualSightModel vm = virtualObjGuidToModel.get(objGuid);
                Position vp = vm != null ? vm.pos : null;
                return vp != null ? vp.getZ() : 0.0;

            }


            @Override
            public boolean isVisible(long objGuid) {
                GameUnit u = units.get(objGuid);
                if (u != null) {
                    return u.isVisible();
                }
                // Range/场域只要仍存活，就允许作为“可见对象”参与 diff。
                if (rangeObjGuidToModel.containsKey(objGuid)) {
                    return true;
                }
                // Link：目标仍存在时允许参与 diff（对齐 C++ Link 绑定到 target 的 SightObject）。
                LinkSightModel lm = linkObjGuidToModel.get(objGuid);
                if (lm != null) {
                    return units.containsKey(lm.targetGuid);
                }
                // 虚拟对象：只要仍在注册表里，就允许参与 diff。
                return virtualObjGuidToModel.containsKey(objGuid);

            }



            @Override
            public boolean isInvisible(long watcherGuid, long objGuid) {
                GameUnit target = units.get(objGuid);
                if (target == null) {
                    LinkSightModel lm = linkObjGuidToModel.get(objGuid);
                    if (lm != null) {
                        target = units.get(lm.targetGuid);
                    }
                }

                // 虚拟对象：按类别做“仅 owner 可见”的过滤。
                if (target == null) {
                    VirtualSightModel vm = virtualObjGuidToModel.get(objGuid);
                    if (vm != null) {
                        // OB/上帝视角：默认可见（便于观战/调试）。
                        if (session.isPlayerObserver(watcherGuid)) {
                            return false;
                        }

                        if (vm.category == VirtualCategory.LEVEL_OBJECT) {
                            return false;
                        }

                        // TRAP/PRIVATE_EFFECT：仅 owner 可见。
                        Long heroObjGuid = playerToHeroObjGuid.get(watcherGuid);
                        long observerObjGuid = (heroObjGuid != null) ? heroObjGuid : 0L;
                        return observerObjGuid <= 0 || observerObjGuid != vm.ownerObjGuid;
                    }

                    // Range/场域/Link 目前不支持隐身。
                    return false;
                }


                if (!target.isInvisibleForSight()) {
                    return false;
                }

                // 对齐 C++ `ISSightObject::IfInvisible` 的统一入口，并为“反隐”预留最小 watcher 侧承载点：
                // - OB/上帝视角：默认可见
                // - 对同阵营 watcher：可见（由 CAMP sight 容器语义兜底）
                // - 对敌方 watcher：默认不可见；若 watcher 显式具备反隐能力，则继续走正常距离/Light 判定
                if (session.isPlayerObserver(watcherGuid)) {
                    return false;
                }

                Long heroObjGuid = playerToHeroObjGuid.get(watcherGuid);
                GameUnit observer = (heroObjGuid != null && heroObjGuid > 0) ? units.get(heroObjGuid) : null;
                if (observer == null) {
                    // 非 OB watcher 但没有 observer：按不可见兜底，避免泄露。
                    return true;
                }

                GameObjectCamp oc = observer.getCamp();
                GameObjectCamp tc = target.getCamp();
                if (oc == null || tc == null || !GameObjectCamp.isEnemy(oc, tc)) {
                    return false;
                }
                return !observer.canRevealInvisibleForSight();

            }


            @Override
            public boolean isInSightContainer(com.gzc.just.play.last.war.sceneserver.sight.cssight.SightKey sightKey, long objGuid) {
                if (sightKey == null) {
                    return false;
                }

                if (sightKey.getType() == com.gzc.just.play.last.war.sceneserver.sight.cssight.SightType.CAMP) {
                    // Unit：同阵营对象属于 CAMP 容器（不受距离/隐身影响）。
                    GameUnit target = units.get(objGuid);
                    if (target != null) {
                        GameObjectCamp tc = target.getCamp();
                        return tc != null && tc.getCode() == sightKey.getGroup();
                    }

                    // Range/场域：对齐 C++ AddSightLight(effect, effect, camp) + AddSightObject 语义，
                    // 当 Range 挂载到某个 CAMP sight 时，应视为“属于该 sight 容器”。
                    RangeSightModel rm = rangeObjGuidToModel.get(objGuid);
                    if (rm != null && rm.campGroup > 0 && rm.campGroup == sightKey.getGroup()) {
                        return true;
                    }
                }

                // SPECIAL：专用 sightKey 容器（非 CAMP/OB）。
                if (sightKey.getType() == com.gzc.just.play.last.war.sceneserver.sight.cssight.SightType.SPECIAL) {
                    VirtualSightModel vm = virtualObjGuidToModel.get(objGuid);
                    if (vm != null) {
                        return vm.scopedSightKey != null && vm.scopedSightKey.equals(sightKey);
                    }
                    RangeSightModel rm = rangeObjGuidToModel.get(objGuid);
                    return rm != null && rm.scopedSightKey != null && rm.scopedSightKey.equals(sightKey);
                }


                return false;
            }



            @Override
            public double getLightRange(long lightObjGuid) {
                GameUnit u = units.get(lightObjGuid);
                if (u != null) {
                    // 对齐 C++：死亡/不可见的单位不再提供视野。
                    if (u.isDead() || !u.isVisible()) {
                        return 0.0;
                    }
                    return SightSystem.this.getSightRange(u);
                }

                // Range/场域也可能作为 Light（对齐 C++ AddSightLight(effect, effect, camp)）。
                RangeSightModel rm = rangeObjGuidToModel.get(lightObjGuid);
                if (rm != null) {
                    EffectConfig cfg = com.gzc.just.play.last.war.sceneserver.config.SkillConfigManager.getInstance().getEffectConfig(rm.effectId);
                    if (cfg == null) {
                        return 0.0;
                    }
                    float r = Math.max(0f, cfg.getRangePar1());
                    if (r <= 0f) {
                        r = Math.max(0f, cfg.getRange());
                    }
                    if (r <= 0f) {
                        return 0.0;
                    }
                    // 与单位视野一样做一个上限，避免异常配置导致 O(N*M) 大面积可见。
                    return Math.min((double) r, 200.0);
                }

                return 0.0;
            }

            @Override
            public Collection<Long> getExtraLights(com.gzc.just.play.last.war.sceneserver.sight.cssight.SightKey sightKey) {
                if (sightKey == null) {
                    return Collections.emptyList();
                }
                Set<Long> s = sightExtraLights.get(sightKey);
                if (s == null || s.isEmpty()) {
                    return Collections.emptyList();
                }
                return s;
            }


            @Override
            public boolean isAlwaysVisibleToWatcher(long watcherGuid, long objGuid) {
                if (watcherGuid <= 0 || objGuid <= 0) {
                    return false;
                }

                Long heroObjGuid = playerToHeroObjGuid.get(watcherGuid);
                long observerObjGuid = (heroObjGuid != null) ? heroObjGuid : 0L;
                if (observerObjGuid <= 0) {
                    return false;
                }

                // 对齐 C++ owner-sight：某些对象应对“拥有者”强制可见（不受距离/隐身影响）。
                // 1) Range/场域对象对施法者恒可见。
                RangeSightModel rm = rangeObjGuidToModel.get(objGuid);
                if (rm != null) {
                    // SPECIAL 分组 Range 由专用 sightKey 决定可见性，不走 owner 强制可见兜底。
                    if (rm.scopedSightKey != null) {
                        return false;
                    }
                    return rm.casterGuid == observerObjGuid;
                }


                // 2) 虚拟对象：
                // - LEVEL_OBJECT：对所有 watcher 恒可见（用于关卡物件/地图机关等“全局可见”对象）。
                // - TRAP/PRIVATE_EFFECT：对 owner 恒可见。
                VirtualSightModel vm = virtualObjGuidToModel.get(objGuid);
                if (vm != null) {
                    if (vm.category == VirtualCategory.LEVEL_OBJECT) {
                        // 全局 LEVEL_OBJECT：对所有 watcher 恒可见；
                        // SPECIAL 分组 LEVEL_OBJECT：由 isInSightContainer 按专用 sightKey 决定。
                        return vm.scopedSightKey == null;
                    }
                    return vm.ownerObjGuid > 0 && vm.ownerObjGuid == observerObjGuid;
                }


                // 3) Unit owner：masterGuid（owner objGuid）匹配当前 observer 时强制可见。
                GameUnit target = units.get(objGuid);
                if (target != null) {
                    // 一般单位的“友军恒可见”由 CAMP sight 容器兜底。
                    return target.getMasterGuid() == observerObjGuid;
                }

                return false;
            }




            @Override
            public boolean isSensitive(long objGuid) {

                GameUnit u = units.get(objGuid);
                if (u == null) {
                    // Range/场域对象数量通常很少，把它们标为 Sensitive 可以保证进入/离开视野更快收敛。
                    if (rangeObjGuidToModel.containsKey(objGuid)) {
                        return true;
                    }
                    // 虚拟对象通常静态/数量可控：默认不按 Sensitive 高频刷新。
                    return false;
                }
                // 对齐 C++：Hero 等“需要高频刷位置/状态”的对象先归为 Sensitive。
                // 额外：隐身状态变化也需要更快生效，避免等到 500ms fullUpdate。
                return u.isHero() || u.isMoving() || u.isInvisibleForSight();

            }



        };

        CssSightMgr.EventSink legacySink = new CssSightMgr.EventSink() {
            @Override
            public void onAppear(long watcherGuid, List<Long> objGuids) {
                sendAppear(watcherGuid, objGuids, units);
            }

            @Override
            public void onDisappear(long watcherGuid, List<Long> objGuids) {
                sendDisappear(watcherGuid, objGuids, units);
            }

        };

        com.gzc.just.play.last.war.sceneserver.sight.bridge.CssSightSourceAdapter sourceAdapter =
                new com.gzc.just.play.last.war.sceneserver.sight.bridge.CssSightSourceAdapter(
                sightContext,
                sightRegistryCenter,
                sightRegistryCenter,
                watcherSource,
                objectSource,
                legacySink);

        // 对齐 C++：500ms 全量 diff，其余 tick 仅更新敏感对象。
        boolean fullUpdate = (nowMillis - lastSightFullUpdateMillis) >= SIGHT_FULL_UPDATE_INTERVAL_MS;
        if (fullUpdate) {
            lastSightFullUpdateMillis = nowMillis;
        }
        cssSightMgr.tick(nowMillis, fullUpdate, sourceAdapter, sourceAdapter, sourceAdapter);
    }

    public void onUnitRemoved(long objGuid) {
        if (objGuid <= 0) {
            return;
        }

        sightRegistryCenter.unregisterObject(objGuid);
        sightRegistryCenter.unregisterLight(objGuid);
        cleanupOwnedSightModelsOnUnitRemoved(objGuid);

        // 对齐 C++：如果该对象有 childSightObject，则 child 也随父对象一起消失。

        Set<Long> childSnapshot = cssSightMgr.getChildrenSnapshot(objGuid);
        if (childSnapshot != null && !childSnapshot.isEmpty()) {
            for (Long c : childSnapshot) {
                if (c != null && c > 0) {
                    cssSightMgr.unbindChild(c);
                }
            }
        }

        // Link 绑定到 caster/target 之一被移除时，链路对象也应回收。
        ArrayList<Long> linkSnapshot = new ArrayList<>();
        java.util.HashMap<Long, LinkSightModel> removedLinkModels = new java.util.HashMap<>();
        for (var e : linkObjGuidToModel.entrySet()) {
            LinkSightModel lm = e.getValue();
            if (lm == null) {
                continue;
            }
            if (lm.casterGuid == objGuid || lm.targetGuid == objGuid) {
                long linkObjGuid = e.getKey();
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
                LinkSightModel lm = linkObjGuidToModel.remove(lid);
                if (lm != null) {
                    removedLinkModels.put(lid, lm);
                    linkKeyToObjGuid.remove(new LinkKey(lm.casterGuid, lm.uniqueId));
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
            if (childSnapshot != null && !childSnapshot.isEmpty()) {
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
                        LinkSightModel removedLink = removedLinkModels.get(lid);
                        if (removedLink != null && session.getBattleUnicastOutboundInternal() != null) {
                            GSToGC.NotifySkillModelStopLink stopMsg = buildLinkStopMsg(removedLink.uniqueId);
                            session.getBattleUnicastOutboundInternal().sendToUser(
                                    playerGuid,
                                    GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelStopLink_VALUE,
                                    stopMsg.toByteArray());
                        }
                    }
                }
            }


            if (!toSend.isEmpty()) {
                sendDisappear(playerGuid, toSend, null);

            }

        }
    }

    private void cleanupOwnedSightModelsOnUnitRemoved(long objGuid) {
        ArrayList<RangeKey> rangeKeysToRemove = new ArrayList<>();
        for (RangeKey key : rangeKeyToObjGuid.keySet()) {
            if (key != null && key.casterGuid() == objGuid) {
                rangeKeysToRemove.add(key);
            }
        }
        for (RangeKey key : rangeKeysToRemove) {
            unregisterRangeModelInternal(key.casterGuid(), key.uniqueId(), key.scopedSightGroup());
        }

        ArrayList<VirtualKey> virtualKeysToRemove = new ArrayList<>();
        for (VirtualKey key : virtualKeyToObjGuid.keySet()) {
            if (key != null && key.ownerObjGuid() == objGuid) {
                virtualKeysToRemove.add(key);
            }
        }
        for (VirtualKey key : virtualKeysToRemove) {
            unregisterVirtualModel(key.category(), key.ownerObjGuid(), key.uniqueId(), key.scopedSightGroup());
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

        // 若 child 已绑定到其他 parent：先做一次“解绑+消失”，避免旧 watcher 残留。
        Long oldParent = cssSightMgr.getParentForChild(childObjGuid);
        if (oldParent != null && oldParent > 0 && oldParent != parentObjGuid) {
            unbindChildSightObject(oldParent, childObjGuid, units);
        }

        cssSightMgr.bindChild(parentObjGuid, childObjGuid);

        // 对齐 C++ AddChildSightObject：如果 parent 已在某些 watcher 视野内，则 child 立即对这些 watcher Appear。
        Set<Long> watchers = cssSightMgr.getWatchersForObject(parentObjGuid);
        if (watchers == null || watchers.isEmpty()) {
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
                if (session.getBattleUnicastOutboundInternal() != null && units != null) {
                    sendAppear(watcherGuid, single, units);
                }
            }
        }
    }

    public void unbindChildSightObject(long parentObjGuid, long childObjGuid, ConcurrentHashMap<Long, GameUnit> units) {
        if (parentObjGuid <= 0 || childObjGuid <= 0) {
            return;
        }

        // 先解绑关系，避免下一帧又被 expandAppearWithChildren 补回。
        cssSightMgr.unbindChild(childObjGuid);

        // 对齐 C++ RemoveChildSightObject：若 parent 当前在某些 watcher 视野内，则 child 立即对这些 watcher Disappear。
        Set<Long> watchers = cssSightMgr.getWatchersForObject(parentObjGuid);
        if (watchers == null || watchers.isEmpty()) {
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
                if (session.getBattleUnicastOutboundInternal() != null) {
                    sendDisappear(watcherGuid, single, units);
                }
            }
        }
    }


    /**
     * AOI 定向发送：把消息仅发送给“当前能看见该对象”的 watcher（对齐 C++ SendMsgToAllWatcher）。
     * <p>
     * 兜底：若尚未建立视野索引（或 unicast 不可用），则回退为全战斗广播。
     */
    public java.util.Set<Long> getWatchersForObject(long objGuid) {
        return cssSightMgr.getWatchersForObject(objGuid);
    }

    public void sendUnitAppearToWatcher(long watcherGuid, long objGuid) {
        if (watcherGuid <= 0 || objGuid <= 0 || session.getUnitRegistry() == null) {
            return;
        }
        ArrayList<Long> single = new ArrayList<>(1);
        single.add(objGuid);
        sendAppear(watcherGuid, single, session.getUnitRegistry().getUnitsMap());
    }

    public void sendUnitDisappearToWatcher(long watcherGuid, long objGuid) {
        if (watcherGuid <= 0 || objGuid <= 0 || session.getUnitRegistry() == null) {
            return;
        }
        ArrayList<Long> single = new ArrayList<>(1);
        single.add(objGuid);
        sendDisappear(watcherGuid, single, session.getUnitRegistry().getUnitsMap());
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

        // 确保对象自己的 owner 至少能收到（例如视野未初始化的首帧）。
        Long owner = session.resolvePlayerGuidByHeroObjGuid(objGuid);
        if (owner != null && owner > 0) {
            dst.add(owner);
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

    private boolean isWatcherEligibleForAoi(long watcherGuid) {
        return watcherGuid > 0 && !disconnectedWatchers.contains(watcherGuid);
    }

    private double getSightLightRange(long lightObjGuid, ConcurrentHashMap<Long, GameUnit> units) {
        if (lightObjGuid <= 0) {
            return 0.0;
        }

        GameUnit u = units != null ? units.get(lightObjGuid) : null;
        if (u != null) {
            if (u.isDead() || !u.isVisible()) {
                return 0.0;
            }
            return getSightRange(u);
        }

        RangeSightModel rm = rangeObjGuidToModel.get(lightObjGuid);
        if (rm == null) {
            return 0.0;
        }

        EffectConfig cfg = com.gzc.just.play.last.war.sceneserver.config.SkillConfigManager.getInstance().getEffectConfig(rm.effectId);
        if (cfg == null) {
            return 0.0;
        }

        float r = Math.max(0f, cfg.getRangePar1());
        if (r <= 0f) {
            r = Math.max(0f, cfg.getRange());
        }
        if (r <= 0f) {
            return 0.0;
        }
        return Math.min((double) r, 200.0);
    }

    private double getSightLightX(long lightObjGuid, ConcurrentHashMap<Long, GameUnit> units) {
        GameUnit u = units != null ? units.get(lightObjGuid) : null;
        if (u != null) {
            return u.getPosX();
        }
        RangeSightModel rm = rangeObjGuidToModel.get(lightObjGuid);
        Position p = rm != null ? rm.pos : null;
        return p != null ? p.getX() : 0.0;
    }

    private double getSightLightZ(long lightObjGuid, ConcurrentHashMap<Long, GameUnit> units) {
        GameUnit u = units != null ? units.get(lightObjGuid) : null;
        if (u != null) {
            return u.getPosZ();
        }
        RangeSightModel rm = rangeObjGuidToModel.get(lightObjGuid);
        Position p = rm != null ? rm.pos : null;
        return p != null ? p.getZ() : 0.0;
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
     * 计算“能看见某个坐标点”的 watcher 列表。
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

        // 对齐 tick：CAMP watcher 的可见性由“友方英雄 light + sightExtraLights”并集共同决定。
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
            if (camp == null || camp == GameObjectCamp.NEUTRAL) {
                continue;
            }
            campToLights.computeIfAbsent(camp, k -> new HashSet<>()).add(heroGuid);
        }
        for (var e : sightExtraLights.entrySet()) {
            var sightKey = e.getKey();
            if (sightKey == null || sightKey.getType() != com.gzc.just.play.last.war.sceneserver.sight.cssight.SightType.CAMP) {
                continue;
            }
            GameObjectCamp camp = GameObjectCamp.fromCode(sightKey.getGroup());
            if (camp == null || camp == GameObjectCamp.NEUTRAL) {
                continue;
            }
            Set<Long> lights = e.getValue();
            if (lights == null || lights.isEmpty()) {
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
            if (camp != null && camp != GameObjectCamp.NEUTRAL) {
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
        // 对齐当前测试地图尺度：默认把超大 range 收敛到一个可验证的范围
        return Math.min((double) r, 200.0);
    }

    /**
     * Range/场域对象唯一键：同一施法者的 uniqueId 在同一场战斗里视为唯一。
     * <p>
     * 说明：这里不直接用 uniqueId 当 objGuid，是为了避免冲突以及与单位 objGuid 混淆。
     */
    private record RangeKey(long casterGuid, int uniqueId, int scopedSightGroup) {
    }


    private static final class RangeSightModel {
        final long rangeObjGuid;
        final long casterGuid;
        final int effectId;
        final int uniqueId;
        final Vector3 dir;
        final Position pos;

        /** Range 作为 SightLight 时挂载到哪个 CAMP sight（0 表示不挂载）。 */
        final int campGroup;

        /** 非空表示该 Range 仅属于某个 SPECIAL sight 容器。 */
        final com.gzc.just.play.last.war.sceneserver.sight.cssight.SightKey scopedSightKey;

        private RangeSightModel(long rangeObjGuid,
                                long casterGuid,
                                int effectId,
                                int uniqueId,
                                Vector3 dir,
                                Position pos,
                                int campGroup,
                                com.gzc.just.play.last.war.sceneserver.sight.cssight.SightKey scopedSightKey) {
            this.rangeObjGuid = rangeObjGuid;
            this.casterGuid = casterGuid;
            this.effectId = effectId;
            this.uniqueId = uniqueId;
            this.dir = dir;
            this.pos = pos;
            this.campGroup = campGroup;
            this.scopedSightKey = scopedSightKey;
        }

    }

    private record LinkKey(long casterGuid, int uniqueId) {
    }

    private static final class LinkSightModel {
        final long linkObjGuid;
        final long casterGuid;
        final long targetGuid;
        final int effectId;
        final int uniqueId;
        final Position beginPos;
        final boolean useCasterPosAsStartPoint;

        private LinkSightModel(long linkObjGuid,
                               long casterGuid,
                               long targetGuid,
                               int effectId,
                               int uniqueId,
                               Position beginPos,
                               boolean useCasterPosAsStartPoint) {
            this.linkObjGuid = linkObjGuid;
            this.casterGuid = casterGuid;
            this.targetGuid = targetGuid;
            this.effectId = effectId;
            this.uniqueId = uniqueId;
            this.beginPos = beginPos;
            this.useCasterPosAsStartPoint = useCasterPosAsStartPoint;
        }
    }

    private void addSightLightToCamp(int campGroup, long lightObjGuid) {

        if (campGroup <= 0 || lightObjGuid <= 0) {
            return;
        }
        com.gzc.just.play.last.war.sceneserver.sight.cssight.SightKey key = new com.gzc.just.play.last.war.sceneserver.sight.cssight.SightKey(
                com.gzc.just.play.last.war.sceneserver.sight.cssight.SightType.CAMP,
                campGroup);
        sightExtraLights.computeIfAbsent(key, k -> ConcurrentHashMap.newKeySet()).add(lightObjGuid);

        // Light 变化会影响大量对象的可见性：强制下一次 tick 做全量更新，避免等到 500ms。
        lastSightFullUpdateMillis = 0;
    }

    private void removeSightLightFromCamp(int campGroup, long lightObjGuid) {

        if (campGroup <= 0 || lightObjGuid <= 0) {
            return;
        }
        com.gzc.just.play.last.war.sceneserver.sight.cssight.SightKey key = new com.gzc.just.play.last.war.sceneserver.sight.cssight.SightKey(
                com.gzc.just.play.last.war.sceneserver.sight.cssight.SightType.CAMP,
                campGroup);
        Set<Long> s = sightExtraLights.get(key);
        if (s == null || s.isEmpty()) {
            return;
        }
        s.remove(lightObjGuid);
        if (s.isEmpty()) {
            sightExtraLights.remove(key);
        }

        // Light 变化会影响大量对象的可见性：强制下一次 tick 做全量更新，避免等到 500ms。
        lastSightFullUpdateMillis = 0;
    }



    /**
     * 注册/更新一个普通 Range（非 SPECIAL 分组）。
     */
    public void registerOrUpdateRangeModel(long casterGuid, int effectId, int uniqueId, Vector3 dir, Position pos) {
        registerOrUpdateRangeModelInternal(casterGuid, effectId, uniqueId, dir, pos, null);
    }

    /**
     * 注册/更新一个 SPECIAL sightKey 的 Range（非 CAMP/OB）。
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
        com.gzc.just.play.last.war.sceneserver.sight.cssight.SightKey key =
                new com.gzc.just.play.last.war.sceneserver.sight.cssight.SightKey(
                        com.gzc.just.play.last.war.sceneserver.sight.cssight.SightType.SPECIAL,
                        specialGroup);
        return registerOrUpdateRangeModelInternal(casterGuid, effectId, uniqueId, dir, pos, key);
    }

    private long registerOrUpdateRangeModelInternal(long casterGuid,
                                                    int effectId,
                                                    int uniqueId,
                                                    Vector3 dir,
                                                    Position pos,
                                                    com.gzc.just.play.last.war.sceneserver.sight.cssight.SightKey scopedSightKey) {
        if (casterGuid <= 0 || effectId <= 0 || uniqueId <= 0 || pos == null) {
            return 0L;
        }

        int scopedGroup = (scopedSightKey != null) ? scopedSightKey.getGroup() : 0;
        RangeKey key = new RangeKey(casterGuid, uniqueId, scopedGroup);
        long rangeObjGuid = rangeKeyToObjGuid.computeIfAbsent(key, k -> rangeObjGuidSeq.getAndDecrement());

        // 对齐 C++ AddSightLight(effect, effect, camp)：普通 Range 可作为 camp sight 的 Light。
        // SPECIAL 分组 Range 不挂载 CAMP Light，避免跨容器泄漏。
        int campGroup = 0;
        if (scopedSightKey == null && session != null && session.getUnitRegistry() != null) {
            GameUnit caster = session.getUnitRegistry().getUnitsMap().get(casterGuid);
            GameObjectCamp camp = caster != null ? caster.getCamp() : null;
            if (camp != null && camp != GameObjectCamp.NEUTRAL) {
                campGroup = camp.getCode();
            }
        }

        RangeSightModel model = new RangeSightModel(rangeObjGuid, casterGuid, effectId, uniqueId, dir, pos, campGroup, scopedSightKey);
        RangeSightModel prev = rangeObjGuidToModel.put(rangeObjGuid, model);
        RangeSightObject sightObject = new RangeSightObject(
                rangeObjGuid,
                casterGuid,
                effectId,
                uniqueId,
                dir,
                pos,
                campGroup,
                scopedSightKey);
        sightRegistryCenter.registerObject(sightObject);
        sightRegistryCenter.registerLight(sightObject);

        if (prev != null && prev.campGroup != campGroup) {
            if (prev.campGroup > 0) {
                removeSightLightFromCamp(prev.campGroup, rangeObjGuid);
            }
            if (campGroup > 0) {
                addSightLightToCamp(campGroup, rangeObjGuid);
            }
        }

        if (prev == null) {
            if (campGroup > 0) {
                addSightLightToCamp(campGroup, rangeObjGuid);
            }
            seedRangeToCurrentWatchers(model);
        }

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

        RangeSightModel model = rangeObjGuidToModel.remove(rangeObjGuid);
        sightRegistryCenter.unregisterObject(rangeObjGuid);
        sightRegistryCenter.unregisterLight(rangeObjGuid);
        if (model == null) {
            // 仍尝试把残留的可见集合清掉（保险）。
            for (var e : playerVisibleObjGuids.entrySet()) {
                long watcherGuid = e.getKey();
                Set<Long> visible = e.getValue();
                if (visible != null) {
                    removeVisibleObjectForWatcher(watcherGuid, rangeObjGuid, visible);
                }
            }
            // 以及额外 light 的残留（保险）。
            for (var e : sightExtraLights.entrySet()) {
                Set<Long> s = e.getValue();
                if (s != null) {
                    s.remove(rangeObjGuid);
                }
            }
            return true;
        }

        // 回收 SightLight（对齐 C++ RemoveSightLight）。
        if (model.campGroup > 0) {
            removeSightLightFromCamp(model.campGroup, rangeObjGuid);
        }

        // 逐玩家清理可见集合并发送 RangeEnd（精确可见集合）。
        if (session.getBattleUnicastOutboundInternal() != null) {
            GSToGC.RangeEffectEnd endMsg = buildRangeEndMsg(model.casterGuid, model.uniqueId);
            byte[] payload = endMsg.toByteArray();

            for (var e : playerVisibleObjGuids.entrySet()) {
                long watcherGuid = e.getKey();
                Set<Long> visible = e.getValue();
                if (watcherGuid <= 0 || visible == null) {
                    continue;
                }
                if (removeVisibleObjectForWatcher(watcherGuid, rangeObjGuid, visible)) {
                    session.getBattleUnicastOutboundInternal().sendToUser(
                            watcherGuid,
                            GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelRangeEnd_VALUE,
                            payload);
                }
            }
        }

        return true;
    }

    private Set<Long> getWatchersBySpecialSightKey(com.gzc.just.play.last.war.sceneserver.sight.cssight.SightKey specialSightKey) {
        if (specialSightKey == null || specialSightKey.getType() != com.gzc.just.play.last.war.sceneserver.sight.cssight.SightType.SPECIAL) {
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
            com.gzc.just.play.last.war.sceneserver.sight.cssight.SightKey wk = watcherSightOverrides.get(watcherGuid);
            if (specialSightKey.equals(wk)) {
                out.add(watcherGuid);
            }
        }

        return out.isEmpty() ? Collections.emptySet() : out;
    }

    private void seedRangeToCurrentWatchers(RangeSightModel model) {
        if (model == null || model.pos == null) {
            return;
        }
        if (session.getBattleUnicastOutboundInternal() == null) {
            return;
        }

        Set<Long> watchers = (model.scopedSightKey != null)
                ? getWatchersBySpecialSightKey(model.scopedSightKey)
                : getWatchersForPosition(model.pos);
        if (watchers == null || watchers.isEmpty()) {
            return;
        }

        GSToGC.RangeEffect msg = buildRangeMsg(model);
        byte[] payload = msg.toByteArray();

        for (Long w : watchers) {
            long watcherGuid = w != null ? w : 0L;
            if (watcherGuid <= 0) {
                continue;
            }

            Set<Long> visible = playerVisibleObjGuids.computeIfAbsent(watcherGuid, k -> new HashSet<>());
            if (addVisibleObjectForWatcher(watcherGuid, model.rangeObjGuid, visible)) {
                session.getBattleUnicastOutboundInternal().sendToUser(
                        watcherGuid,
                        GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelRange_VALUE,
                        payload);
            }
        }
    }


    private GSToGC.RangeEffect buildRangeMsg(RangeSightModel m) {
        GSToGC.RangeEffect.Builder b = GSToGC.RangeEffect.newBuilder()
                .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelRange)
                .setGuid(m.casterGuid)
                .setEffectid(m.effectId)
                .setUniqueid(m.uniqueId);

        if (m.dir != null) {
            int angle = BattleMath.calcAngleDeg(m.dir);
            b.setDir(GSToGC.Dir.newBuilder().setAngle(angle).build());
        }
        if (m.pos != null) {
            b.setPos(GSToGC.Pos.newBuilder()
                    .setX((int) Math.round(m.pos.getX()))
                    .setZ((int) Math.round(m.pos.getZ()))
                    .build());
        }

        return b.build();
    }

    private GSToGC.RangeEffectEnd buildRangeEndMsg(long casterGuid, int uniqueId) {
        return GSToGC.RangeEffectEnd.newBuilder()
                .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelRangeEnd)
                .setGuid(casterGuid)
                .setUniqueid(uniqueId)
                .build();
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
        LinkSightModel model = new LinkSightModel(linkObjGuid,
                casterGuid,
                targetGuid,
                effectId,
                uniqueId,
                beginPos,
                useCasterPosAsStartPoint);
        LinkSightModel prev = linkObjGuidToModel.put(linkObjGuid, model);
        LinkSightObject sightObject = new LinkSightObject(
                linkObjGuid,
                casterGuid,
                targetGuid,
                effectId,
                uniqueId,
                beginPos,
                useCasterPosAsStartPoint);
        sightRegistryCenter.registerObject(sightObject);
        if (prev == null) {
            seedLinkToCurrentWatchers(model);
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

        LinkSightModel model = linkObjGuidToModel.remove(linkObjGuid);
        sightRegistryCenter.unregisterObject(linkObjGuid);
        if (model == null) {
            for (var e : playerVisibleObjGuids.entrySet()) {
                long watcherGuid = e.getKey();
                Set<Long> visible = e.getValue();
                if (removeVisibleObjectForWatcher(watcherGuid, linkObjGuid, visible)) {
                }

            }
            return true;
        }

        if (session.getBattleUnicastOutboundInternal() != null) {
            GSToGC.NotifySkillModelStopLink stopMsg = buildLinkStopMsg(model.uniqueId);
            byte[] payload = stopMsg.toByteArray();
            for (var e : playerVisibleObjGuids.entrySet()) {
                long watcherGuid = e.getKey();
                Set<Long> visible = e.getValue();
                if (watcherGuid <= 0 || visible == null) {
                    continue;
                }
                if (removeVisibleObjectForWatcher(watcherGuid, linkObjGuid, visible)) {
                    session.getBattleUnicastOutboundInternal().sendToUser(
                            watcherGuid,
                            GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelStopLink_VALUE,
                            payload);
                }
            }
        }

        return true;
    }

    private void seedLinkToCurrentWatchers(LinkSightModel model) {
        if (model == null || model.targetGuid <= 0) {
            return;
        }
        if (session.getBattleUnicastOutboundInternal() == null) {
            return;
        }

        Set<Long> watchers = getWatchersByVisibleObject(model.targetGuid);
        if (watchers.isEmpty()) {
            return;
        }

        GSToGC.NotifySkillModelStartLink msg = buildLinkStartMsg(model);
        byte[] payload = msg.toByteArray();
        for (Long w : watchers) {
            long watcherGuid = w != null ? w : 0L;
            if (watcherGuid <= 0) {
                continue;
            }
            Set<Long> visible = playerVisibleObjGuids.computeIfAbsent(watcherGuid, k -> new HashSet<>());
            if (addVisibleObjectForWatcher(watcherGuid, model.linkObjGuid, visible)) {
                session.getBattleUnicastOutboundInternal().sendToUser(
                        watcherGuid,
                        GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelStartLink_VALUE,
                        payload);
            }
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

    private GSToGC.NotifySkillModelStartLink buildLinkStartMsg(LinkSightModel m) {
        GSToGC.NotifySkillModelStartLink.Builder b = GSToGC.NotifySkillModelStartLink.newBuilder()
                .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelStartLink)
                .setEffectid(m.effectId)
                .setUniqueid(m.uniqueId)
                .setTargetguid(m.targetGuid);

        if (m.useCasterPosAsStartPoint) {
            b.setGuid(m.casterGuid);
        } else if (m.beginPos != null) {
            b.setBeginpos(GSToGC.Pos.newBuilder()
                    .setX((int) Math.round(m.beginPos.getX()))
                    .setZ((int) Math.round(m.beginPos.getZ()))
                    .build());
        } else {
            b.setGuid(m.casterGuid);
        }

        return b.build();
    }

    private GSToGC.NotifySkillModelStopLink buildLinkStopMsg(int uniqueId) {
        return GSToGC.NotifySkillModelStopLink.newBuilder()
                .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelStopLink)
                .setUniqueid(uniqueId)
                .build();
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

    private record VirtualKey(VirtualCategory category, long ownerObjGuid, int uniqueId, int scopedSightGroup) {
    }

    private static final class VirtualSightModel {
        final long objGuid;
        final VirtualCategory category;
        final long ownerObjGuid;
        final int typeId;
        final int uniqueId;
        final Position pos;

        /** 非空表示该虚拟对象仅属于某个 SPECIAL sight 容器。 */
        final com.gzc.just.play.last.war.sceneserver.sight.cssight.SightKey scopedSightKey;

        private VirtualSightModel(long objGuid,
                                  VirtualCategory category,
                                  long ownerObjGuid,
                                  int typeId,
                                  int uniqueId,
                                  Position pos,
                                  com.gzc.just.play.last.war.sceneserver.sight.cssight.SightKey scopedSightKey) {
            this.objGuid = objGuid;
            this.category = category;
            this.ownerObjGuid = ownerObjGuid;
            this.typeId = typeId;
            this.uniqueId = uniqueId;
            this.pos = pos;
            this.scopedSightKey = scopedSightKey;
        }
    }


    public long registerOrUpdateTrapModel(long ownerObjGuid, int trapId, int uniqueId, Position pos) {
        return registerOrUpdateVirtualModel(VirtualCategory.TRAP, ownerObjGuid, trapId, uniqueId, pos, null);
    }


    public boolean unregisterTrapModel(long ownerObjGuid, int uniqueId) {
        return unregisterVirtualModel(VirtualCategory.TRAP, ownerObjGuid, uniqueId, /*scopedSightGroup=*/0);
    }


    public long registerOrUpdatePrivateEffectModel(long ownerObjGuid, int effectId, int uniqueId, Position pos) {
        return registerOrUpdateVirtualModel(VirtualCategory.PRIVATE_EFFECT, ownerObjGuid, effectId, uniqueId, pos, null);
    }


    public boolean unregisterPrivateEffectModel(long ownerObjGuid, int uniqueId) {
        return unregisterVirtualModel(VirtualCategory.PRIVATE_EFFECT, ownerObjGuid, uniqueId, /*scopedSightGroup=*/0);
    }


    public long registerOrUpdateLevelObjectModel(int objectId, int uniqueId, Position pos) {
        // LEVEL_OBJECT 不强制要求 owner。
        return registerOrUpdateVirtualModel(VirtualCategory.LEVEL_OBJECT, /*ownerObjGuid=*/0L, objectId, uniqueId, pos, null);
    }

    /**
     * 非 CAMP/OB 的专用 sightKey 场景：把 LEVEL_OBJECT 绑定到 SPECIAL sight 容器。
     */
    public long registerOrUpdateSpecialLevelObjectModel(int specialGroup, int objectId, int uniqueId, Position pos) {
        if (specialGroup <= 0) {
            return 0L;
        }
        com.gzc.just.play.last.war.sceneserver.sight.cssight.SightKey key =
                new com.gzc.just.play.last.war.sceneserver.sight.cssight.SightKey(
                        com.gzc.just.play.last.war.sceneserver.sight.cssight.SightType.SPECIAL,
                        specialGroup);
        return registerOrUpdateVirtualModel(VirtualCategory.LEVEL_OBJECT, /*ownerObjGuid=*/0L, objectId, uniqueId, pos, key);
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
                                              com.gzc.just.play.last.war.sceneserver.sight.cssight.SightKey scopedSightKey) {
        if (category == null || uniqueId <= 0 || pos == null) {
            return 0L;
        }
        if ((category == VirtualCategory.TRAP || category == VirtualCategory.PRIVATE_EFFECT) && ownerObjGuid <= 0) {
            return 0L;
        }

        int scopedGroup = (scopedSightKey != null) ? scopedSightKey.getGroup() : 0;
        VirtualKey key = new VirtualKey(category, ownerObjGuid, uniqueId, scopedGroup);
        long objGuid = virtualKeyToObjGuid.computeIfAbsent(key, k -> virtualObjGuidSeq.getAndDecrement());

        VirtualSightModel model = new VirtualSightModel(objGuid, category, ownerObjGuid, typeId, uniqueId, pos, scopedSightKey);
        VirtualSightModel prev = virtualObjGuidToModel.put(objGuid, model);
        VirtualSightObject sightObject = new VirtualSightObject(
                objGuid,
                VirtualSightObject.Category.valueOf(category.name()),
                ownerObjGuid,
                typeId,
                uniqueId,
                pos,
                scopedSightKey);
        sightRegistryCenter.registerObject(sightObject);

        // 对齐 C++ AddSightObject：新对象加入时尽量让 owner 能立即定向发送（不等下一次 tick）。
        if (prev == null) {
            seedVirtualVisibility(model);
        }

        return objGuid;

    }


    private void seedVirtualVisibility(VirtualSightModel model) {
        if (model == null || model.objGuid <= 0) {
            return;
        }

        // LEVEL_OBJECT：
        // - 全局对象：对所有 watcher 恒可见
        // - SPECIAL 分组对象：仅对匹配专用 sightKey 的 watcher 可见
        if (model.category == VirtualCategory.LEVEL_OBJECT) {
            var playerToHero = session.getPlayerRegistry() != null ? session.getPlayerRegistry().getPlayerToHeroObjGuidMap() : null;
            if (playerToHero != null && !playerToHero.isEmpty()) {
                for (Long wg : playerToHero.keySet()) {
                    long watcherGuid = (wg != null) ? wg : 0L;
                    if (!isWatcherEligibleForAoi(watcherGuid)) {
                        continue;
                    }

                    if (model.scopedSightKey != null) {
                        com.gzc.just.play.last.war.sceneserver.sight.cssight.SightKey wk = watcherSightOverrides.get(watcherGuid);
                        if (wk == null || !wk.equals(model.scopedSightKey)) {
                            continue;
                        }
                    }

                    Set<Long> visible = playerVisibleObjGuids.computeIfAbsent(watcherGuid, k -> new HashSet<>());
                    if (addVisibleObjectForWatcher(watcherGuid, model.objGuid, visible)) {
                    }

                }
            }
            return;
        }


        // owner-only：把对象先 seed 到 owner 的 visible 集合里。
        if (model.category == VirtualCategory.TRAP || model.category == VirtualCategory.PRIVATE_EFFECT) {
            Long playerGuid = session.resolvePlayerGuidByHeroObjGuid(model.ownerObjGuid);
            if (playerGuid != null && isWatcherEligibleForAoi(playerGuid)) {
                Set<Long> visible = playerVisibleObjGuids.computeIfAbsent(playerGuid, k -> new HashSet<>());
                addVisibleObjectForWatcher(playerGuid, model.objGuid, visible);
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

        virtualObjGuidToModel.remove(objGuid);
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


        if (session.getBattleUnicastOutboundInternal() == null || objGuids == null || objGuids.isEmpty()) {
            return;
        }

        ArrayList<Long> unitIds = new ArrayList<>();
        ArrayList<Long> rangeIds = new ArrayList<>();
        ArrayList<Long> linkIds = new ArrayList<>();
        for (Long id : objGuids) {
            if (id == null || id <= 0) {
                continue;
            }
            if (rangeObjGuidToModel.containsKey(id)) {
                rangeIds.add(id);
            } else if (linkObjGuidToModel.containsKey(id)) {
                linkIds.add(id);
            } else {
                unitIds.add(id);
            }
        }

        // Range/场域：离开视野时按 Disappear 发送 RangeEnd（对齐 C++ OnDisappearInSight）。
        if (!rangeIds.isEmpty()) {
            for (Long rid : rangeIds) {
                long rangeObjGuid = rid != null ? rid : 0L;
                if (rangeObjGuid <= 0) {
                    continue;
                }
                RangeSightModel m = rangeObjGuidToModel.get(rangeObjGuid);
                if (m == null) {
                    continue;
                }
                GSToGC.RangeEffectEnd endMsg = buildRangeEndMsg(m.casterGuid, m.uniqueId);
                session.getBattleUnicastOutboundInternal().sendToUser(
                        playerGuid,
                        GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelRangeEnd_VALUE,
                        endMsg.toByteArray());
            }
        }

        // Link：离开视野时发送 StopLink（对齐 C++ Link.OnDisappearInSight）。
        if (!linkIds.isEmpty()) {
            for (Long lid : linkIds) {
                long linkObjGuid = lid != null ? lid : 0L;
                if (linkObjGuid <= 0) {
                    continue;
                }
                LinkSightModel m = linkObjGuidToModel.get(linkObjGuid);
                if (m == null) {
                    continue;
                }
                GSToGC.NotifySkillModelStopLink stopMsg = buildLinkStopMsg(m.uniqueId);
                session.getBattleUnicastOutboundInternal().sendToUser(
                        playerGuid,
                        GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelStopLink_VALUE,
                        stopMsg.toByteArray());
            }
        }

        if (unitIds.isEmpty()) {
            return;
        }


        // 对齐 C++：childSightObject（buff 等）在父对象 Disappear 前先 Disappear。
        if (units != null) {
            for (Long id : unitIds) {
                if (id == null || id <= 0) {
                    continue;
                }
                GameUnit u = units.get(id);
                if (u == null) {
                    continue;
                }
                sendBuffSnapshotForUnit(playerGuid, u, /*state=*/1);
            }
        }

        // 对齐 C++ ChildSightObject `CSSPassiveSkill::OnDisappearInSight`：
        // unit 离开 watcher 视野时，需为该 unit 身上所有 hasStartEffect=true 被动技能
        // 发送 NotifyPassitiveSkillUnLoad(83)（child 在 parent 之前 disappear）。
        if (units != null) {
            for (Long id : unitIds) {
                if (id == null || id <= 0) {
                    continue;
                }
                GameUnit u = units.get(id);
                if (u == null) {
                    continue;
                }
                session.sendPassiveSkillUnloadToWatcher(playerGuid, u);
            }
        }

        GSToGC.DisappearInfo.Builder b = GSToGC.DisappearInfo.newBuilder()
                .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectDisappear);
        for (Long id : unitIds) {
            if (id != null && id > 0) {
                b.addGuid(id);
            }
        }
        GSToGC.DisappearInfo msg = b.build();
        if (msg.getGuidCount() <= 0) {
            return;
        }
        session.getBattleUnicastOutboundInternal().sendToUser(
                playerGuid,
                GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectDisappear_VALUE,
                msg.toByteArray());
    }



    private void sendAppear(long playerGuid, List<Long> objGuids, ConcurrentHashMap<Long, GameUnit> units) {
        sendAppear(playerGuid, objGuids, units, /*includeSummonLifeSnapshot=*/true);
    }

    private void sendAppear(long playerGuid,
                            List<Long> objGuids,
                            ConcurrentHashMap<Long, GameUnit> units,
                            boolean includeSummonLifeSnapshot) {
        if (session.getBattleUnicastOutboundInternal() == null || objGuids == null || objGuids.isEmpty()) {
            return;
        }

        ArrayList<Long> unitIds = new ArrayList<>();
        ArrayList<Long> rangeIds = new ArrayList<>();
        ArrayList<Long> linkIds = new ArrayList<>();
        for (Long id : objGuids) {
            if (id == null || id <= 0) {
                continue;
            }
            if (rangeObjGuidToModel.containsKey(id)) {
                rangeIds.add(id);
            } else if (linkObjGuidToModel.containsKey(id)) {
                linkIds.add(id);
            } else {
                unitIds.add(id);
            }
        }

        // Range/场域：进入视野时发送 RangeEffect（对齐 C++ OnAppearInSight）。
        if (!rangeIds.isEmpty()) {
            for (Long rid : rangeIds) {
                long rangeObjGuid = rid != null ? rid : 0L;
                if (rangeObjGuid <= 0) {
                    continue;
                }
                RangeSightModel m = rangeObjGuidToModel.get(rangeObjGuid);
                if (m == null) {
                    continue;
                }
                GSToGC.RangeEffect msg = buildRangeMsg(m);
                session.getBattleUnicastOutboundInternal().sendToUser(
                        playerGuid,
                        GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelRange_VALUE,
                        msg.toByteArray());
            }
        }

        // Link：进入视野时发送 StartLink（对齐 C++ Link.OnAppearInSight）。
        if (!linkIds.isEmpty()) {
            for (Long lid : linkIds) {
                long linkObjGuid = lid != null ? lid : 0L;
                if (linkObjGuid <= 0) {
                    continue;
                }
                LinkSightModel m = linkObjGuidToModel.get(linkObjGuid);
                if (m == null) {
                    continue;
                }
                GSToGC.NotifySkillModelStartLink msg = buildLinkStartMsg(m);
                session.getBattleUnicastOutboundInternal().sendToUser(
                        playerGuid,
                        GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelStartLink_VALUE,
                        msg.toByteArray());
            }
        }

        if (unitIds.isEmpty()) {
            return;
        }

        GSToGC.GOAppear.Builder b = GSToGC.GOAppear.newBuilder()
                .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectAppear);

        for (Long id : unitIds) {
            if (id == null || id <= 0) {
                continue;
            }
            GameUnit u = units.get(id);
            if (u == null) {
                continue;
            }

            int x = (int) Math.round(u.getPosX());
            int z = (int) Math.round(u.getPosZ());
            int angle = BattleMath.calcAngleDeg(u.getDirection());

            GSToGC.ObjType objType = u.isHero() ? GSToGC.ObjType.ObjType_Hero : GSToGC.ObjType.ObjType_NPC;
            int objTypeId = 0;
            if (u instanceof com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero) {
                objTypeId = ((com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero) u).getHeroTypeId();
            } else if (u instanceof com.gzc.just.play.last.war.sceneserver.gameobject.unit.NPC) {
                objTypeId = ((com.gzc.just.play.last.war.sceneserver.gameobject.unit.NPC) u).getNpcTypeId();
            }

            b.addInfo(GSToGC.GOAppear.AppearInfo.newBuilder()
                    .setMasterguid(u.getMasterGuid())
                    .setObjguid(u.getObjectId())
                    .setCamp(u.getCamp() != null ? u.getCamp().getCode() : 0)
                    .setPos(GSToGC.Pos.newBuilder().setX(x).setZ(z).build())
                    .setDir(GSToGC.Dir.newBuilder().setAngle(angle).build())
                    .setHp(Math.max(0, u.getCurrentHealth()))
                    .setMp(Math.max(0, u.getCurrentMana()))
                    .setObjType(objType)
                    .setObjTypeId(objTypeId)
                    .build());
        }

        GSToGC.GOAppear msg = b.build();
        if (msg.getInfoCount() <= 0) {
            return;
        }
        session.getBattleUnicastOutboundInternal().sendToUser(
                playerGuid,
                GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectAppear_VALUE,
                msg.toByteArray());

        // 对齐 C++ ChildSightObject：对象进入视野后，把其当前 buff 快照补发给该 watcher。
        for (Long id : unitIds) {
            if (id == null || id <= 0) {
                continue;
            }
            GameUnit u = units.get(id);
            if (u == null) {
                continue;
            }
            sendBuffSnapshotForUnit(playerGuid, u, /*state=*/0);
        }

        // 对齐 C++ `CSSHero::OnAppearInSight`：英雄刚进入视野时，需要补发当前 HeroInfo。
        for (Long id : unitIds) {
            if (id == null || id <= 0) {
                continue;
            }
            GameUnit u = units.get(id);
            if (u == null) {
                continue;
            }
            session.sendHeroInfoSnapshotToWatcher(playerGuid, u);
        }

        // 对齐 C++ 召唤物附加快照：新 watcher / 晚进入视野时补发当前寿命；出生路径复用既有广播，避免重复下发。
        if (includeSummonLifeSnapshot) {
            for (Long id : unitIds) {
                if (id == null || id <= 0) {
                    continue;
                }
                GameUnit u = units.get(id);
                if (u == null) {
                    continue;
                }
                session.sendSummonLifeSnapshotToWatcher(playerGuid, u, lastTickNowMillis);
            }
        }

        // 对齐 C++ SyncState：对象刚进入视野时，需要补发其“当前动作状态”（尤其是 Dead/Reliving）。
        for (Long id : unitIds) {
            if (id == null || id <= 0) {
                continue;
            }
            GameUnit u = units.get(id);
            if (u == null) {
                continue;
            }
            session.sendStateSnapshotToWatcher(playerGuid, u);
        }

        // 对齐 C++ `CheckGUnitNPCICO`：祭坛建筑刚进入视野时，需要补发当前头顶 icon 快照。
        for (Long id : unitIds) {
            if (id == null || id <= 0) {
                continue;
            }
            GameUnit u = units.get(id);
            if (u == null) {
                continue;
            }
            session.sendAltarIconSnapshotToWatcher(playerGuid, u);
        }

        // 对齐 C++ ChildSightObject `CSSPassiveSkill::OnAppearInSight`：
        // unit 刚进入 watcher 视野时，需要补发该 unit 身上所有 hasStartEffect=true 被动技能的
        // NotifyPassitiveSkillLoad(82)，确保迟到的 watcher 也能看到已存在的被动技能视觉效果。
        for (Long id : unitIds) {
            if (id == null || id <= 0) {
                continue;
            }
            GameUnit u = units.get(id);
            if (u == null) {
                continue;
            }
            session.sendPassiveSkillSnapshotToWatcher(playerGuid, u);
        }
    }



    private void sendBuffSnapshotForUnit(long playerGuid, GameUnit unit, int state) {
        if (playerGuid <= 0 || unit == null || session.getBattleUnicastOutboundInternal() == null) {
            return;
        }
        var bm = unit.getBuffManager();
        if (bm == null) {
            return;
        }

        long nowMillis = lastTickNowMillis;

        for (var buff : bm.getAllBuffs()) {
            if (buff == null || buff.getEffectConfig() == null) {
                continue;
            }
            int effectId = buff.getEffectConfig().getEffectId();
            if (effectId <= 0) {
                continue;
            }

            long casterGuid = (buff.getCaster() != null) ? buff.getCaster().getObjectId() : 0L;
            int remainMs = (state == 0) ? buff.getRemainingTimeMsInt(nowMillis) : 0;

            GSToGC.BuffEffect msg = GSToGC.BuffEffect.newBuilder()
                    .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelBufEffect)
                    .setGuid(casterGuid)
                    .setEffectid(effectId)
                    .setUniqueid(buff.getBuffId())
                    .setTarguid(unit.getObjectId())
                    .setTime(Math.max(0, remainMs))
                    .setState(state)
                    .build();

            session.getBattleUnicastOutboundInternal().sendToUser(
                    playerGuid,
                    GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelBufEffect_VALUE,
                    msg.toByteArray());
        }
    }

}
