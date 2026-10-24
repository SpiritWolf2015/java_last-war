package com.gzc.just.play.last.war.centralserver.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * 匹配房间「等待多久后必定用 AI 补足开局」的时间区间（秒）。
 *
 * 对应 C++ CCSMatchRoom_Nomal 构造函数中写死的 RandInt(10,30)
 * （BattleMatcher/src/CMatchList_Nomal.cpp:76）。缺省值与原件一致（10 / 30）；
 * 显式配置后按配置区间生成房间的 Finish 档时间。
 */
@Component("matchAiFillWaitConfig")
public class MatchAiFillWaitConfig {

    private static final Logger logger = LoggerFactory.getLogger(MatchAiFillWaitConfig.class);

    /** C++ 原件 RandInt(10,30) 的下界 */
    public static final int DEFAULT_MIN_SECONDS = 10;
    /** C++ 原件 RandInt(10,30) 的上界 */
    public static final int DEFAULT_MAX_SECONDS = 30;

    private final int minSeconds;
    private final int maxSeconds;

    @Autowired
    public MatchAiFillWaitConfig(
            @Value("${central.match.ai-fill-wait-seconds-min:10}") int minSeconds,
            @Value("${central.match.ai-fill-wait-seconds-max:30}") int maxSeconds) {
        if (minSeconds < 1 || maxSeconds < minSeconds) {
            logger.warn("Invalid central.match.ai-fill-wait-seconds min={} max={}, fallback to {}/{}",
                    minSeconds, maxSeconds, DEFAULT_MIN_SECONDS, DEFAULT_MAX_SECONDS);
            this.minSeconds = DEFAULT_MIN_SECONDS;
            this.maxSeconds = DEFAULT_MAX_SECONDS;
        } else {
            this.minSeconds = minSeconds;
            this.maxSeconds = maxSeconds;
        }
    }

    public int getMinSeconds() {
        return minSeconds;
    }

    public int getMaxSeconds() {
        return maxSeconds;
    }
}
