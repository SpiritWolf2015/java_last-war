package com.gzc.just.play.last.war.sceneserver;

import com.gzc.just.play.last.war.common.handler.MessageHandlerManager;

/** Scene Netty 服务器的消息处理器注册表读取能力，供配置同步服务按窄接口依赖。 */
public interface SceneNettyServerAccess {

    /** 读取本进程的消息处理器注册表。 */
    MessageHandlerManager getHandlerManager();
}
