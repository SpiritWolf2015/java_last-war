package com.gzc.just.play.last.war.centralserver.handler;

import io.netty.channel.Channel;

import com.gzc.just.play.last.war.centralserver.connection.SceneServerRegistry;

/**
 * 把 SceneServer 实例登记收口到中心服全局 actor 线程串行执行的具名命令。
 *
 * <p>替代 {@link SsAskRegisteHandler} 在 SS 连接虚拟线程上直接写 {@link SceneServerRegistry}：
 * 命令只携带解析后的 ssid 与连接句柄，SHALL NOT 在连接线程就地修改注册表运行态。
 */
public class SceneServerRegisterCommand implements Runnable {

    private final SceneServerRegistry sceneServerRegistry;

    private final int ssid;

    private final Channel channel;

    /**
     * 构造实例登记命令。
     *
     * @param sceneServerRegistry SceneServer 实例注册表
     * @param ssid 实例 ID
     * @param channel 该实例的连接，可为 null
     */
    public SceneServerRegisterCommand(SceneServerRegistry sceneServerRegistry, int ssid, Channel channel) {
        this.sceneServerRegistry = sceneServerRegistry;
        this.ssid = ssid;
        this.channel = channel;
    }

    @Override
    public void run() {
        sceneServerRegistry.register(ssid, channel);
    }
}
