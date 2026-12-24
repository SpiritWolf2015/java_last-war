package com.gzc.just.play.last.war.sceneserver.process;

import com.gzc.just.play.last.war.common.actor.ProcessGlobalCommand;

/**
 * 离线清理命令：把网络索引清理与离线标记投递到进程全局 actor 线程执行。
 */
public class ClearUserNetInfoCommand implements ProcessGlobalCommand {

    /** 承载网络索引写的窄接口。 */
    private final UserNetInfoOwnerSink sink;

    /** 承载离线标记投递的窄接口，可为 null。 */
    private final UserNetOfflineMarkSink markSink;

    /** 用户 ID。 */
    private final long guid;

    public ClearUserNetInfoCommand(UserNetInfoOwnerSink sink, UserNetOfflineMarkSink markSink, long guid) {
        this.sink = sink;
        this.markSink = markSink;
        this.guid = guid;
    }

    @Override
    public void execute() {
        sink.clearUserNetInfoInOwnerThread(guid);
        if (markSink != null) {
            markSink.markBattleUserOfflineInOwnerThread(guid);
        }
    }
}
