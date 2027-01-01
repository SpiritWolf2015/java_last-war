package com.gzc.just.play.last.war.sceneserver.battle.world;

import java.util.Objects;
import javax.inject.Inject;

import com.google.protobuf.Message;

import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.finish.BattleFinishRulesService;
import com.gzc.just.play.last.war.sceneserver.battle.finish.BattleFinishSink;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleLifecycleCoordinator;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleMapNpcManager;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleRuntimeContext;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleInfo;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleUserInfo;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleReconnectSnapshotService;
import com.gzc.just.play.last.war.sceneserver.battle.system.SightSystem;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * 本场战斗阶段上下文承载者：把进程级编排需要的本场能力收口到编译期图内组件。
 *
 * <p>由 {@code @BattleScope} 图经构造器注入同族承载者，不持有战斗根对象，
 * 不提供按 battleId 反查进程级注册表的入口；能力方法只做单行委托或逐字迁入的具名解析。
 */
@BattleScope
public class BattlePhaseContextAccessImpl implements BattlePhaseContextAccess, InBattleService {

    /** 战斗中用户信息 pojo 的具名更新入口，由编译期图注入。 */
    private final BattleUserInfoWriteDao battleUserInfoWriteDao;

    /** 生命周期总编排器：提供启动能力。 */
    private final BattleLifecycleCoordinator lifecycleCoordinator;

    /** 本场能力包。 */
    private final BattleCapabilityBundle capabilityBundle;

    /** 战斗结束规则。 */
    private final BattleFinishRulesService finishRules;

    /** 地图 NPC 管理承载者。 */
    private final BattleMapNpcManager mapNpcManager;

    /** 重连快照能力承载者。 */
    private final BattleReconnectSnapshotService reconnectSnapshotService;

    /** 单位生命周期能力承载者：提供结束出口绑定。 */
    private final BattleLifecycleAccessImpl lifecycleAccess;

    /** 出站通知能力。 */
    private final BattleOutboundGateway outboundGateway;

    /** 本场运行上下文：提供随机种子。 */
    private final BattleRuntimeContext runtimeContext;

    /** 本场单位表具名更新窄接口，由编译期图注入。 */
    private final GameUnitTableAccess gameUnitTableAccess;

    /** 本场单位运行态具名写入窄接口，由编译期图注入。 */
    private final GameUnitWriteAccess gameUnitWriteAccess;

    /** 由 Dagger 战斗对象图构造注入本场承载者。 */
    @Inject
    public BattlePhaseContextAccessImpl(BattleLifecycleCoordinator lifecycleCoordinator,
        BattleCapabilityBundle capabilityBundle,
        BattleFinishRulesService finishRules,
        BattleMapNpcManager mapNpcManager,
        BattleReconnectSnapshotService reconnectSnapshotService,
        BattleLifecycleAccessImpl lifecycleAccess,
        BattleOutboundGateway outboundGateway,
        BattleRuntimeContext runtimeContext, GameUnitTableAccess gameUnitTableAccess,
            GameUnitWriteAccess gameUnitWriteAccess, BattleUserInfoWriteDao battleUserInfoWriteDao) {
        this.battleUserInfoWriteDao = battleUserInfoWriteDao;

        this.gameUnitWriteAccess = gameUnitWriteAccess;
        this.gameUnitTableAccess = gameUnitTableAccess;
        this.lifecycleCoordinator = Objects.requireNonNull(lifecycleCoordinator, "lifecycleCoordinator");
        this.capabilityBundle = Objects.requireNonNull(capabilityBundle, "capabilityBundle");
        this.finishRules = Objects.requireNonNull(finishRules, "finishRules");
        this.mapNpcManager = Objects.requireNonNull(mapNpcManager, "mapNpcManager");
        this.reconnectSnapshotService = Objects.requireNonNull(reconnectSnapshotService, "reconnectSnapshotService");
        this.lifecycleAccess = Objects.requireNonNull(lifecycleAccess, "lifecycleAccess");
        this.outboundGateway = Objects.requireNonNull(outboundGateway, "outboundGateway");
        this.runtimeContext = Objects.requireNonNull(runtimeContext, "runtimeContext");
    }

    @Override
    public void startBattle() {
        lifecycleCoordinator.startBattle();
    }

    @Override
    public void notifyPlayerDisconnected(long playerGuid) {
        SightSystem sightSystem = capabilityBundle.getSightSystem();
        if (sightSystem != null) {
            sightSystem.onPlayerDisconnected(playerGuid);
        }
    }

    @Override
    public void sendMsgToOB(Message msg, int msgId) {
        capabilityBundle.sendMsgToOB(msg, msgId);
    }

    @Override
    public boolean hasFinishRules() {
        return finishRules != null;
    }

    @Override
    public boolean checkAllOfflineTimeout(BattleInfo battle, long now) {
        return finishRules.checkAllOfflineTimeout(battle, now);
    }

    @Override
    public void resetFinishRules() {
        finishRules.reset();
    }

    @Override
    public void bindBattleFinishSink(BattleFinishSink sink) {
        lifecycleAccess.bindBattleFinishSink(sink);
    }

    @Override
    public void loadMapConfigNpc() {
        mapNpcManager.loadMapConfigNpc();
    }

    @Override
    public long getRandomSeed() {
        return runtimeContext.getRandomSeed();
    }

    /**
     * 找败方基地的 objGUID（对齐 C++ m_BuildingBaseSet 遍历，SSBattle_MsgPoster.cpp:81-95）。
     *
     * <p>返回对外 GUID（裸 objIdx）：客户端建筑实体以 objIdx 为键（JxBlGame.cs:286-289）。
     */
    @Override
    public long resolveLoserBaseObjGuid(int winnerCamp) {
        if (winnerCamp <= 0) {
            return 0L;
        }
        if (mapNpcManager == null) {
            return 0L;
        }
        return mapNpcManager.findLoserBaseObjGuid(winnerCamp);
    }

    @Override
    public long resolveHeroObjGuid(BattleUserInfo userInfo) {
        if (userInfo == null) {
            return 0L;
        }
        if (userInfo.getHeroId() > 0) {
            return userInfo.getHeroId();
        }
        if (userInfo.getUserId() <= 0) {
            return 0L;
        }
        Long heroObjGuid = capabilityBundle.getPlayerHeroObjGuid(userInfo.getUserId());
        if (heroObjGuid == null || heroObjGuid <= 0) {
            return 0L;
        }
        battleUserInfoWriteDao.setHeroId(userInfo, heroObjGuid);
        return heroObjGuid;
    }

    @Override
    public GameUnit getUnit(long objGuid) {
        return capabilityBundle.getUnit(objGuid);
    }

    @Override
    public void notifyCurCp(long targetGuid, int personCp, int teamCp) {
        outboundGateway.notifyCurCp(targetGuid, personCp, teamCp);
    }

    @Override
    public BattleCapabilityBundle capabilityBundle() {
        return capabilityBundle;
    }

    @Override
    public BattleReconnectSnapshotService reconnectSnapshotService() {
        return reconnectSnapshotService;
    }

    @Override
    public BattleMapNpcManager mapNpcManager() {
        return mapNpcManager;
    }

    @Override
    public GameUnitTableAccess gameUnitTableAccess() {
        return gameUnitTableAccess;
    }

    @Override
    public GameUnitWriteAccess gameUnitWriteAccess() {
        return gameUnitWriteAccess;
    }
}
