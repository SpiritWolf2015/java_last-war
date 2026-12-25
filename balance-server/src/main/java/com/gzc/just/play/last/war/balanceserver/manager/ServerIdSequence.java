package com.gzc.just.play.last.war.balanceserver.manager;

/**
 * 服务器 ID 序列窄接口：由进程级服务器视图在全局 actor 线程内独占递增。
 */
public interface ServerIdSequence {

    /** 分配下一个服务器 ID。 */
    long nextId();
}
