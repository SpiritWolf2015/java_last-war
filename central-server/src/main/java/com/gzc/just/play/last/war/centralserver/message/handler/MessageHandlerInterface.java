package com.gzc.just.play.last.war.centralserver.message.handler;

public interface MessageHandlerInterface {
    void handle(Long playerId, Object messageData);
}