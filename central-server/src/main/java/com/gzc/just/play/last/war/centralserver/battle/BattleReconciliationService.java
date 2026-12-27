package com.gzc.just.play.last.war.centralserver.battle;

import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import javax.inject.Inject;
import javax.inject.Singleton;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.common.layer.process.ProcessService;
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
@Singleton
public class BattleReconciliationService implements ProcessService {

    /** 由图构造的默认实例。 */
    @Inject
    public BattleReconciliationService() {
    }

    private static final Logger LOGGER = LoggerFactory.getLogger(BattleReconciliationService.class);

    private BattleManager battleManager;

    private BattleIdGenerator battleIdGenerator;

    /**
     * 由启动壳显式注入依赖。
     *
     * @param battleManager 进程级战斗状态中心
     * @param battleIdGenerator 全局唯一 battleId 发号器
     */
    public void configure(BattleManager battleManager, BattleIdGenerator battleIdGenerator) {
        this.battleManager = battleManager;
        this.battleIdGenerator = battleIdGenerator;
    }

    /**
     * 处理一次 SS 对账上报。
     *
     * <p>孤儿清理 SHALL 只处理上报方 SS 名下的战斗（对齐 C++ {@code CSBattleMgr_SSMsg.cpp:19-26} 的
     * {@code GetSSID() == piSSInfo->GetSSID()} 过滤）；上报方身份未知或战斗归属未登记时 SHALL 跳过，
     * 漏删优于误删。续号是无条件的，不受归属过滤影响。</p>
     *
     * @param playBattle  SS 上仍在进行中的 battleId（对齐 {@code playbattle} 字段）
     * @param maxBattleId SS 上见过的最大 battleId（对齐 {@code maxbattleid} 字段）
     * @param reporterSsid 上报方 SceneServer 的 ssid；null 表示身份未知
     */
    public void reconcile(List<Long> playBattle, long maxBattleId, Integer reporterSsid) {
        battleIdGenerator.raiseTo(maxBattleId);

        Set<Long> alive = playBattle == null || playBattle.isEmpty()
            ? Collections.emptySet()
            : new HashSet<>(playBattle);

        if (reporterSsid == null) {
            LOGGER.warn("Battle reconciliation skipped orphan cleanup: reporter ssid unknown, maxBattleId={}",
                maxBattleId);
            return;
        }

        int removed = 0;
        int skipped = 0;
        for (Long battleId : battleManager.getBattleIds()) {
            if (alive.contains(battleId)) {
                continue;
            }
            Integer ownerSsid = resolveOwnerSsid(battleId);
            if (ownerSsid == null) {
                skipped++;
                continue;
            }
            if (!reporterSsid.equals(ownerSsid)) {
                continue;
            }
            if (battleManager.removeOrphanBattle(battleId)) {
                removed++;
            }
        }

        LOGGER.info("Battle reconciliation done: ssId={}, maxBattleId={}, playing={}, orphanRemoved={}, skippedUnknownOwner={}",
            reporterSsid, maxBattleId, alive.size(), removed, skipped);
    }

    /**
     * 取战斗登记的 SS 归属。
     *
     * @param battleId 战斗 ID
     * @return 归属 ssid；战斗不存在或未登记时返回 null
     */
    private Integer resolveOwnerSsid(long battleId) {
        com.gzc.just.play.last.war.centralserver.battle.model.Battle battle = battleManager.getBattle(battleId);
        return battle == null ? null : battle.getSsId();
    }
}
