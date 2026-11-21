package com.gzc.just.play.last.war.sceneserver.battle.service;

import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;

import com.gzc.just.play.last.war.common.connection.ConnectionServerType;
import com.gzc.just.play.last.war.common.connection.ServerConnectionManager;
import com.gzc.just.play.last.war.protobuf.ss.sstocs.SSToCS;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.manager.EnhancedBattleSessionManager;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleInfo;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleInfoUtils;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleState;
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
public class BattleSyncAllBattleInfoService implements InBattleService {

    private static final Logger LOGGER = LoggerFactory.getLogger(BattleSyncAllBattleInfoService.class);

    @Autowired(required = false)
    @Qualifier(SceneConnectionManagerConfig.BEAN_NAME)
    private ServerConnectionManager serverConnectionManager;

    @Autowired(required = false)
    private EnhancedBattleSessionManager enhancedBattleSessionManager;

    /**
     * 组装并上报一次对账信息。
     *
     * @return 是否发送成功
     */
    public boolean reportToCentral() {
        List<BattleInfo> battles = enhancedBattleSessionManager == null
            ? List.of()
            : enhancedBattleSessionManager.getAllBattleInfos();

        SSToCS.SyncAllBattleInfo.Builder builder = SSToCS.SyncAllBattleInfo.newBuilder()
            .setMgsid(SSToCS.MsgID.eMsgToCSFromSS_AllBattleInfo);

        long maxBattleId = 0L;
        int playing = 0;
        for (BattleInfo battle : battles) {
            long battleId = battle.getBattleId();
            if (battleId <= 0) {
                continue;
            }
            if (BattleInfoUtils.getStatus(battle) == BattleState.IN_PROGRESS) {
                builder.addPlaybattle(battleId);
                playing++;
            }
            if (battleId > maxBattleId) {
                maxBattleId = battleId;
            }
        }
        builder.setMaxbattleid(maxBattleId);

        boolean ok = serverConnectionManager != null && serverConnectionManager.trySendMsg(
            ConnectionServerType.CENTRAL_SERVER,
            SSToCS.MsgID.eMsgToCSFromSS_AllBattleInfo_VALUE,
            builder.build());

        if (ok) {
            LOGGER.info("[BATTLE_SYNC] reported SyncAllBattleInfo to Central: playing={}, maxBattleId={}",
                playing, maxBattleId);
        } else {
            LOGGER.warn("[BATTLE_SYNC] failed to report SyncAllBattleInfo to Central: playing={}, maxBattleId={}",
                playing, maxBattleId);
        }
        return ok;
    }
}
