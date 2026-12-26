package com.gzc.just.play.last.war.sceneserver.connection;

import io.netty.channel.ChannelHandlerContext;

import com.gzc.just.play.last.war.common.connection.ConnectionServerType;
import com.gzc.just.play.last.war.common.connection.ServerMessageHandler;

/** SceneCfgSyncMessageHandler：场景服配置同步消息路由。 */
public class SceneCfgSyncMessageHandler implements ServerMessageHandler {

    private final SceneCfgSyncService owner;

    public SceneCfgSyncMessageHandler(SceneCfgSyncService owner) {
        this.owner = owner;
    }

    @Override
    public boolean owns(ConnectionServerType sourceType, int messageId) {
        return owner.owns(sourceType, messageId);
    }

    @Override
    public void handle(ConnectionServerType sourceType, int messageId,
        byte[] messageData, ChannelHandlerContext ctx) {
        owner.submitServerMessage(sourceType, messageId, messageData, ctx);
    }
}
