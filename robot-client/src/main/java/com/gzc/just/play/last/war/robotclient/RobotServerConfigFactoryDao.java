package com.gzc.just.play.last.war.robotclient;

import javax.inject.Inject;

import com.gzc.just.play.last.war.common.layer.process.ProcessDao;

/**
 * 机器人服务端点配置构造入口（dao 独占 pojo 所有权）。
 */
public class RobotServerConfigFactoryDao implements ProcessDao {

    @Inject
    public RobotServerConfigFactoryDao() {
    }

    /** 构造机器人服务端点配置。 */
    public static ServerConfig create(String host, int port) {
        return new ServerConfig(host, port);
    }

}
