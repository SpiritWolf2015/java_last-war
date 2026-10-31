package com.gzc.just.play.last.war.centralserver.connection;

import io.netty.channel.Channel;
import io.netty.util.AttributeKey;

/**
 * SceneServer 身份在连接上的载体。
 *
 * <p>对齐 C++ 的 {@code ICSSSInfo::GetSSID()}：CS 靠对端在 {@code SSToCS.AskRegiste} 里上报的
 * {@code ssid} 识别「这条连接后面是哪台 SceneServer」，对账时用它做归属过滤
 * （{@code CCSBattleMgr::OnMsgFromSS_AllBattleInfo} 里的
 * {@code pBattle->GetSSID() == piSSInfo->GetSSID()}）。
 *
 * <p>只做连接级属性的读写，不持有任何进程级状态。
 */
public final class SceneServerIdentity {

    /** 连接上登记的 SceneServer ID；未登记返回 null。 */
    public static final AttributeKey<Integer> SS_ID = AttributeKey.valueOf("central.ssid");

    private SceneServerIdentity() {
    }

    /**
     * 读取连接上登记的 SceneServer ID。
     *
     * @param channel 连接，可为 null
     * @return 已登记的 ssid；连接为空或未登记时返回 null
     */
    public static Integer readSsid(Channel channel) {
        if (channel == null) {
            return null;
        }
        return channel.attr(SS_ID).get();
    }

    /**
     * 把 SceneServer ID 登记到连接上。
     *
     * @param channel 连接，可为 null
     * @param ssid    对端上报的 SceneServer ID
     */
    public static void writeSsid(Channel channel, int ssid) {
        if (channel == null) {
            return;
        }
        channel.attr(SS_ID).set(ssid);
    }
}
