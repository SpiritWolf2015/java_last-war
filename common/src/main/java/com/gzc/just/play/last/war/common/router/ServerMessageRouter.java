package com.gzc.just.play.last.war.common.router;

import java.util.Map;

public interface ServerMessageRouter {

    void sendToClient(int sessionId, int messageId, byte[] message);

    void disconnectClient(int sessionId);

    Map<Integer, Object> getClientSessions();
}
