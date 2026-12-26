package com.gzc.just.play.last.war.centralserver.handler;

import com.gzc.just.play.last.war.centralserver.connection.SceneServerRegistry;

/**
 * 把 SceneServer 心跳新鲜时间刷新收口到中心服全局 actor 线程串行执行的具名命令。
 *
 * <p>替代 {@link SsToCsHeartbeatHandler} 在 SS 连接虚拟线程上直接写 {@link SceneServerRegistry}：
 * 命令只携带解析后的 ssid，SHALL NOT 在连接线程就地修改注册表运行态。
 */
public class SceneServerPingCommand implements Runnable {

    private final SceneServerRegistry sceneServerRegistry;

    private final int ssid;

    /**
     * 构造心跳刷新命令。
     *
     * @param sceneServerRegistry SceneServer 实例注册表
     * @param ssid 实例 ID
     */
    public SceneServerPingCommand(SceneServerRegistry sceneServerRegistry, int ssid) {
        this.sceneServerRegistry = sceneServerRegistry;
        this.ssid = ssid;
    }

    @Override
    public void run() {
        sceneServerRegistry.touchPing(ssid);
    }
}
