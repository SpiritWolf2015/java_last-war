package com.gzc.just.play.last.war.sceneserver.process;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import javax.inject.Inject;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.common.layer.process.ProcessService;
import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;
import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleMathService;
import com.gzc.just.play.last.war.sceneserver.battle.system.SightNotifyTargetAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleOutboundGateway;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameObjectAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.NpcAccess;
import com.gzc.just.play.last.war.sceneserver.buff.BuffInstance;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectType;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.NPC;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillConfig;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillInstance;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameUnitQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessHeroQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessNpcQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessPassiveSkillConfigQueryDao;
import com.gzc.just.play.last.war.sceneserver.sight.cssight.SightMsgType;
import com.gzc.just.play.last.war.sceneserver.sight.object.LinkSightObject;
import com.gzc.just.play.last.war.sceneserver.sight.object.RangeSightObject;

/**
 * 视野通知服务：承接 Unit / Range / Link 进入/离开视野时的协议拼装与发送，
 * 让对象出口与 `SightSystem` 共用同一套通知实现。
 */
@BattleScope
public final class SightNotifyService implements ProcessService, SightNotifyAccess {

    /** 纯函数服务 / dao，由编译期图注入。 */
    private final BattleMathService battleMathService;

    /** 场景对象读写窄接口，由编译期图注入。 */
    private final GameObjectAccess gameObjectAccess;

    /** Hero pojo 的 dao 具名查询入口，由编译期图注入。 */
    private final ProcessHeroQueryDao processHeroQueryDao;

    /** GameUnit 运行态查询 dao，由编译期图注入。 */
    private final ProcessGameUnitQueryDao processGameUnitQueryDao;

    /** NPC 就近业务规则窄接口，由编译期图注入。 */
    private final NpcAccess npcAccess;

    private static final Logger LOGGER = LoggerFactory.getLogger(SightNotifyService.class);

    private final ProcessNpcQueryDao processNpcQueryDao;

    /** 被动技能配置 pojo 的 dao 具名查询入口，由编译期图注入。 */
    private final ProcessPassiveSkillConfigQueryDao processPassiveSkillConfigQueryDao;

    private final BattleOutboundGateway outbound;

    private final SightNotifyTargetAccess sightSystem;

    @Inject
    public SightNotifyService(BattleOutboundGateway outbound, SightNotifyTargetAccess sightSystem,
        ProcessNpcQueryDao processNpcQueryDao,
        ProcessPassiveSkillConfigQueryDao processPassiveSkillConfigQueryDao,
        NpcAccess npcAccess,
        ProcessGameUnitQueryDao processGameUnitQueryDao, ProcessHeroQueryDao processHeroQueryDao,
        GameObjectAccess gameObjectAccess, BattleMathService battleMathService) {
        this.battleMathService = battleMathService;
        this.gameObjectAccess = gameObjectAccess;
        this.processHeroQueryDao = processHeroQueryDao;
        this.processGameUnitQueryDao = processGameUnitQueryDao;
        this.npcAccess = npcAccess;
        this.outbound = Objects.requireNonNull(outbound, "outbound");
        this.sightSystem = sightSystem;
        this.processNpcQueryDao = processNpcQueryDao;
        this.processPassiveSkillConfigQueryDao = processPassiveSkillConfigQueryDao;
    }

    public void sendUnitAppear(long watcherGuid, GameUnit unit, long nowMillis, boolean includeSummonLifeSnapshot) {
        if (unit == null) {
            return;
        }
        ArrayList<GameUnit> single = new ArrayList<>(1);
        single.add(unit);
        sendUnitsAppear(watcherGuid, single, nowMillis, includeSummonLifeSnapshot);
    }

    public void sendUnitDisappear(long watcherGuid, GameUnit unit, long nowMillis) {
        if (unit == null) {
            return;
        }
        ArrayList<GameUnit> single = new ArrayList<>(1);
        single.add(unit);
        // 使用批量发送方法发送消失消息
        Set<Long> watcherGuids = new HashSet<>();
        watcherGuids.add(watcherGuid);
        sendUnitsDisappearToWatchers(watcherGuids, single, nowMillis, 0);
    }

    public void sendUnitsAppear(long watcherGuid,
        Collection<GameUnit> units,
        long nowMillis,
        boolean includeSummonLifeSnapshot) {
        if (!canSendToWatcher(watcherGuid) || units == null || units.isEmpty()) {
            return;
        }

        ArrayList<GameUnit> validUnits = new ArrayList<>();
        ArrayList<GameUnit> appearUnits = new ArrayList<>();
        GSToGC.GOAppear.Builder builder = GSToGC.GOAppear.newBuilder()
            .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectAppear);

        for (GameUnit unit : units) {
            if (unit == null || processGameUnitQueryDao.queryObjectId(unit) <= 0) {
                continue;
            }
            validUnits.add(unit);
            // 对齐 C++ CSSNPC::IfNotNeedSynSight（SSNPC.cpp:480/505）：建筑类 NPC 不下发 GOAppear，
            // 客户端由地图场景预置（MapObjCfg.xml 的 ReplaceID），但状态快照仍按 validUnits 下发。
            if (isSightSyncSuppressed(unit)) {
                continue;
            }
            appearUnits.add(unit);
            builder.addInfo(buildAppearInfo(unit));
        }

        GSToGC.GOAppear msg = builder.build();
        // 使用批量发送方法发送消息
        Set<Long> watcherGuids = new HashSet<>();
        watcherGuids.add(watcherGuid);
        if (msg.getInfoCount() > 0) {
            // 野怪客户端不可见排查用的结构化日志（change fix-wild-monster-client-invisible 第一步）：
            // 记录每个下发单位的 objguid / objTypeId / camp / masterguid 与目标观察者
            for (GameUnit unit : appearUnits) {
                LOGGER.debug(
                    "[SIGHT_APPEAR] watcher={}, objguid={}, objType={}, objTypeId={}, camp={}, masterguid={}, count={}",
                    watcherGuid,
                    processGameUnitQueryDao.queryObjectId(unit),
                    processGameUnitQueryDao.queryObjectType(unit) == GameObjectType.HERO ? "Hero" : "NPC",
                    resolveObjTypeId(unit),
                    processGameUnitQueryDao.queryCamp(unit) != null ? processGameUnitQueryDao.queryCamp(unit).getCode()
                        : 0,
                    processGameUnitQueryDao.queryMasterGuid(unit),
                    msg.getInfoCount());
            }
            outbound.sendMsgToWatchers(msg, GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectAppear_VALUE, watcherGuids);
        }
        sendHpMpInfoToWatchers(watcherGuids, validUnits, false);

        for (GameUnit unit : validUnits) {
            outbound.sendHeroInfoSnapshotToWatcher(watcherGuid, unit);
        }
        if (includeSummonLifeSnapshot) {
            for (GameUnit unit : validUnits) {
                outbound.sendSummonLifeSnapshotToWatcher(watcherGuid, unit, nowMillis);
            }
        }
        for (GameUnit unit : validUnits) {
            outbound.sendStateSnapshotToWatcher(watcherGuid, unit);
        }
        for (GameUnit unit : validUnits) {
            outbound.sendAltarIconSnapshotToWatcher(watcherGuid, unit);
        }
        for (GameUnit unit : validUnits) {
            sightSystem.notifyBoundChildAppearForWatcher(watcherGuid, processGameUnitQueryDao.queryObjectId(unit));
        }

    }

    /**
     * 批量发送单位出现消息（对齐 C++ SendMsgToWatchersByType）。
     * 向一批观察者发送相同的单位出现消息。
     *
     * @param watcherGuids 观察者 GUID 集合
     * @param units 单位集合
     * @param nowMillis 当前时间戳（毫秒）
     * @param includeSummonLifeSnapshot 是否包含召唤物生命周期快照
     */
    public void sendUnitsAppearToWatchers(Set<Long> watcherGuids,
        Collection<GameUnit> units,
        long nowMillis,
        boolean includeSummonLifeSnapshot) {
        if (watcherGuids == null || watcherGuids.isEmpty() || units == null || units.isEmpty()) {
            return;
        }

        ArrayList<GameUnit> validUnits = new ArrayList<>();
        GSToGC.GOAppear.Builder builder = GSToGC.GOAppear.newBuilder()
            .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectAppear);

        for (GameUnit unit : units) {
            if (unit == null || processGameUnitQueryDao.queryObjectId(unit) <= 0) {
                continue;
            }
            validUnits.add(unit);
            // 对齐 C++ CSSNPC::IfNotNeedSynSight：建筑类 NPC 不下发 GOAppear
            if (isSightSyncSuppressed(unit)) {
                continue;
            }
            builder.addInfo(buildAppearInfo(unit));
        }

        GSToGC.GOAppear msg = builder.build();
        if (msg.getInfoCount() > 0) {
            // 使用批量发送方法发送消息（对齐 C++ SendMsgToWatchersByType）
            outbound.sendMsgToWatchersByType(SightMsgType.ALL, msg,
                GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectAppear_VALUE, watcherGuids, 0L);
        }
        sendHpMpInfoToWatchers(watcherGuids, validUnits, true);

        // 注意：以下快照消息仍然是逐个观察者发送的，因为它们可能包含观察者特定的信息
        for (Long watcherGuid : watcherGuids) {
            if (watcherGuid == null || watcherGuid <= 0) {
                continue;
            }
            for (GameUnit unit : validUnits) {
                outbound.sendHeroInfoSnapshotToWatcher(watcherGuid, unit);
            }
            if (includeSummonLifeSnapshot) {
                for (GameUnit unit : validUnits) {
                    outbound.sendSummonLifeSnapshotToWatcher(watcherGuid, unit, nowMillis);
                }
            }
            for (GameUnit unit : validUnits) {
                outbound.sendStateSnapshotToWatcher(watcherGuid, unit);
            }
            for (GameUnit unit : validUnits) {
                outbound.sendAltarIconSnapshotToWatcher(watcherGuid, unit);
            }
            for (GameUnit unit : validUnits) {
                sightSystem.notifyBoundChildAppearForWatcher(watcherGuid, processGameUnitQueryDao.queryObjectId(unit));
            }
        }
    }

    public void sendUnitsDisappear(long watcherGuid, Collection<GameUnit> units, long nowMillis) {
        if (!canSendToWatcher(watcherGuid) || units == null || units.isEmpty()) {
            return;
        }

        ArrayList<GameUnit> validUnits = new ArrayList<>();
        ArrayList<Long> objGuids = new ArrayList<>();
        for (GameUnit unit : units) {
            if (unit == null || processGameUnitQueryDao.queryObjectId(unit) <= 0) {
                continue;
            }
            // 对齐 C++ CSSNPC::OnDisappearInSight（SSNPC.cpp:495-503）：建筑类 NPC 直接返回
            if (isSightSyncSuppressed(unit)) {
                continue;
            }
            validUnits.add(unit);
            objGuids.add(processGameUnitQueryDao.queryObjectId(unit));
        }
        if (objGuids.isEmpty()) {
            return;
        }

        for (GameUnit unit : validUnits) {
            sightSystem.notifyBoundChildDisappearForWatcher(watcherGuid, processGameUnitQueryDao.queryObjectId(unit));
        }
        sendDisappearInfo(watcherGuid, objGuids);

    }

    /**
     * 批量发送单位消失消息（对齐 C++ SendMsgToWatchersByType）。
     * 向一批观察者发送相同的单位消失消息。
     *
     * @param watcherGuids 观察者 GUID 集合
     * @param units 单位集合
     * @param nowMillis 当前时间戳（毫秒）
     * @param delayTimeMs 延迟发送时间（毫秒），0 表示立即发送
     */
    public void sendUnitsDisappearToWatchers(Set<Long> watcherGuids, Collection<GameUnit> units, long nowMillis,
        long delayTimeMs) {
        if (watcherGuids == null || watcherGuids.isEmpty() || units == null || units.isEmpty()) {
            return;
        }

        ArrayList<GameUnit> validUnits = new ArrayList<>();
        ArrayList<Long> objGuids = new ArrayList<>();
        for (GameUnit unit : units) {
            if (unit == null || processGameUnitQueryDao.queryObjectId(unit) <= 0) {
                continue;
            }
            // 对齐 C++ CSSNPC::OnDisappearInSight（SSNPC.cpp:495-503）：建筑类 NPC 直接返回
            if (isSightSyncSuppressed(unit)) {
                continue;
            }
            validUnits.add(unit);
            objGuids.add(processGameUnitQueryDao.queryObjectId(unit));
        }
        if (objGuids.isEmpty()) {
            return;
        }

        // 注意：以下通知仍然是逐个观察者发送的，因为它们可能包含观察者特定的信息
        for (Long watcherGuid : watcherGuids) {
            if (watcherGuid == null || watcherGuid <= 0) {
                continue;
            }
            for (GameUnit unit : validUnits) {
                sightSystem.notifyBoundChildDisappearForWatcher(watcherGuid,
                    processGameUnitQueryDao.queryObjectId(unit));
            }
        }

        // 使用批量发送方法发送消失消息
        sendDisappearInfoToWatchers(watcherGuids, objGuids, delayTimeMs);
    }

    /**
     * 批量发送消失信息（对齐 C++ SendMsgToWatchers）。
     * 向一批观察者发送相同的消失信息。
     *
     * @param watcherGuids 观察者 GUID 集合
     * @param objGuids 对象 GUID 集合
     * @param delayTimeMs 延迟发送时间（毫秒），0 表示立即发送
     */
    private void sendDisappearInfoToWatchers(Set<Long> watcherGuids, Collection<Long> objGuids, long delayTimeMs) {
        if (watcherGuids == null || watcherGuids.isEmpty() || objGuids == null || objGuids.isEmpty()) {
            return;
        }

        GSToGC.DisappearInfo.Builder builder = GSToGC.DisappearInfo.newBuilder()
            .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectDisappear);
        for (Long objGuid : objGuids) {
            if (objGuid != null && objGuid > 0) {
                builder.addGuid(objGuid);
            }
        }

        GSToGC.DisappearInfo msg = builder.build();
        if (msg.getGuidCount() <= 0) {
            return;
        }

        // 使用批量发送方法发送消息（对齐 C++ SendMsgToWatchersByType）
        outbound.sendMsgToWatchersByType(SightMsgType.ALL, msg,
            GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectDisappear_VALUE, watcherGuids, delayTimeMs);
    }

    public void sendDisappearInfo(long watcherGuid, Collection<Long> objGuids) {
        if (!canSendToWatcher(watcherGuid) || objGuids == null || objGuids.isEmpty()) {
            return;
        }

        GSToGC.DisappearInfo.Builder builder = GSToGC.DisappearInfo.newBuilder()
            .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectDisappear);
        for (Long objGuid : objGuids) {
            if (objGuid != null && objGuid > 0) {
                builder.addGuid(objGuid);
            }
        }

        GSToGC.DisappearInfo msg = builder.build();
        if (msg.getGuidCount() <= 0) {
            return;
        }

        outbound.getBattleUnicastOutboundInternal().sendToUser(
            watcherGuid,
            GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectDisappear_VALUE,
            msg.toByteArray());
    }

    public void sendRangeAppear(long watcherGuid, RangeSightObject sightObject) {
        if (!canSendToWatcher(watcherGuid) || sightObject == null) {
            return;
        }
        // 使用批量发送方法发送消息
        Set<Long> watcherGuids = new HashSet<>();
        watcherGuids.add(watcherGuid);
        sendRangeAppearToWatchers(watcherGuids, sightObject);
    }

    /**
     * 批量发送 Range 出现消息（对齐 C++ SendMsgToWatchers）。
     * 向一批观察者发送相同的 Range 出现消息。
     *
     * @param watcherGuids 观察者 GUID 集合
     * @param sightObject Range 视野对象
     */
    public void sendRangeAppearToWatchers(Set<Long> watcherGuids, RangeSightObject sightObject) {
        if (watcherGuids == null || watcherGuids.isEmpty() || sightObject == null) {
            return;
        }
        GSToGC.RangeEffect msg = buildRangeMsg(sightObject);
        // 对齐 C++ SendMsgToWatchersByType
        outbound.sendMsgToWatchersByType(SightMsgType.ALL, msg,
            GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelRange_VALUE, watcherGuids, 0L);
    }

    public void sendRangeDisappear(long watcherGuid, RangeSightObject sightObject) {
        if (!canSendToWatcher(watcherGuid) || sightObject == null) {
            return;
        }
        // 使用批量发送方法发送消息
        Set<Long> watcherGuids = new HashSet<>();
        watcherGuids.add(watcherGuid);
        sendRangeDisappearToWatchers(watcherGuids, sightObject);
    }

    /**
     * 批量发送 Range 消失消息（对齐 C++ SendMsgToWatchers）。
     * 向一批观察者发送相同的 Range 消失消息。
     *
     * @param watcherGuids 观察者 GUID 集合
     * @param sightObject Range 视野对象
     */
    public void sendRangeDisappearToWatchers(Set<Long> watcherGuids, RangeSightObject sightObject) {
        if (watcherGuids == null || watcherGuids.isEmpty() || sightObject == null) {
            return;
        }
        GSToGC.RangeEffectEnd msg = buildRangeEndMsg(sightObject.getCasterGuid(), sightObject.getUniqueId());
        // 对齐 C++ SendMsgToWatchersByType
        outbound.sendMsgToWatchersByType(SightMsgType.ALL, msg,
            GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelRangeEnd_VALUE, watcherGuids, 0L);
    }

    public void sendLinkAppear(long watcherGuid, LinkSightObject sightObject) {
        if (!canSendToWatcher(watcherGuid) || sightObject == null) {
            return;
        }
        // 使用批量发送方法发送消息
        Set<Long> watcherGuids = new HashSet<>();
        watcherGuids.add(watcherGuid);
        sendLinkAppearToWatchers(watcherGuids, sightObject);
    }

    /**
     * 批量发送 Link 出现消息（对齐 C++ SendMsgToWatchers）。
     * 向一批观察者发送相同的 Link 出现消息。
     *
     * @param watcherGuids 观察者 GUID 集合
     * @param sightObject Link 视野对象
     */
    public void sendLinkAppearToWatchers(Set<Long> watcherGuids, LinkSightObject sightObject) {
        if (watcherGuids == null || watcherGuids.isEmpty() || sightObject == null) {
            return;
        }
        GSToGC.NotifySkillModelStartLink msg = buildLinkStartMsg(sightObject);
        // 对齐 C++ SendMsgToWatchersByType
        outbound.sendMsgToWatchersByType(SightMsgType.ALL, msg,
            GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelStartLink_VALUE, watcherGuids, 0L);
    }

    public void sendLinkDisappear(long watcherGuid, LinkSightObject sightObject) {
        if (!canSendToWatcher(watcherGuid) || sightObject == null) {
            return;
        }
        // 使用批量发送方法发送消息
        Set<Long> watcherGuids = new HashSet<>();
        watcherGuids.add(watcherGuid);
        sendLinkDisappearToWatchers(watcherGuids, sightObject);
    }

    /**
     * 批量发送 Link 消失消息（对齐 C++ SendMsgToWatchers）。
     * 向一批观察者发送相同的 Link 消失消息。
     *
     * @param watcherGuids 观察者 GUID 集合
     * @param sightObject Link 视野对象
     */
    public void sendLinkDisappearToWatchers(Set<Long> watcherGuids, LinkSightObject sightObject) {
        if (watcherGuids == null || watcherGuids.isEmpty() || sightObject == null) {
            return;
        }
        GSToGC.NotifySkillModelStopLink msg = buildLinkStopMsg(sightObject.getUniqueId());
        // 对齐 C++ SendMsgToWatchersByType
        outbound.sendMsgToWatchersByType(SightMsgType.ALL, msg,
            GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelStopLink_VALUE, watcherGuids, 0L);
    }

    public void sendBuffAppear(long watcherGuid, BuffInstance buff, long nowMillis) {
        if (!canSendToWatcher(watcherGuid) || buff == null) {
            return;
        }
        // 使用批量发送方法发送消息
        Set<Long> watcherGuids = new HashSet<>();
        watcherGuids.add(watcherGuid);
        sendBuffAppearToWatchers(watcherGuids, buff, nowMillis);
    }

    /**
     * 批量发送 Buff 出现消息（对齐 C++ SendMsgToWatchers）。
     * 向一批观察者发送相同的 Buff 出现消息。
     *
     * @param watcherGuids 观察者 GUID 集合
     * @param buff Buff 实例
     * @param nowMillis 当前时间戳（毫秒）
     */
    public void sendBuffAppearToWatchers(Set<Long> watcherGuids, BuffInstance buff, long nowMillis) {
        if (watcherGuids == null || watcherGuids.isEmpty() || buff == null) {
            return;
        }
        GSToGC.BuffEffect msg = buildBuffMsg(buff, nowMillis, 0);
        if (msg == null) {
            return;
        }
        // 对齐 C++ SendMsgToWatchersByType
        outbound.sendMsgToWatchersByType(SightMsgType.ALL, msg,
            GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelBufEffect_VALUE, watcherGuids, 0L);
    }

    public void sendBuffDisappear(long watcherGuid, BuffInstance buff) {
        if (!canSendToWatcher(watcherGuid) || buff == null) {
            return;
        }
        // 使用批量发送方法发送消息
        Set<Long> watcherGuids = new HashSet<>();
        watcherGuids.add(watcherGuid);
        sendBuffDisappearToWatchers(watcherGuids, buff);
    }

    /**
     * 批量发送 Buff 消失消息（对齐 C++ SendMsgToWatchers）。
     * 向一批观察者发送相同的 Buff 消失消息。
     *
     * @param watcherGuids 观察者 GUID 集合
     * @param buff Buff 实例
     */
    public void sendBuffDisappearToWatchers(Set<Long> watcherGuids, BuffInstance buff) {
        if (watcherGuids == null || watcherGuids.isEmpty() || buff == null) {
            return;
        }
        GSToGC.BuffEffect msg = buildBuffMsg(buff, 0L, 1);
        if (msg == null) {
            return;
        }
        // 对齐 C++ SendMsgToWatchersByType
        outbound.sendMsgToWatchersByType(SightMsgType.ALL, msg,
            GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelBufEffect_VALUE, watcherGuids, 0L);
    }

    public void sendPassiveAppear(long watcherGuid, PassiveSkillInstance passive) {
        if (!canSendToWatcher(watcherGuid) || passive == null) {
            return;
        }
        // 使用批量发送方法发送消息
        Set<Long> watcherGuids = new HashSet<>();
        watcherGuids.add(watcherGuid);
        sendPassiveAppearToWatchers(watcherGuids, passive);
    }

    /**
     * 批量发送 Passive 出现消息（对齐 C++ SendMsgToWatchers）。
     * 向一批观察者发送相同的 Passive 出现消息。
     *
     * @param watcherGuids 观察者 GUID 集合
     * @param passive Passive 技能实例
     */
    public void sendPassiveAppearToWatchers(Set<Long> watcherGuids, PassiveSkillInstance passive) {
        if (watcherGuids == null || watcherGuids.isEmpty() || passive == null) {
            return;
        }
        GSToGC.NotifyPassitiveSkillLoad msg = buildPassiveLoadMsg(passive);
        if (msg == null) {
            return;
        }
        // 对齐 C++ SendMsgToWatchersByType
        outbound.sendMsgToWatchersByType(SightMsgType.ALL, msg,
            GSToGC.MsgID.eMsgToGCFromGS_NotifyPassitiveSkillLoad_VALUE, watcherGuids, 0L);
    }

    public void sendPassiveDisappear(long watcherGuid, PassiveSkillInstance passive) {
        if (!canSendToWatcher(watcherGuid) || passive == null) {
            return;
        }
        // 使用批量发送方法发送消息
        Set<Long> watcherGuids = new HashSet<>();
        watcherGuids.add(watcherGuid);
        sendPassiveDisappearToWatchers(watcherGuids, passive);
    }

    /**
     * 批量发送 Passive 消失消息（对齐 C++ SendMsgToWatchers）。
     * 向一批观察者发送相同的 Passive 消失消息。
     *
     * @param watcherGuids 观察者 GUID 集合
     * @param passive Passive 技能实例
     */
    public void sendPassiveDisappearToWatchers(Set<Long> watcherGuids, PassiveSkillInstance passive) {
        if (watcherGuids == null || watcherGuids.isEmpty() || passive == null) {
            return;
        }
        GSToGC.NotifyPassitiveSkillUnLoad msg = buildPassiveUnloadMsg(passive);
        if (msg == null) {
            return;
        }
        // 对齐 C++ SendMsgToWatchersByType
        outbound.sendMsgToWatchersByType(SightMsgType.ALL, msg,
            GSToGC.MsgID.eMsgToGCFromGS_NotifyPassitiveSkillUnload_VALUE, watcherGuids, 0L);
    }

    private boolean canSendToWatcher(long watcherGuid) {
        return watcherGuid > 0 && outbound.getBattleUnicastOutboundInternal() != null;
    }

    /**
     * 视野出现/消失同步抑制判定，对齐 C++ {@code CSSNPC::IfNotNeedSynSight}
     * （{@code SSNPC.cpp:505-509}）。建筑类 NPC 由客户端地图场景预置，
     * 服务端 SHALL NOT 下发 GOAppear / DisappearInfo，但状态快照照常下发。
     *
     * @param unit 待判定的单位
     * @return 需要抑制时返回 true
     */
    private boolean isSightSyncSuppressed(GameUnit unit) {
        return unit instanceof NPC npc && npcAccess.isNotNeedSynSight(npc);
    }

    /**
     * 对齐 C++ `CSSGameUnit::SendHPMPMsg()`（`SSGameUnit.cpp:1022`）。
     * <p>
     * C++ 在 `CSSNPC::OnAppearInSight`（`SSNPC.cpp:408-413`）与 `CSSHero::OnAppearInSight`
     * （`SSHero.cpp:1809-1811`）里紧随 GOAppear 之后调用它。
     * <b>血条只能靠这条消息建起来</b>：客户端 `OnNetMsg_NotifyGameObjectAppear` 完全不读
     * `AppearInfo.hp`，`Ientity.HpMax` 只在 `OnNetMsg_NotifyHpInfo` 里由 `SetHp/SetHpMax` 赋值，
     * 而血条是 `Hp / HpMax`（`XueTiaoUI.UpdateHP`）。缺这条消息时 HpMax 恒为 0，血条就是空的。
     */
    private void sendHpMpInfoToWatchers(Set<Long> watcherGuids, List<GameUnit> units, boolean broadcastByType) {
        if (watcherGuids == null || watcherGuids.isEmpty() || units == null || units.isEmpty()) {
            return;
        }

        GSToGC.NotifyHPInfo.Builder hpBuilder = GSToGC.NotifyHPInfo.newBuilder()
            .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyHPInfo);
        GSToGC.NotifyMPInfo.Builder mpBuilder = GSToGC.NotifyMPInfo.newBuilder()
            .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyMPInfo);

        for (GameUnit unit : units) {
            if (unit == null) {
                continue;
            }
            long clientGuid = processGameUnitQueryDao.queryObjectId(unit);
            hpBuilder.addHpinfo(GSToGC.NotifyHPInfo.HPInfo.newBuilder()
                .setGuid(clientGuid)
                .setCurhp(Math.max(0, processGameUnitQueryDao.queryCurrentHealth(unit)))
                .setMaxhp(Math.max(0, processGameUnitQueryDao.queryMaxHealth(unit)))
                .build());
            mpBuilder.addMpinfo(GSToGC.NotifyMPInfo.MPInfo.newBuilder()
                .setGuid(clientGuid)
                .setCurmp(Math.max(0, processGameUnitQueryDao.queryCurrentMana(unit)))
                .setMaxmp(Math.max(0, processGameUnitQueryDao.queryMaxMana(unit)))
                .build());
        }

        if (broadcastByType) {
            outbound.sendMsgToWatchersByType(SightMsgType.ALL, hpBuilder.build(),
                GSToGC.MsgID.eMsgToGCFromGS_NotifyHPInfo_VALUE, watcherGuids, 0L);
            outbound.sendMsgToWatchersByType(SightMsgType.ALL, mpBuilder.build(),
                GSToGC.MsgID.eMsgToGCFromGS_NotifyMPInfo_VALUE, watcherGuids, 0L);
        } else {
            outbound.sendMsgToWatchers(hpBuilder.build(),
                GSToGC.MsgID.eMsgToGCFromGS_NotifyHPInfo_VALUE, watcherGuids);
            outbound.sendMsgToWatchers(mpBuilder.build(),
                GSToGC.MsgID.eMsgToGCFromGS_NotifyMPInfo_VALUE, watcherGuids);
        }
    }

    /** 取单位的对外类型 ID（英雄为 heroTypeId，NPC 为 npcTypeId），用于日志与排查。 */
    private int resolveObjTypeId(GameUnit unit) {
        if (unit instanceof Hero hero) {
            return processHeroQueryDao.queryHeroTypeId(hero);
        }
        if (unit instanceof NPC npc) {
            return processNpcQueryDao.queryNpcTypeId(npc);
        }
        return 0;
    }

    private GSToGC.GOAppear.AppearInfo buildAppearInfo(GameUnit unit) {
        int x = (int) Math.round(processGameUnitQueryDao.queryPosX(unit));
        int z = (int) Math.round(processGameUnitQueryDao.queryPosZ(unit));
        int angle = battleMathService.calcAngleRadTimes10000(gameObjectAccess.getDirection(unit));

        GSToGC.ObjType objType = processGameUnitQueryDao.queryObjectType(unit) == GameObjectType.HERO
            ? GSToGC.ObjType.ObjType_Hero
            : GSToGC.ObjType.ObjType_NPC;
        int objTypeId = 0;
        if (unit instanceof Hero) {
            objTypeId = ((Hero) unit).getHeroTypeId();
        } else if (unit instanceof NPC) {
            objTypeId = ((NPC) unit).getNpcTypeId();
        }

        return GSToGC.GOAppear.AppearInfo.newBuilder()
            .setMasterguid(processGameUnitQueryDao.queryMasterGuid(unit))
            .setObjguid(processGameUnitQueryDao.queryObjectId(unit))
            .setCamp(
                processGameUnitQueryDao.queryCamp(unit) != null ? processGameUnitQueryDao.queryCamp(unit).getCode() : 0)
            .setPos(GSToGC.Pos.newBuilder().setX(x).setZ(z).build())
            .setDir(GSToGC.Dir.newBuilder().setAngle(angle).build())
            .setHp(Math.max(0, processGameUnitQueryDao.queryCurrentHealth(unit)))
            .setMp(Math.max(0, processGameUnitQueryDao.queryCurrentMana(unit)))
            .setObjType(objType)
            .setObjTypeId(objTypeId)
            .build();
    }

    private GSToGC.RangeEffect buildRangeMsg(RangeSightObject sightObject) {
        GSToGC.RangeEffect.Builder builder = GSToGC.RangeEffect.newBuilder()
            .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelRange)
            .setGuid(sightObject.getCasterGuid())
            .setEffectid(sightObject.getEffectId())
            .setUniqueid(sightObject.getUniqueId());

        if (sightObject.getDir() != null) {
            int angle = battleMathService.calcAngleRadTimes10000(sightObject.getDir());
            builder.setDir(GSToGC.Dir.newBuilder().setAngle(angle).build());
        }
        if (sightObject.getPos() != null) {
            builder.setPos(GSToGC.Pos.newBuilder()
                .setX((int) Math.round(sightObject.getPos().getX()))
                .setZ((int) Math.round(sightObject.getPos().getZ()))
                .build());
        }
        return builder.build();
    }

    private GSToGC.RangeEffectEnd buildRangeEndMsg(long casterGuid, int uniqueId) {
        return GSToGC.RangeEffectEnd.newBuilder()
            .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelRangeEnd)
            .setGuid(casterGuid)
            .setUniqueid(uniqueId)
            .build();
    }

    private GSToGC.NotifySkillModelStartLink buildLinkStartMsg(LinkSightObject sightObject) {
        GSToGC.NotifySkillModelStartLink.Builder builder = GSToGC.NotifySkillModelStartLink.newBuilder()
            .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelStartLink)
            .setEffectid(sightObject.getEffectId())
            .setUniqueid(sightObject.getUniqueId())
            .setTargetguid(sightObject.getTargetGuid());

        if (sightObject.isUseCasterPosAsStartPoint()) {
            builder.setGuid(sightObject.getCasterGuid());
        } else if (sightObject.getBeginPos() != null) {
            builder.setBeginpos(GSToGC.Pos.newBuilder()
                .setX((int) Math.round(sightObject.getBeginPos().getX()))
                .setZ((int) Math.round(sightObject.getBeginPos().getZ()))
                .build());
        } else {
            builder.setGuid(sightObject.getCasterGuid());
        }
        return builder.build();
    }

    private GSToGC.NotifySkillModelStopLink buildLinkStopMsg(int uniqueId) {
        return GSToGC.NotifySkillModelStopLink.newBuilder()
            .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelStopLink)
            .setUniqueid(uniqueId)
            .build();
    }

    private GSToGC.BuffEffect buildBuffMsg(BuffInstance buff, long nowMillis, int state) {
        if (buff == null || buff.getEffectConfig() == null || buff.getTarget() == null) {
            return null;
        }
        // 对齐 C++ SSkillEffect_Buf.cpp:290/:312（set_effectid）：只有 CSSSkillEffect_Buf（SSkillModelBufCfg）
        // 会在视野出现/消失时下发 BuffEffect，effectid 取 m_pCfg->un32SkillModelID。
        // Java 侧 applyEffectCateToConfig 会把 Account 等非 Buf 模型也落到 EffectType.BUFF，
        // 其 skillModelID 不在客户端 SkillCfg_buff.xml 里，下发后 GetBuffInfo 返回 null，
        // RemoveBuff 访问 bi.eFlyEffectID 触发 NullReferenceException。
        if (!buff.getEffectConfig().isSkillModelBufCfg()) {
            return null;
        }
        int effectId = buff.getEffectConfig().getEffectId();
        if (effectId <= 0) {
            return null;
        }

        long casterGuid = buff.getCaster() != null ? buff.getCaster().getObjectId() : 0L;
        int remainMs = (state == 0) ? buff.getRemainingTimeMsInt(nowMillis) : 0;
        return GSToGC.BuffEffect.newBuilder()
            .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelBufEffect)
            .setGuid(casterGuid)
            .setEffectid(effectId)
            .setUniqueid(buff.getBuffId())
            .setTarguid(buff.getTarget().getObjectId())
            .setTime(Math.max(0, remainMs))
            .setState(state)
            .build();
    }

    private GSToGC.NotifyPassitiveSkillLoad buildPassiveLoadMsg(PassiveSkillInstance passive) {
        if (passive == null || passive.getOwner() == null || passive.getUniqueId() <= 0) {
            return null;
        }
        PassiveSkillConfig cfg = passive.getCfg();
        if (cfg == null || !processPassiveSkillConfigQueryDao.queryHasStartEffect(cfg)
            || processPassiveSkillConfigQueryDao.queryPassiveSkillId(cfg) <= 0) {
            return null;
        }
        return GSToGC.NotifyPassitiveSkillLoad.newBuilder()
            .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyPassitiveSkillLoad)
            .setGuid(passive.getOwner().getObjectId())
            .setSkillid(processPassiveSkillConfigQueryDao.queryPassiveSkillId(cfg))
            .setUniqueid((int) passive.getUniqueId())
            .build();
    }

    private GSToGC.NotifyPassitiveSkillUnLoad buildPassiveUnloadMsg(PassiveSkillInstance passive) {
        if (passive == null || passive.getOwner() == null || passive.getUniqueId() <= 0) {
            return null;
        }
        PassiveSkillConfig cfg = passive.getCfg();
        if (cfg == null || !processPassiveSkillConfigQueryDao.queryHasStartEffect(cfg)
            || processPassiveSkillConfigQueryDao.queryPassiveSkillId(cfg) <= 0) {
            return null;
        }
        return GSToGC.NotifyPassitiveSkillUnLoad.newBuilder()
            .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyPassitiveSkillUnload)
            .setGuid(passive.getOwner().getObjectId())
            .setSkillid(processPassiveSkillConfigQueryDao.queryPassiveSkillId(cfg))
            .setUniqueid((int) passive.getUniqueId())
            .build();
    }
}
