package com.gzc.just.play.last.war.sceneserver.process;

import java.util.List;
import javax.inject.Inject;
import javax.inject.Named;
import javax.inject.Singleton;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.common.connection.ConnectionServerType;
import com.gzc.just.play.last.war.common.connection.SendResultLogCallback;
import com.gzc.just.play.last.war.common.connection.ServerConnectionManager;
import com.gzc.just.play.last.war.common.layer.process.ProcessService;
import com.gzc.just.play.last.war.protobuf.ss.sstocs.SSToCS;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleInfo;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleState;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleInfoAccess;
import com.gzc.just.play.last.war.sceneserver.config.SceneConnectionManagerConfig;

/**
 * SceneServer 向 CentralServer 上报战斗对账信息（{@code SSToCS.SyncAllBattleInfo}，msgId=8229）。
 *
 * <p>对齐 C++ {@code CSSBattleMgr::PostMsgToCS_SyncAllBattleInfo}
 * （{@code SceneServer/SSBattleMgr/SSBattleMgr_MsgPoster.cpp:17-36}）：遍历本进程战斗表，
 * {@code playbattle} 只放**进行中**的战斗（C++ 只放 {@code eSSBS_Playing}），
 * 而 {@code maxbattleid} 取**全部**战斗里见过的最大 battleId（C++ 取 max 时不限状态），
 * 用于 CS 侧续号。</p>
 *
 * <p>触发点是与 CS 建链 / 重连成功（等价 C++ {@code EVT_SS2CS_SyncAllGameInfo}，
 * {@code SSBattleMgr.cpp:121-122}），不设周期重发。</p>
 */
@Singleton
public class BattleSyncAllBattleInfoService implements ProcessService {

    /** 战斗信息状态与派生计算能力，由编译期图注入。 */
    private final BattleInfoAccess battleInfoAccess;

    /** 由图构造的默认实例。 */
    @Inject
    public BattleSyncAllBattleInfoService(BattleInfoAccess battleInfoAccess) {
        this.battleInfoAccess = battleInfoAccess;

    }

    private static final Logger LOGGER = LoggerFactory.getLogger(BattleSyncAllBattleInfoService.class);

    @Named(SceneConnectionManagerConfig.BEAN_NAME)
    private ServerConnectionManager serverConnectionManager;

    private EnhancedBattleSessionManager enhancedBattleSessionManager;

    /**
     * 组装并上报一次对账信息。
     *
     */
    public void reportToCentral() {
        List<BattleInfo> battles = enhancedBattleSessionManager == null
            ? List.of()
            : enhancedBattleSessionManager.getAllBattleInfos();

        SSToCS.SyncAllBattleInfo.Builder builder = SSToCS.SyncAllBattleInfo.newBuilder()
            .setMgsid(SSToCS.MsgID.eMsgToCSFromSS_AllBattleInfo);

        long maxBattleId = 0L;
        int playing = 0;
        for (BattleInfo battle : battles) {
            long battleId = battleInfoAccess.getBattleId(battle);
            if (battleId <= 0) {
                continue;
            }
            if (battleInfoAccess.getStatus(battle) == BattleState.IN_PROGRESS) {
                builder.addPlaybattle(battleId);
                playing++;
            }
            if (battleId > maxBattleId) {
                maxBattleId = battleId;
            }
        }
        builder.setMaxbattleid(maxBattleId);

        if (serverConnectionManager == null) {
            return;
        }
        serverConnectionManager.trySendMsg(
            ConnectionServerType.CENTRAL_SERVER,
            SSToCS.MsgID.eMsgToCSFromSS_AllBattleInfo_VALUE,
            builder.build(),
            new SendResultLogCallback(LOGGER,
                "[BATTLE_SYNC] reported SyncAllBattleInfo to Central: playing={}, maxBattleId={}",
                "[BATTLE_SYNC] failed to report SyncAllBattleInfo to Central: playing={}, maxBattleId={}",
                playing, maxBattleId));
    }
}
