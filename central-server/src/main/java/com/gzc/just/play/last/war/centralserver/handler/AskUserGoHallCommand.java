package com.gzc.just.play.last.war.centralserver.handler;

import com.gzc.just.play.last.war.centralserver.service.AskUserGoHallService;

/**
 * 把 8226 触发的双状态下发收口到全局 actor 线程串行执行的具名命令。
 *
 * <p>对齐 C++ {@code OnMsgFromSS_AskUserGoHall} 的两次 {@code PostMsgToGC} 与
 * {@code ResetPingTimer()}：命令体内 SHALL 只调
 * {@link AskUserGoHallService#onAskUserGoHall(long)}，SHALL NOT 在连接线程组包或写状态。</p>
 */
public class AskUserGoHallCommand implements Runnable {

    private final AskUserGoHallService askUserGoHallService;

    private final long guid;

    /**
     * 构造回大厅命令。
     *
     * @param askUserGoHallService 回大厅状态下发服务
     * @param guid 玩家 id
     */
    public AskUserGoHallCommand(AskUserGoHallService askUserGoHallService, long guid) {
        this.askUserGoHallService = askUserGoHallService;
        this.guid = guid;
    }

    @Override
    public void run() {
        askUserGoHallService.onAskUserGoHall(guid);
    }
}
