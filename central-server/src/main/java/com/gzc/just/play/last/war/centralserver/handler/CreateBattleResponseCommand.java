package com.gzc.just.play.last.war.centralserver.handler;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.centralserver.battle.BattleManager;

/**
 * 把 CreateBattleResponse 的建战成功 / 失败回滚收口到全局 actor 线程串行执行的具名命令。
 *
 * <p>替代 {@link CreateBattleResponseHandler} 在连接虚拟线程上直接写 {@link BattleManager}，
 * 保证 markPlayersInBattle / rollbackPlayersToLobby / destroyBattle 均落在 owner 线程。
 */
public class CreateBattleResponseCommand implements Runnable {

    private static final Logger LOGGER = LoggerFactory.getLogger(CreateBattleResponseCommand.class);

    private final BattleManager battleManager;

    private final long battleId;

    private final boolean ok;

    /**
     * 构造建战应答命令。
     *
     * @param battleManager 进程级战斗状态中心
     * @param battleId 应答对应的战斗 ID
     * @param ok Scene 是否接受建战
     */
    public CreateBattleResponseCommand(BattleManager battleManager, long battleId, boolean ok) {
        this.battleManager = battleManager;
        this.battleId = battleId;
        this.ok = ok;
    }

    @Override
    public void run() {
        // 对齐 C++ CCSBattleMgr::OnMsgFromSS_CreateBattleResponse（CSBattleMgr_SSMsg.cpp:52-66）：
        // 成功 → OnCreate() 逐玩家置 Play（CSBattle.cpp:230-231）；
        // 失败 → Abort() + 从战斗表移除（CSBattleMgr_SSMsg.cpp:66-71）。
        if (ok) {
            battleManager.markPlayersInBattle(battleId);
        } else {
            battleManager.rollbackPlayersToLobby(battleId);
            battleManager.destroyBattle(battleId);
            LOGGER.warn("[BATTLE_FLOW] CreateBattle rejected by Scene, rolled back: battleId={}", battleId);
        }
    }
}
