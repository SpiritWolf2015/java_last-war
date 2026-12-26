package com.gzc.just.play.last.war.centralserver.service;

import java.util.function.Consumer;

import org.slf4j.Logger;

/** 引导战 legacy 下发结果的日志动作，仅在 central 全局 actor 内执行，随后继续原结果动作。 */
public class GuideBattleSendLogAction implements Consumer<Boolean> {

    private final Logger logger;

    private final long battleId;

    private final Consumer<Boolean> continuation;

    /**
     * @param logger 业务日志器
     * @param battleId 战斗 ID
     * @param continuation 后续结果动作
     */
    public GuideBattleSendLogAction(Logger logger, long battleId, Consumer<Boolean> continuation) {
        this.logger = logger;
        this.battleId = battleId;
        this.continuation = continuation;
    }

    @Override
    public void accept(Boolean ok) {
        if (!Boolean.TRUE.equals(ok)) {
            logger.warn("Send CreateBattle failed: no SceneServer channel, battleId={}", battleId);
        }
        continuation.accept(Boolean.TRUE.equals(ok));
    }
}
