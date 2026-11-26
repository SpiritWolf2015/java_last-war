package com.gzc.just.play.last.war.centralserver.handler;

import java.util.List;

import com.gzc.just.play.last.war.centralserver.battle.BattleReconciliationService;

/**
 * 把 SS 对账上报的续号与孤儿战斗清理收口到全局 actor 线程串行执行的具名命令。
 *
 * <p>{@link SyncAllBattleInfoHandler} 只做反序列化与上报方身份解析；对账写入
 * （发号器续号 + 孤儿战斗清除）SHALL 在全局 actor 线程内完成。
 */
public class SyncAllBattleInfoCommand implements Runnable {

    private final BattleReconciliationService battleReconciliationService;

    private final List<Long> playBattle;

    private final long maxBattleId;

    private final Integer reporterSsid;

    /**
     * 构造对账命令。
     *
     * @param battleReconciliationService 对账业务服务
     * @param playBattle SS 上仍在进行中的 battleId 列表
     * @param maxBattleId SS 上见过的最大 battleId
     * @param reporterSsid 上报方 SceneServer 的 ssid
     */
    public SyncAllBattleInfoCommand(BattleReconciliationService battleReconciliationService,
        List<Long> playBattle, long maxBattleId, Integer reporterSsid) {
        this.battleReconciliationService = battleReconciliationService;
        this.playBattle = playBattle;
        this.maxBattleId = maxBattleId;
        this.reporterSsid = reporterSsid;
    }

    @Override
    public void run() {
        battleReconciliationService.reconcile(playBattle, maxBattleId, reporterSsid);
    }
}
