package com.gzc.just.play.last.war.sceneserver.battle.manager;

import javax.inject.Inject;

import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;

/**
 * 引导战生命周期特化钩子：承接原 GuideBattleSession 覆写的三个状态字段。
 *
 * <p>对齐 C++ CSSGuideBattle : CSSBattle 子类语义，仅由 SceneBattleType.GUIDE1
 * 建战路径经 BattleAssembler 构造；钩子本身不引入 guide-only 状态机。
 */
@BattleScope
public class GuideSpecializedLifecycle implements BattleSpecializedLifecycle, InBattleService {
    @Inject
    public GuideSpecializedLifecycle() {
    }

    private long lastGuideHeartbeatMillis;

    private long lastGuideTimeoutCheckMillis;

    private boolean guideFinishHookInvoked;

    @Override
    public void onSpecializedHeartbeat(long nowMillis, long deltaMillis) {
        lastGuideHeartbeatMillis = nowMillis;
    }

    @Override
    public void onSpecializedTimeout(long nowMillis) {
        lastGuideTimeoutCheckMillis = nowMillis;
    }

    @Override
    public void onBattleFinished() {
        guideFinishHookInvoked = true;
    }

    /**
     * 返回最近一次特化心跳时刻。
     *
     * @return 心跳时刻（毫秒）
     */
    public long getLastGuideHeartbeatMillis() {
        return lastGuideHeartbeatMillis;
    }

    /**
     * 返回最近一次特化超时检查时刻。
     *
     * @return 超时检查时刻（毫秒）
     */
    public long getLastGuideTimeoutCheckMillis() {
        return lastGuideTimeoutCheckMillis;
    }

    /**
     * 返回结束钩子是否已触发。
     *
     * @return 已触发时返回 true
     */
    public boolean isGuideFinishHookInvoked() {
        return guideFinishHookInvoked;
    }
}
