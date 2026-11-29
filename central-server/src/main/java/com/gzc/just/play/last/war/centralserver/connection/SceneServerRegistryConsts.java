package com.gzc.just.play.last.war.centralserver.connection;

/** SceneServerRegistryConsts 常量：由四层架构类迁出（规则 4.1.2 J1），值与 C++ 对齐注释逐字保留。 */
public final class SceneServerRegistryConsts {

    /**
     * SS 实例 ping 新鲜阈值：超过该时长未收到 SS 心跳的实例不参与选路。
     *
     * <p>对齐 C++ {@code c_tSSPingCSCDTick * 2}（{@code CommonCPlus/Include/FBAll_Const.h:40}
     * 定义心跳周期 10 秒、阈值 20 秒）。Java 的心跳周期是 30 秒
     * （{@code ServerConnectionManager#startHeartbeat()} 的 {@code scheduleAtFixedRate}），
     * 沿用「两倍周期」的判据形态，故调足为 60 秒；照抄 20 秒会让所有 SS 在两次心跳之间都被误判为假死。
     */
    static final long SS_PING_STALE_THRESHOLD_MILLIS = 60_000L;

    private SceneServerRegistryConsts() {
    }
}
