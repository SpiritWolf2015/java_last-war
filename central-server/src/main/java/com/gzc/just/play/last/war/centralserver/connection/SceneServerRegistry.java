package com.gzc.just.play.last.war.centralserver.connection;

import java.util.LinkedHashMap;
import java.util.Map;

import io.netty.channel.Channel;
import org.springframework.stereotype.Component;

/**
 * SceneServer 实例注册表：按 ssid 记录实例连接与承载战斗数。
 *
 * <p>对齐 C++ {@code CCSKernel::m_pcSSInfoList} + {@code GetMiniBattleNumSS()}
 * （{@code CentralServer/CSBattleMgr/CSKernel_MainThread.cpp:245-270}）：在「连接可用」的实例里取
 * 承载战斗数最小者，平局取先注册者。选路结果决定 {@code Battle.ssId}，也就是对账过滤用的归属。</p>
 *
 * <p>与 C++ 的两处刻意差异：（1）不做 ping 新鲜判据，改用 Netty 连接活性；
 * （2）承载计数双向变化，C++ 只有 {@code AddBattleNum(+1)}，全库无 -1 调用点。</p>
 */
@Component("central-sceneServerRegistry")
public class SceneServerRegistry {

    private static final class Entry {

        private final Channel channel;

        private int battleNum;

        private Entry(Channel channel) {
            this.channel = channel;
        }
    }

    /** 按注册顺序保存，保证平局时选择结果确定（取先注册者）。 */
    private final Map<Integer, Entry> instances = new LinkedHashMap<>();

    private final Object lock = new Object();

    /**
     * 登记（或刷新）一个 SceneServer 实例。
     *
     * @param ssid    实例 ID
     * @param channel 该实例的连接，可为 null（此时不登记）
     */
    public void register(int ssid, Channel channel) {
        if (channel == null) {
            return;
        }
        synchronized (lock) {
            Entry old = instances.get(ssid);
            if (old != null && old.channel == channel) {
                return;
            }
            Entry entry = new Entry(channel);
            if (old != null) {
                entry.battleNum = old.battleNum;
            }
            instances.put(ssid, entry);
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
     * 选定承载战斗数最少且连接可用的实例。
     *
     * @return 选中的 ssid；无可用实例时返回 null
     */
    public Integer selectLeastLoadedSsid() {
        synchronized (lock) {
            Integer selected = null;
            int minBattleNum = Integer.MAX_VALUE;
            for (Map.Entry<Integer, Entry> item : instances.entrySet()) {
                if (!isUsable(item.getValue())) {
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
