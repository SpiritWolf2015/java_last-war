package com.gzc.just.play.last.war.centralserver.battle;

import java.util.concurrent.atomic.AtomicLong;

/**
 * 全局唯一 battleId 发号器。
 *
 * <p>对齐 C++ {@code CCSBattleMgr::GenerateBattleID()}（{@code ++m_un64MaxBattleID}，
 * {@code CentralServer/CSBattleMgr/CSBattleMgr.h:41}，初值 0 见 {@code CSBattleMgr.cpp:21}）：
 * battleId 是 CS / SS / GS / GC 四侧共用的跨进程主键，因此只允许有一个发号点，
 * 匹配 / 房间 / 引导三条建战入口共用同一个计数器，SceneServer 侧不产号。
 *
 * <p>计数只存在于内存，进程重启后从 0 重新开始；跨重启的续号由
 * {@code SSToCS.SyncAllBattleInfo} 对账调用 {@link #raiseTo(long)} 完成
 * （对齐 {@code CentralServer/CSBattleMgr/CSBattleMgr_SSMsg.cpp:42-45}）。
 */
public class BattleIdGenerator {

    private final AtomicLong maxBattleId = new AtomicLong(0);

    /**
     * 取下一个 battleId（前自增，首次调用返回 1）。
     *
     * @return 新的 battleId
     */
    public long next() {
        return maxBattleId.incrementAndGet();
    }

    /**
     * 把计数抬升到不小于 candidate 的值，用于 SS 上报 maxbattleid 后续号。
     * 只升不降：candidate 小于当前计数时保持原值。
     *
     * @param candidate SS 上报的最大 battleId
     */
    public void raiseTo(long candidate) {
        while (true) {
            long cur = maxBattleId.get();
            long next = Math.max(cur, candidate);
            if (cur == next || maxBattleId.compareAndSet(cur, next)) {
                return;
            }
        }
    }

    /**
     * 当前计数（已发出的最大 battleId，未发号时为 0）。
     *
     * @return 当前计数
     */
    public long current() {
        return maxBattleId.get();
    }
}
