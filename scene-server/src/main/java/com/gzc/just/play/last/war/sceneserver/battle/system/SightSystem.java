package com.gzc.just.play.last.war.sceneserver.battle.system;

import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.util.BattleMath;
import com.gzc.just.play.last.war.sceneserver.config.EffectConfig;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.sight.cssight.CssSightMgr;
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


/**
 * AOI/视野系统：负责可见集合增量 diff，输出 Appear/Disappear 事件，以及按“可见 watcher”定向发送。
 */
public class SightSystem {

    private static boolean hasStealthBuff(GameUnit unit) {
        if (unit == null) {
            return false;
        }
        var bm = unit.getBuffManager();
        return bm != null && bm.hasBuffType(EffectConfig.BuffType.STEALTH);
    }


    private static final long SIGHT_SYNC_INTERVAL_MS = 200;
    /** 对齐 C++：500ms 一次全量更新；非全量 tick 仅更新敏感对象（降低 O(players*units) 的压力）。 */
    private static final long SIGHT_FULL_UPDATE_INTERVAL_MS = 500;
    private static final double DEFAULT_SIGHT_RANGE = 35.0;

    private final BattleSession session;

    /** playerGuid -> 当前已“出现在客户端”的 objguid 集合（用于增量 diff）。 */
    private final ConcurrentHashMap<Long, Set<Long>> playerVisibleObjGuids = new ConcurrentHashMap<>();

    /** 对齐 C++ CSSightMgr 的视野系统（多Sight/child/敏感对象更新骨架）。 */
    private final CssSightMgr cssSightMgr = new CssSightMgr();

    private volatile long lastSightSyncMillis = 0;
    private volatile long lastSightFullUpdateMillis = 0;

    /** 最近一次 tick 的时间戳（用于 Appear/Disappear 时发送 buff 剩余时间）。 */
    private volatile long lastTickNowMillis = 0;


    public SightSystem(BattleSession session) {
        this.session = session;
    }

    public void onPlayerRemoved(long playerGuid) {
        if (playerGuid > 0) {
            playerVisibleObjGuids.remove(playerGuid);
        }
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
        final ArrayList<Long> watcherSnapshot = new ArrayList<>(playerToHeroObjGuid.keySet());
        final ArrayList<Long> objSnapshot = new ArrayList<>(units.keySet());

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
                return u != null ? u.getPosX() : 0.0;
            }

            @Override
            public double getZ(long objGuid) {
                GameUnit u = units.get(objGuid);
                return u != null ? u.getPosZ() : 0.0;
            }

            @Override
            public boolean isVisible(long objGuid) {
                GameUnit u = units.get(objGuid);
                return u != null && u.isVisible();
            }

            @Override
            public boolean isInvisible(long watcherGuid, long objGuid) {
                GameUnit target = units.get(objGuid);
                if (target == null) {
                    return false;
                }
                if (!hasStealthBuff(target)) {
                    return false;
                }

                // 隐身默认只对“敌方”生效（对齐 StatusType.INVISIBILITY 的描述）。
                long observerObjGuid = playerToHeroObjGuid.getOrDefault(watcherGuid, 0L);
                if (observerObjGuid <= 0) {
                    return false;
                }
                GameUnit observer = units.get(observerObjGuid);
                if (observer == null) {
                    return false;
                }

                GameObjectCamp oc = observer.getCamp();
                GameObjectCamp tc = target.getCamp();
                if (oc == null || tc == null) {
                    return false;
                }
                return GameObjectCamp.isEnemy(oc, tc);
            }

            @Override
            public boolean isInSightContainer(com.gzc.just.play.last.war.sceneserver.sight.cssight.SightKey sightKey, long objGuid) {
                if (sightKey == null) {
                    return false;
                }
                if (sightKey.getType() != com.gzc.just.play.last.war.sceneserver.sight.cssight.SightType.CAMP) {
                    return false;
                }
                GameUnit target = units.get(objGuid);
                if (target == null) {
                    return false;
                }
                GameObjectCamp tc = target.getCamp();
                return tc != null && tc.getCode() == sightKey.getGroup();
            }

            @Override
            public double getLightRange(long lightObjGuid) {
                GameUnit u = units.get(lightObjGuid);
                if (u == null) {
                    return 0.0;
                }
                // 对齐 C++：死亡/不可见的单位不再提供视野。
                if (u.isDead() || !u.isVisible()) {
                    return 0.0;
                }
                return SightSystem.this.getSightRange(u);
            }

            @Override
            public boolean isAlwaysVisibleToWatcher(long watcherGuid, long objGuid) {
                long observerObjGuid = playerToHeroObjGuid.getOrDefault(watcherGuid, 0L);
                if (observerObjGuid <= 0) {
                    return false;
                }
                GameUnit observer = units.get(observerObjGuid);
                GameUnit target = units.get(objGuid);
                if (observer == null || target == null) {
                    return false;
                }

                GameObjectCamp oc = observer.getCamp();
                GameObjectCamp tc = target.getCamp();
                return GameObjectCamp.isAlly(oc, tc);
            }



            @Override
            public boolean isSensitive(long objGuid) {

                GameUnit u = units.get(objGuid);
                if (u == null) {
                    return false;
                }
                // 对齐 C++：Hero 等“需要高频刷位置/状态”的对象先归为 Sensitive。
                // 额外：隐身状态变化也需要更快生效，避免等到 500ms fullUpdate。
                return u.isHero() || u.isMoving() || hasStealthBuff(u);
            }

        };

        CssSightMgr.EventSink sink = new CssSightMgr.EventSink() {
            @Override
            public void onAppear(long watcherGuid, List<Long> objGuids) {
                sendAppear(watcherGuid, objGuids, units);
            }

            @Override
            public void onDisappear(long watcherGuid, List<Long> objGuids) {
                sendDisappear(watcherGuid, objGuids, units);
            }

        };

        // 对齐 C++：500ms 全量 diff，其余 tick 仅更新敏感对象。
        boolean fullUpdate = (nowMillis - lastSightFullUpdateMillis) >= SIGHT_FULL_UPDATE_INTERVAL_MS;
        if (fullUpdate) {
            lastSightFullUpdateMillis = nowMillis;
        }
        cssSightMgr.tick(nowMillis, fullUpdate, watcherSource, objectSource, sink);
    }

    public void onUnitRemoved(long objGuid) {
        if (objGuid <= 0) {
            return;
        }

        // 对齐 C++：如果该对象有 childSightObject，则 child 也随父对象一起消失。
        Set<Long> childSnapshot = cssSightMgr.getChildrenSnapshot(objGuid);
        if (childSnapshot != null && !childSnapshot.isEmpty()) {
            for (Long c : childSnapshot) {
                if (c != null && c > 0) {
                    cssSightMgr.unbindChild(c);
                }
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
                    if (c != null && visible.remove(c)) {
                        cssSightMgr.onExternalVisibilityRemoved(playerGuid, c);
                        toSend.add(c);
                    }
                }
            }

            if (visible.remove(objGuid)) {
                cssSightMgr.onExternalVisibilityRemoved(playerGuid, objGuid);
                toSend.add(objGuid);
            }

            if (!toSend.isEmpty()) {
                sendDisappear(playerGuid, toSend, null);

            }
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

                // 隐身：对敌方不可见
                if (hasStealthBuff(unit)) {
                    GameObjectCamp oc = observer.getCamp();
                    GameObjectCamp tc = unit.getCamp();
                    if (oc != null && tc != null && GameObjectCamp.isEnemy(oc, tc)) {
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

            if (current.add(objGuid)) {
                cssSightMgr.onExternalVisibilityAdded(playerGuid, objGuid);
                sendAppear(playerGuid, single, units);
            }
        }
    }

    public void bindChildSightObject(long parentObjGuid, long childObjGuid, ConcurrentHashMap<Long, GameUnit> units) {
        if (parentObjGuid <= 0 || childObjGuid <= 0) {
            return;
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
            if (visible.add(childObjGuid)) {
                cssSightMgr.onExternalVisibilityAdded(watcherGuid, childObjGuid);
                if (session.getBattleUnicastOutboundInternal() != null && units != null) {
                    sendAppear(watcherGuid, single, units);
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

        // 预构建 camp -> lights（对齐 CAMP sight 的“多 light 并集”语义：同阵营 watcher 共享所有友方英雄视野）。
        Map<GameObjectCamp, List<Long>> campToLights = new HashMap<>();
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
            campToLights.computeIfAbsent(camp, k -> new ArrayList<>()).add(heroGuid);
        }

        double px = pos.getX();
        double pz = pos.getZ();

        HashSet<Long> out = new HashSet<>();
        for (var e : playerToHero.entrySet()) {
            long playerGuid = e.getKey() != null ? e.getKey() : 0L;
            if (playerGuid <= 0) {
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
                List<Long> lights = campToLights.get(camp);
                if (lights != null && !lights.isEmpty()) {
                    for (Long lightGuid : lights) {
                        if (lightGuid == null || lightGuid <= 0) {
                            continue;
                        }
                        GameUnit light = units.get(lightGuid);
                        if (light == null) {
                            continue;
                        }
                        double r = getSightRange(light);
                        if (r <= 0) {
                            continue;
                        }
                        double dx = px - light.getPosX();
                        double dz = pz - light.getPosZ();
                        if ((dx * dx + dz * dz) <= (r * r)) {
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

    private void sendDisappear(long playerGuid, List<Long> objGuids, ConcurrentHashMap<Long, GameUnit> units) {
        if (session.getBattleUnicastOutboundInternal() == null || objGuids == null || objGuids.isEmpty()) {
            return;
        }

        // 对齐 C++：childSightObject（buff 等）在父对象 Disappear 前先 Disappear。
        if (units != null) {
            for (Long id : objGuids) {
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

        GSToGC.DisappearInfo.Builder b = GSToGC.DisappearInfo.newBuilder()
                .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectDisappear);
        for (Long id : objGuids) {
            if (id != null && id > 0) {
                b.addGuid(id);
            }
        }
        GSToGC.DisappearInfo msg = b.build();
        session.getBattleUnicastOutboundInternal().sendToUser(playerGuid, GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectDisappear_VALUE, msg.toByteArray());
    }


    private void sendAppear(long playerGuid, List<Long> objGuids, ConcurrentHashMap<Long, GameUnit> units) {
        if (session.getBattleUnicastOutboundInternal() == null || objGuids == null || objGuids.isEmpty()) {
            return;
        }
        GSToGC.GOAppear.Builder b = GSToGC.GOAppear.newBuilder()
                .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectAppear);

        for (Long id : objGuids) {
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
        session.getBattleUnicastOutboundInternal().sendToUser(playerGuid, GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectAppear_VALUE, msg.toByteArray());

        // 对齐 C++ ChildSightObject：对象进入视野后，把其当前 buff 快照补发给该 watcher。
        for (Long id : objGuids) {
            if (id == null || id <= 0) {
                continue;
            }
            GameUnit u = units.get(id);
            if (u == null) {
                continue;
            }
            sendBuffSnapshotForUnit(playerGuid, u, /*state=*/0);
        }

        // 对齐 C++ SyncState：对象刚进入视野时，需要补发其“当前动作状态”（尤其是 Dead/Reliving）。
        for (Long id : objGuids) {
            if (id == null || id <= 0) {
                continue;
            }
            GameUnit u = units.get(id);
            if (u == null) {
                continue;
            }
            session.sendStateSnapshotToWatcher(playerGuid, u);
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
