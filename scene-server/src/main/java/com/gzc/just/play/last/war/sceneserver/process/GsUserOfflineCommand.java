package com.gzc.just.play.last.war.sceneserver.process;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.common.actor.ProcessGlobalCommand;

/**
 * GS 用户离线命令：把 (gsid,nsid) 反查 guid 与离线链投递到进程全局 actor 线程执行。
 */
public class GsUserOfflineCommand implements ProcessGlobalCommand {

    private static final Logger LOGGER = LoggerFactory.getLogger(GsUserOfflineCommand.class);

    /** 承载网络索引写的窄接口。 */
    private final UserNetInfoOwnerSink sink;

    /** 承载离线标记投递的窄接口。 */
    private final UserNetOfflineMarkSink markSink;

    /** Gate 服务器 ID。 */
    private final int gsid;

    /** 客户端网络 ID。 */
    private final int nsid;

    public GsUserOfflineCommand(UserNetInfoOwnerSink sink, UserNetOfflineMarkSink markSink,
        int gsid, int nsid) {
        this.sink = sink;
        this.markSink = markSink;
        this.gsid = gsid;
        this.nsid = nsid;
    }

    @Override
    public void execute() {
        Long guid = sink.resolveGuidByNetInfoInOwnerThread(gsid, nsid);
        if (guid == null) {
            return;
        }
        sink.clearUserNetInfoInOwnerThread(guid);
        markSink.markBattleUserOfflineInOwnerThread(guid);
        LOGGER.info("[NETINFO] GSUserOffline: guid={} netInfo=({}, {})", guid, gsid, nsid);
    }
}
