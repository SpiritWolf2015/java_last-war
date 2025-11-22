package com.gzc.just.play.last.war.sceneserver.gs;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class GateServerHandler {
    private static final Logger log = LoggerFactory.getLogger(GateServerHandler.class);

    private final GateServerInfo gateServerInfo;
    private final GateServerManager manager;

    public GateServerHandler(GateServerInfo gateServerInfo, GateServerManager manager) {
        this.gateServerInfo = gateServerInfo;
        this.manager = manager;
    }

    public GateServerInfo getGateServerInfo() {
        return gateServerInfo;
    }

    public GateServerManager getManager() {
        return manager;
    }
}
