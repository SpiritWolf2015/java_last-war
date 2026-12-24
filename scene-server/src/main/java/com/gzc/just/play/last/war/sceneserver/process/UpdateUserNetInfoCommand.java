package com.gzc.just.play.last.war.sceneserver.process;

import com.gzc.just.play.last.war.common.actor.ProcessGlobalCommand;

/**
 * 网络信息更新命令：把 guid 到 (gsid,gcnid) 的登记投递到进程全局 actor 线程执行。
 */
public class UpdateUserNetInfoCommand implements ProcessGlobalCommand {

    /** 承载网络索引写的窄接口。 */
    private final UserNetInfoOwnerSink sink;

    /** 用户 ID。 */
    private final long guid;

    /** Gate 服务器 ID。 */
    private final int gateServerId;

    /** 客户端网络 ID。 */
    private final int gameClientNetId;

    public UpdateUserNetInfoCommand(UserNetInfoOwnerSink sink, long guid, int gateServerId,
        int gameClientNetId) {
        this.sink = sink;
        this.guid = guid;
        this.gateServerId = gateServerId;
        this.gameClientNetId = gameClientNetId;
    }

    @Override
    public void execute() {
        sink.updateUserNetInfoInOwnerThread(guid, gateServerId, gameClientNetId);
    }
}
