package com.gzc.just.play.last.war.robotclient;

import java.util.function.BiConsumer;
import java.util.function.Consumer;

/** 连接 Future 完成结果的具名回调：把不可变布尔值发布到 robot 全局 actor。 */
public class RobotConnectResultCallback implements BiConsumer<Boolean, Throwable> {

    private final RobotClient client;

    private final Consumer<Boolean> observer;

    /**
     * @param client 机器人客户端
     * @param observer 结果观察者
     */
    public RobotConnectResultCallback(RobotClient client, Consumer<Boolean> observer) {
        this.client = client;
        this.observer = observer;
    }

    @Override
    public void accept(Boolean ok, Throwable error) {
        if (error != null) {
            client.onConnectResult(false, observer);
        } else {
            client.onConnectResult(Boolean.TRUE.equals(ok), observer);
        }
    }
}
