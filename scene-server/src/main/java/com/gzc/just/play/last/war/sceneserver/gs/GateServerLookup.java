package com.gzc.just.play.last.war.sceneserver.gs;

/**
 * Gate 服务器索引只读查询窄接口：由进程级 {@link GateServerManager} 承接，
 * 供战斗内消息出口持有，避免直接引用进程级管理器实现类型。
 */
public interface GateServerLookup {

    /** 按服务器 ID 返回 Gate 连接信息，不存在时返回 null。 */
    GateServerInfo getGateServer(int serverId);
}
