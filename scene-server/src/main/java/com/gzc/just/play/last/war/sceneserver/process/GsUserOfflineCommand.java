package com.gzc.just.play.last.war.sceneserver.process;

import io.netty.channel.Channel;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.common.actor.ProcessGlobalCommand;
import com.gzc.just.play.last.war.sceneserver.gs.GateRegistryOwnerSink;

/**
 * GS 用户离线命令：把 (gsid,nsid) 反查 guid 与离线链投递到进程全局 actor 线程执行。
 */
public class GsUserOfflineCommand implements ProcessGlobalCommand {

    private static final Logger LOGGER = LoggerFactory.getLogger(GsUserOfflineCommand.class);

    /** 承载网络索引写的窄接口。 */
    private final UserNetInfoOwnerSink sink;

    /** 承载离线标记投递的窄接口。 */
    private final UserNetOfflineMarkSink markSink;

    /** 承载 GS 连接索引读的窄接口。 */
    private final GateRegistryOwnerSink gateSink;

    /** 断开的连接。 */
    private final Channel channel;

    /** 客户端网络 ID。 */
    private final int nsid;

    public GsUserOfflineCommand(UserNetInfoOwnerSink sink, UserNetOfflineMarkSink markSink,
        GateRegistryOwnerSink gateSink, Channel channel, int nsid) {
        this.sink = sink;
        this.markSink = markSink;
        this.gateSink = gateSink;
        this.channel = channel;
        this.nsid = nsid;
    }

    @Override
    public void execute() {
        var gsInfo = channel != null ? gateSink.getGateServerByChannelInOwnerThread(channel) : null;
        Integer gsid = gsInfo != null ? gsInfo.getServerId() : null;
        if (gsid == null || nsid <= 0) {
            LOGGER.warn("GSUserOffline missing gsid/nsid: gsid={} nsid={}", gsid, nsid);
            return;
        }
        Long guid = sink.resolveGuidByNetInfoInOwnerThread(gsid, nsid);
        if (guid == null) {
            return;
        }
        sink.clearUserNetInfoInOwnerThread(guid);
        markSink.markBattleUserOfflineInOwnerThread(guid);
        LOGGER.info("[NETINFO] GSUserOffline: guid={} netInfo=({}, {})", guid, gsid, nsid);
    }
}
