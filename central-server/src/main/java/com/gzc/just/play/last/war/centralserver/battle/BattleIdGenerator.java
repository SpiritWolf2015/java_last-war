package com.gzc.just.play.last.war.centralserver.battle;

import javax.inject.Inject;
import javax.inject.Singleton;

import com.gzc.just.play.last.war.common.layer.process.ProcessService;

/**
 * 全局唯一 battleId 发号器，声明进程级 service 契约并只由全局 actor 单线程驱动。
 *
 * <p>对齐 C++ {@code CCSBattleMgr::GenerateBattleID()}（{@code ++m_un64MaxBattleID}，
 * {@code CentralServer/CSBattleMgr/CSBattleMgr.h:41}，初值 0 见 {@code CSBattleMgr.cpp:21}）：
 * battleId 是 CS / SS / GS / GC 四侧共用的跨进程主键，因此只允许有一个发号点，
 * 匹配 / 房间 / 引导三条建战入口共用同一个计数器，SceneServer 侧不产号。
 *
 * <p>线程归属：SHALL 只由全局 actor 单线程调用（匹配判定周期任务与 SS 对账命令
 * 均投递到该 actor），SHALL NOT 引入原子类、监视器锁、可见性修饰或显式锁；
 * 计数用普通 {@code long} 即可，与 C++ 单线程 {@code ++m_un64MaxBattleID} 语义一致。
 *
 * <p>计数只存在于内存，进程重启后从 0 重新开始；跨重启的续号由
 * {@code SSToCS.SyncAllBattleInfo} 对账调用 {@link #raiseTo(long)} 完成
 * （对齐 {@code CentralServer/CSBattleMgr/CSBattleMgr_SSMsg.cpp:42-45}）。
 */
@Singleton
public class BattleIdGenerator implements ProcessService {

    /** 由图构造的默认实例。 */
    @Inject
    public BattleIdGenerator() {
    }

    /** 已发出的最大 battleId，未发号时为 0；SHALL 只由全局 actor 单线程读写。 */
    private long maxBattleId = 0L;

    /**
     * 取下一个 battleId（前自增，首次调用返回 1）。
     *
     * @return 新的 battleId
     */
    public long next() {
        return ++maxBattleId;
    }

    /**
     * 把计数抬升到不小于 candidate 的值，用于 SS 上报 maxbattleid 后续号。
     * 只升不降：candidate 小于当前计数时保持原值。
     *
     * @param candidate SS 上报的最大 battleId
     */
    public void raiseTo(long candidate) {
        maxBattleId = Math.max(maxBattleId, candidate);
    }

    /**
     * 当前计数（已发出的最大 battleId，未发号时为 0）。
     *
     * @return 当前计数
     */
    public long current() {
        return maxBattleId;
    }
}
