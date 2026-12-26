package com.gzc.just.play.last.war.common.connection;

import java.util.function.Consumer;

import org.slf4j.Logger;

/** 发送结果的具名回调：把仅用于日志分支的同步返回改为窄 {@code Consumer<Boolean>} 回调。 */
public class SendResultLogCallback implements Consumer<Boolean> {

    private final Logger logger;

    private final String successMessage;

    private final String failureMessage;

    private final Object[] args;

    /**
     * @param logger 业务日志器
     * @param successMessage 成功消息模板，null 表示不打印
     * @param failureMessage 失败消息模板，null 表示不打印
     * @param args 消息模板参数
     */
    public SendResultLogCallback(Logger logger, String successMessage, String failureMessage, Object... args) {
        this.logger = logger;
        this.successMessage = successMessage;
        this.failureMessage = failureMessage;
        this.args = args;
    }

    @Override
    public void accept(Boolean ok) {
        if (Boolean.TRUE.equals(ok)) {
            if (successMessage != null) {
                logger.info(successMessage, args);
            }
        } else if (failureMessage != null) {
            logger.warn(failureMessage, args);
        }
    }
}
