package com.gzc.just.play.last.war.centralserver.battle;

import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * SceneServer 战斗对账服务（SS -> CS 的 {@code SSToCS.SyncAllBattleInfo}，msgId=8229）。
 *
 * <p>对齐 C++ {@code CCSBattleMgr::OnMsgFromSS_AllBattleInfo}
 * （{@code CentralServer/CSBattleMgr/CSBattleMgr_SSMsg.cpp:14-50}），做两件事：
 * <ol>
 *   <li>用上报的 {@code maxbattleid} 把发号器抬到高位，实现 CS 重启后的续号（{@code :42-45}）；</li>
 *   <li>把「CS 持有、但 SS 未报为进行中」的战斗判为孤儿并清除（{@code :31-40} 的
 *       {@code OnFinish(NULL)} + erase + delete）。</li>
 * </ol>
 *
 * <p>孤儿清除 SHALL NOT 触发奖励 / 成就 / 战绩结算：C++ 的 {@code OnFinish(NULL)} 是清理动作，
 * 不带结算语义，重复结算会与 SS 已上报过的 {@code FinishBattle} 双算。
 */
@Component("central-battleReconciliationService")
public class BattleReconciliationService {

    private static final Logger LOGGER = LoggerFactory.getLogger(BattleReconciliationService.class);

    @Autowired(required = false)
    private BattleManager battleManager;

    @Autowired(required = false)
    private BattleIdGenerator battleIdGenerator;

    /**
     * 处理一次 SS 对账上报。
     *
     * @param playBattle SS 上仍在进行中的 battleId（对齐 {@code playbattle} 字段）
     * @param maxBattleId SS 上见过的最大 battleId（对齐 {@code maxbattleid} 字段）
     */
    public void reconcile(List<Long> playBattle, long maxBattleId) {
        battleIdGenerator.raiseTo(maxBattleId);

        Set<Long> alive = playBattle == null || playBattle.isEmpty()
                ? Collections.emptySet()
                : new HashSet<>(playBattle);

        int removed = 0;
        for (Long battleId : battleManager.getBattleIds()) {
            if (!alive.contains(battleId) && battleManager.removeOrphanBattle(battleId)) {
                removed++;
            }
        }

        LOGGER.info("Battle reconciliation done: maxBattleId={}, playing={}, orphanRemoved={}",
                maxBattleId, alive.size(), removed);
    }
}
