package com.gzc.just.play.last.war.sceneserver.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * 全员离线后结束战斗的保护时长（对齐 C++ {@code m_BattleFinshProtectTimeSpan}）。
 *
 * <p>C++ 侧：
 * <ul>
 *   <li>代码默认值 60000（{@code SSWorkThreadMgr.cpp:24}）</li>
 *   <li>但 {@code Init()} 读 {@code conf/SSKernel/SSKernelCfg.xml:17} 覆盖为 <b>6000</b>，
 *       线上生效的是 6000；60000 只在配置文件加载失败时兜底</li>
 * </ul>
 * 缺省取线上实际值 6000。
 *
 * <p>另：C++ {@code CheckPlayTimeout} 还带 10s 节流（{@code MaxBattleTimeout}，{@code SSBattle.cpp:442}），
 * 心跳是 1s 一次，但全员离线检查每 10s 才做一次，见 {@link #DEFAULT_OFFLINE_CHECK_INTERVAL_MS}。
 */
@Component("battleFinishProtectConfig")
public class BattleFinishProtectConfig {

    private static final Logger logger = LoggerFactory.getLogger(BattleFinishProtectConfig.class);

    /** C++ conf/SSKernel/SSKernelCfg.xml:17 的线上生效值 */
    public static final long DEFAULT_FINISH_PROTECT_MS = 6_000L;

    /** C++ CheckPlayTimeout 的 MaxBattleTimeout（SSBattle.cpp:442） */
    public static final long DEFAULT_OFFLINE_CHECK_INTERVAL_MS = 10_000L;

    private final long finishProtectMillis;
    private final long offlineCheckIntervalMillis;

    /** 缺省构造：取 C++ 线上默认值（单测与未装配场景使用） */
    public BattleFinishProtectConfig() {
        this.finishProtectMillis = DEFAULT_FINISH_PROTECT_MS;
        this.offlineCheckIntervalMillis = DEFAULT_OFFLINE_CHECK_INTERVAL_MS;
    }

    @Autowired
    public BattleFinishProtectConfig(
            @Value("${lastwar.battle.finish-protect-ms:6000}") long finishProtectMs,
            @Value("${lastwar.battle.offline-check-interval-ms:10000}") long offlineCheckIntervalMs) {
        this.finishProtectMillis = positiveOr(finishProtectMs, DEFAULT_FINISH_PROTECT_MS, "finish-protect-ms");
        this.offlineCheckIntervalMillis = positiveOr(offlineCheckIntervalMs, DEFAULT_OFFLINE_CHECK_INTERVAL_MS,
                "offline-check-interval-ms");
    }

    public long getFinishProtectMillis() {
        return finishProtectMillis;
    }

    public long getOfflineCheckIntervalMillis() {
        return offlineCheckIntervalMillis;
    }

    private static long positiveOr(long value, long fallback, String name) {
        if (value <= 0) {
            logger.warn("Invalid lastwar.battle.{}={}, fallback to {}ms (C++ default)", name, value, fallback);
            return fallback;
        }
        return value;
    }
}
