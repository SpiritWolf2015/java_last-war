package com.gzc.just.play.last.war.centralserver.matchmaking;

/**
 * 请求状态
 */
public enum Status {
    WAITING,        // 等待匹配
    MATCHED,        // 已匹配
    CONFIRMED,      // 已确认
    CANCELLED,      // 已取消
    EXPIRED         // 已过期
}
