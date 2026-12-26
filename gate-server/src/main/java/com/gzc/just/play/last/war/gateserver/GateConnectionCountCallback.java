package com.gzc.just.play.last.war.gateserver;

import java.util.function.IntConsumer;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** 活跃连接数查询的具名回调：由框架状态 owner 线程发布不可变 int 值。 */
public class GateConnectionCountCallback implements IntConsumer {

    private static final Logger LOGGER = LoggerFactory.getLogger(GateConnectionCountCallback.class);

    @Override
    public void accept(int count) {
        LOGGER.info("Total active connections: {}", count);
    }
}
