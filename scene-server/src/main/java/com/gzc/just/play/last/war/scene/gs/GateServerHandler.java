package com.gzc.just.play.last.war.scene.gs;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import io.netty.channel.SimpleChannelInboundHandler;

//public class GateServerHandler extends SimpleChannelInboundHandler<Message> {
public class GateServerHandler  {
    private static final Logger log = LoggerFactory.getLogger(GateServerHandler.class);

    private final GateServerInfo gateServerInfo;
    private final GateServerManager manager;

    public GateServerHandler(GateServerInfo gateServerInfo, GateServerManager manager) {
        this.gateServerInfo = gateServerInfo;
        this.manager = manager;
    }

}
