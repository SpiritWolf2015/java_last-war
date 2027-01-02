package com.gzc.just.play.last.war.sceneserver.battle.world;

import javax.inject.Inject;

import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.buff.BuffManagerAccess;
import com.gzc.just.play.last.war.sceneserver.buff.UnitBuffState;
import com.gzc.just.play.last.war.sceneserver.effect.factory.BattleEffectFactory;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * 单位增益状态载体的 service 层工厂（单轨化批 B 从 UnitCapabilityProviderAccess 拆出）。
 *
 * <p>承接 getBuffManager 的懒创建分支：运行期状态载体 UnitBuffState 不是四层契约类，
 * 由本工厂以本场效果工厂构造。本类由 @BattleScope 编译期图构造，SHALL NOT 由 new 产生。
 */
@BattleScope
public final class BuffManagerFactory implements InBattleService {

    private final BattleEffectFactory effectFactory;

    @Inject
    public BuffManagerFactory(BattleEffectFactory effectFactory) {
        this.effectFactory = effectFactory;
    }

    /**
     * 按单位懒创建增益状态载体。
     *
     * @param unit 归属单位
     * @return 该单位的增益状态载体
     */
    public BuffManagerAccess create(GameUnit unit) {
        return new UnitBuffState(unit, effectFactory);
    }
}
