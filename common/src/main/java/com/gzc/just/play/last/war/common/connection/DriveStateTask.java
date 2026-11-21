package com.gzc.just.play.last.war.common.connection;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** 退避后排期驱动状态机的任务。 */
public class DriveStateTask implements Runnable {
    private static final Logger LOGGER = LoggerFactory.getLogger(DriveStateTask.class);

    private final ServerConnectionManager host;

    private final ConnectionServerType serverType;

    private final ConnectionFsm fsm;

    private final String reason;

    public DriveStateTask(ServerConnectionManager host, ConnectionServerType serverType,
        ConnectionFsm fsm, String reason) {
        this.host = host;
        this.serverType = serverType;
        this.fsm = fsm;
        this.reason = reason;
    }

    @Override
    public void run() {
        try {
            host.driveState(serverType, fsm);
        } catch (Exception e) {
            LOGGER.error("[CONN_FSM] driveState failed: serverType={}, reason={}", serverType, reason, e);
        }
    }
}
