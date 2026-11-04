package com.gzc.just.play.last.war.sceneserver.battle.di;

import dagger.Module;
import dagger.Provides;

import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.manager.GuideBattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleInfo;

/**
 * 战斗根对象的装配模块：由每场入参创建战斗根对象。
 *
 * <p>现阶段战斗根对象内部仍用字段初始化器装配战斗级 service（阶段 4 才逐个迁入对象图），
 * 故此处只负责「创建并绑定」这一步，保证每场战斗从图中拿到独立实例。
 */
@Module
public final class BattleSessionModule {

    /**
     * 由每场入参创建战斗根对象。
     *
     * @param seed 本场战斗的创建入参
     * @return 本场战斗的战斗根对象
     */
    @Provides
    @BattleScope
    BattleSession provideBattleSession(BattleSeed seed) {
        if (seed.getBattleType() == BattleInfo.BattleType.GUIDE1) {
            return new GuideBattleSession(seed.getBattleId(), seed.getBattleName(), seed.getMiniBattleObjNum());
        }
        return new BattleSession(seed.getBattleId(), seed.getBattleName(), seed.getMiniBattleObjNum());
    }
}
