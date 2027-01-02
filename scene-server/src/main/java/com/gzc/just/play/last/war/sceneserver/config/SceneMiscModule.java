package com.gzc.just.play.last.war.sceneserver.config;

import dagger.Module;
import dagger.Provides;

import com.gzc.just.play.last.war.sceneserver.battle.system.BattleInfoAccess;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleInfoService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleUserInfoAccess;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleUserInfoService;
import com.gzc.just.play.last.war.sceneserver.battle.system.HeroService;
import com.gzc.just.play.last.war.sceneserver.battle.system.HeroServiceAccess;
import com.gzc.just.play.last.war.sceneserver.battle.system.PassiveEffectConfigAccess;
import com.gzc.just.play.last.war.sceneserver.battle.system.PassiveEffectConfigService;
import com.gzc.just.play.last.war.sceneserver.battle.system.PassiveSkillConfigAccess;
import com.gzc.just.play.last.war.sceneserver.battle.system.PassiveSkillConfigService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleValueFactoryAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleValueFactoryDao;
import com.gzc.just.play.last.war.sceneserver.process.PassiveSkillConfigStore;
import com.gzc.just.play.last.war.sceneserver.process.PassiveSkillConfigStoreImpl;

/**
 * 进程级杂项子图的窄接口绑定：把无状态纯函数承载者绑定到跨族调用方持有的窄接口。
 */
@Module
public final class SceneMiscModule {

    private SceneMiscModule() {
    }

    /** 绑定被动技能 / 被动效果配置表存储，供管理器按 copy-on-write 访问。 */
    @Provides
    @javax.inject.Singleton
    static PassiveSkillConfigStore providePassiveSkillConfigStore() {
        return new PassiveSkillConfigStoreImpl();
    }

    /** 绑定被动效果配置约束窄接口。 */
    @Provides
    static PassiveEffectConfigAccess providePassiveEffectConfigAccess(PassiveEffectConfigService impl) {
        return impl;
    }

    /** 绑定被动技能配置约束窄接口。 */
    @Provides
    static PassiveSkillConfigAccess providePassiveSkillConfigAccess(PassiveSkillConfigService impl) {
        return impl;
    }

    /** 绑定战斗信息能力窄接口。 */
    @Provides
    static BattleInfoAccess provideBattleInfoAccess(BattleInfoService impl) {
        return impl;
    }

    /** 绑定战斗中用户信息能力窄接口。 */
    @Provides
    static BattleUserInfoAccess provideBattleUserInfoAccess(BattleUserInfoService impl) {
        return impl;
    }

    /** 绑定战斗内值对象构造能力窄接口。 */
    @Provides
    static BattleValueFactoryAccess provideBattleValueFactoryAccess(BattleValueFactoryDao impl) {
        return impl;
    }

    /** 绑定英雄贫血化业务能力窄接口。 */
    @Provides
    static HeroServiceAccess provideHeroServiceAccess(HeroService impl) {
        return impl;
    }
}
