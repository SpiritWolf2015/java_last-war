package com.gzc.just.play.last.war.sceneserver.battle.manager;

import javax.inject.Inject;

import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;

/**
 * 默认战斗的生命周期特化钩子：CSSBattle 路径没有仅引导使用的钩子，逐字保持空实现。
 */
@BattleScope
public class DefaultSpecializedLifecycle implements BattleSpecializedLifecycle, InBattleService {
    @Inject
    public DefaultSpecializedLifecycle() {
    }

    @Override
    public void onSpecializedHeartbeat(long nowMillis, long deltaMillis) {
        // 默认 CSSBattle 路径没有仅引导使用的心跳钩子
    }

    @Override
    public void onSpecializedTimeout(long nowMillis) {
        // 默认 CSSBattle 路径没有仅引导使用的超时钩子
    }

    @Override
    public void onBattleFinished() {
        // 默认 CSSBattle 路径没有仅引导使用的结束钩子
    }
}
