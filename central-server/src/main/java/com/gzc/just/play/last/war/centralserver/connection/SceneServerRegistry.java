package com.gzc.just.play.last.war.centralserver.connection;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.LongSupplier;

import io.netty.channel.Channel;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.common.layer.process.ProcessDao;

/**
 * SceneServer 实例注册表：按 ssid 记录实例连接与承载战斗数。
 *
 * <p>对齐 C++ {@code CCSKernel::m_pcSSInfoList} + {@code GetMiniBattleNumSS()}
 * （{@code CentralServer/CSBattleMgr/CSKernel_MainThread.cpp:300-334}）：在「连接可用且 ping 新鲜」的
 * 实例里取承载战斗数最小者，平局取先注册者。选路结果决定 {@code Battle.ssId}，也就是对账过滤用的归属。</p>
 *
 * <p>ping 新鲜判据对齐 C++ {@code GetMiniBattleNumSS()} 的
 * {@code m_tLastPingMilSec + c_tSSPingCSCDTick * 2 < curTime} 过滤（{@code :316}）：
 * 阈值按 Java 心跳周期调足（见 {@link #SS_PING_STALE_THRESHOLD_MILLIS}）。
 * 与 C++ 的一处差异：承载计数双向变化，C++ 只有 {@code AddBattleNum(+1)}，全库无 -1 调用点。</p>
 */
public class SceneServerRegistry implements ProcessDao {

    private static final Logger LOGGER = LoggerFactory.getLogger(SceneServerRegistry.class);

    /**
     * SS 实例 ping 新鲜阈值：超过该时长未收到 SS 心跳的实例不参与选路。
     *
     * <p>对齐 C++ {@code c_tSSPingCSCDTick * 2}（{@code CommonCPlus/Include/FBAll_Const.h:40}
     * 定义心跳周期 10 秒、阈值 20 秒）。Java 的心跳周期是 30 秒
     * （{@code ServerConnectionManager#startHeartbeat()} 的 {@code scheduleAtFixedRate}），
     * 沿用「两倍周期」的判据形态，故调足为 60 秒；照抄 20 秒会让所有 SS 在两次心跳之间都被误判为假死。
     */
    static final long SS_PING_STALE_THRESHOLD_MILLIS = 60_000L;

    /** 按注册顺序保存，保证平局时选择结果确定（取先注册者）。 */
    private final Map<Integer, Entry> instances = new LinkedHashMap<>();

    private final Object lock = new Object();

    private final LongSupplier clock;

    /** 以系统时钟构造注册表（生产路径）。 */
    public SceneServerRegistry() {
        this(new SystemMillisClock());
    }

    /**
     * 以指定时钟构造注册表，供测试注入可控时间。
     *
     * @param clock 当前毫秒时间的提供者
     */
    public SceneServerRegistry(LongSupplier clock) {
        this.clock = clock;
    }

    /**
     * 登记（或刷新）一个 SceneServer 实例。
     *
     * <p>登记时把新鲜时间初始化为当前时间，对齐 C++
     * {@code Net/SceneSession.cpp:120} 的 {@code m_tLastPingMilSec = m_tLastConnMilsec}：
     * 实例在第一次 ping 到达之前就应可被选中。
     *
     * @param ssid    实例 ID
     * @param channel 该实例的连接，可为 null（此时不登记）
     */
    public void register(int ssid, Channel channel) {
        if (channel == null) {
            return;
        }
        synchronized (lock) {
            long now = clock.getAsLong();
            Entry old = instances.get(ssid);
            if (old != null && old.channel == channel) {
                return;
            }
            // A5：同一 ssid 被另一条仍活跃的连接认领时归属歧义，SHALL 报错并拒绝覆盖，
            // SHALL NOT 静默误投到新连接；原连接已失效时才允许作为重连替换。
            if (old != null && old.channel != null && old.channel.isActive()) {
                LOGGER.error("SceneServer ssid={} route ownership conflict: keep active channel={}, reject incoming={}",
                    ssid, old.channel, channel);
                return;
            }
            Entry entry = new Entry(channel, now);
            if (old != null) {
                entry.battleNum = old.battleNum;
            }
            instances.put(ssid, entry);
        }
    }

    /**
     * 刷新指定 SceneServer 实例的 ping 新鲜时间。
     *
     * <p>对齐 C++ {@code ICSSSInfo::ResetPing()}（{@code CSSSInfo.cpp:58-60}）在
     * {@code OnMsgFromSS_AskPing()} 里的调用：只记中心服本地当前时间，SHALL NOT 使用请求携带的 time。
     *
     * @param ssid 实例 ID；未登记时不做任何事
     */
    public void touchPing(int ssid) {
        synchronized (lock) {
            Entry entry = instances.get(ssid);
            if (entry != null) {
                entry.lastPingTimeMillis = clock.getAsLong();
            }
        }
    }

    /**
     * 移除一个 SceneServer 实例登记。
     *
     * @param ssid 实例 ID
     */
    public void unregister(int ssid) {
        synchronized (lock) {
            instances.remove(ssid);
        }
    }

    /**
     * 选定承载战斗数最少、连接可用且 ping 新鲜的实例。
     *
     * @return 选中的 ssid；无可用实例时返回 null
     */
    public Integer selectLeastLoadedSsid() {
        synchronized (lock) {
            long now = clock.getAsLong();
            Integer selected = null;
            int minBattleNum = Integer.MAX_VALUE;
            for (Map.Entry<Integer, Entry> item : instances.entrySet()) {
                if (!isUsable(item.getValue())) {
                    continue;
                }
                if (item.getValue().lastPingTimeMillis + SS_PING_STALE_THRESHOLD_MILLIS < now) {
                    continue;
                }
                if (selected == null || item.getValue().battleNum < minBattleNum) {
                    selected = item.getKey();
                    minBattleNum = item.getValue().battleNum;
                }
            }
            return selected;
        }
    }

    /**
     * 取指定实例当前可用的连接。
     *
     * <p>只按连接可用性判定，SHALL NOT 因 ping 新鲜度再次拒绝：
     * C++ 的判据只出现在 {@code GetMiniBattleNumSS()} 的选路循环里。
     *
     * @param ssid 实例 ID，可为 null
     * @return 连接；未登记或不可用时返回 null
     */
    public Channel findChannel(Integer ssid) {
        if (ssid == null) {
            return null;
        }
        synchronized (lock) {
            Entry entry = instances.get(ssid);
            return isUsable(entry) ? entry.channel : null;
        }
    }

    /**
     * 调整实例的承载战斗数。
     *
     * @param ssid  实例 ID；为 null 时不动任何计数
     * @param delta 增量，可为负
     */
    public void addBattleNum(Integer ssid, int delta) {
        if (ssid == null) {
            return;
        }
        synchronized (lock) {
            Entry entry = instances.get(ssid);
            if (entry == null) {
                return;
            }
            int updated = entry.battleNum + delta;
            entry.battleNum = Math.max(0, updated);
        }
    }

    /**
     * 是否已登记过任何实例（用于区分「部署尚未走注册流程」与「实例都不可用」）。
     *
     * @return 注册表非空返回 true
     */
    public boolean hasInstances() {
        synchronized (lock) {
            return !instances.isEmpty();
        }
    }

    /**
     * 取实例的承载战斗数（主要用于日志与测试）。
     *
     * @param ssid 实例 ID
     * @return 承载战斗数；未登记返回 0
     */
    public int getBattleNum(int ssid) {
        synchronized (lock) {
            Entry entry = instances.get(ssid);
            return entry == null ? 0 : entry.battleNum;
        }
    }

    private static boolean isUsable(Entry entry) {
        return entry != null && entry.channel != null && entry.channel.isActive();
    }
}
