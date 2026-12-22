package com.gzc.just.play.last.war.centralserver.handler;

import com.gzc.just.play.last.war.centralserver.user.guide.GuideStepDao;

/**
 * 把 8231 触发的进度落库收口到全局 actor 线程串行执行的具名命令。
 *
 * <p>对齐 C++ {@code DBPoster_UpdateUser(pcUser)}：命令体内 SHALL 只调
 * {@link GuideStepDao#flushChanged(long)}，由 dao 的 {@code bIsChange} 门控决定是否写回，
 * SHALL NOT 写其它状态。</p>
 */
public class UpGuideBattleStepCommand implements Runnable {

    private final GuideStepDao guideStepDao;

    private final long guid;

    /**
     * 构造进度落库命令。
     *
     * @param guideStepDao 教学进度仓储
     * @param guid 玩家 id
     */
    public UpGuideBattleStepCommand(GuideStepDao guideStepDao, long guid) {
        this.guideStepDao = guideStepDao;
        this.guid = guid;
    }

    @Override
    public void run() {
        guideStepDao.flushChanged(guid);
    }
}
