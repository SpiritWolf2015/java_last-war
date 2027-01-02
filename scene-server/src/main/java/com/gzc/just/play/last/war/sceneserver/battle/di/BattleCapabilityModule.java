package com.gzc.just.play.last.war.sceneserver.battle.di;

import dagger.Module;
import dagger.Provides;

import com.gzc.just.play.last.war.sceneserver.battle.system.BattleInfoAccess;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleInfoService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleUserInfoAccess;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleUserInfoService;
import com.gzc.just.play.last.war.sceneserver.battle.system.GameObjectService;
import com.gzc.just.play.last.war.sceneserver.battle.system.GameUnitNotifyService;
import com.gzc.just.play.last.war.sceneserver.battle.system.GameUnitQueryAccess;
import com.gzc.just.play.last.war.sceneserver.battle.system.GameUnitQueryService;
import com.gzc.just.play.last.war.sceneserver.battle.system.HeroService;
import com.gzc.just.play.last.war.sceneserver.battle.system.HeroServiceAccess;
import com.gzc.just.play.last.war.sceneserver.battle.system.PassiveEffectConfigAccess;
import com.gzc.just.play.last.war.sceneserver.battle.system.PassiveEffectConfigService;
import com.gzc.just.play.last.war.sceneserver.battle.system.PassiveSkillConfigAccess;
import com.gzc.just.play.last.war.sceneserver.battle.system.PassiveSkillConfigService;
import com.gzc.just.play.last.war.sceneserver.battle.system.SightNotifyTargetAccess;
import com.gzc.just.play.last.war.sceneserver.battle.system.SightSystem;
import com.gzc.just.play.last.war.sceneserver.battle.system.Vector3Service;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleCombatAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleEffectChainAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleEffectChainAccessImpl;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleGuideAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleGuideAccessImpl;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleLifecycleAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleLifecycleAccessImpl;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleMessageGateway;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleMessageGatewayHandle;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleMovementAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleNotifyGatewayHandle;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleOutboundGateway;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattlePojoAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattlePojoQueryDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleUnitBehaviorAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleUnitCapabilityGatewayImpl;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleUnitSpaceLookup;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleUnitSpaceLookupImpl;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleValueFactoryAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleValueFactoryDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameObjectAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameUnitNotifyAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameUnitTableAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameUnitTableDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameUnitWriteAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameUnitWriteDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.NpcAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.SkillStateAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.SkillStateAccessImpl;
import com.gzc.just.play.last.war.sceneserver.battle.world.Vector3Access;
import com.gzc.just.play.last.war.sceneserver.process.BattleUnitBehaviorService;
import com.gzc.just.play.last.war.sceneserver.process.BattleUnitCombatService;
import com.gzc.just.play.last.war.sceneserver.process.BattleUnitMovementService;
import com.gzc.just.play.last.war.sceneserver.process.HeroGoodsSlotAccess;
import com.gzc.just.play.last.war.sceneserver.process.HeroGoodsSlotService;
import com.gzc.just.play.last.war.sceneserver.process.NpcService;
import com.gzc.just.play.last.war.sceneserver.process.ProcessUnitBehaviorAccess;
import com.gzc.just.play.last.war.sceneserver.process.ProcessUnitCombatAccess;
import com.gzc.just.play.last.war.sceneserver.process.ProcessUnitMovementAccess;
import com.gzc.just.play.last.war.sceneserver.process.SightNotifyAccess;
import com.gzc.just.play.last.war.sceneserver.process.SightNotifyService;
import com.gzc.just.play.last.war.sceneserver.process.UnitCapabilityProvider;
import com.gzc.just.play.last.war.sceneserver.process.UnitCapabilityProviderAccess;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameUnitQueryAccess;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameUnitQueryDao;

/**
 * 能力域窄接口绑定：把由图构造的具名承载者绑定到 {@code BattleCapabilityBundle} 的构造器参数。
 *
 * <p>单轨化批 3：这些承载者此前由 {@link BattleAssembler} 手工 new，现带 {@code @Inject}
 * 构造器入图；本模块只做接口→实现绑定，SHALL NOT 在 provider 内 new 三层契约类，
 * 后置 {@code bindXxx} 延迟解析仍由初始化阶段承接，避免把双向依赖写进构造图。
 */
@Module
public final class BattleCapabilityModule {

    /** 绑定战斗能力域到三 service 的聚合承载者。 */
    @Provides
    @BattleScope
    BattleCombatAccess provideCombatAccess(BattleUnitCapabilityGatewayImpl impl) {
        return impl;
    }

    /** 绑定移动能力域到聚合承载者。 */
    @Provides
    @BattleScope
    BattleMovementAccess provideMovementAccess(BattleUnitCapabilityGatewayImpl impl) {
        return impl;
    }

    /** 绑定单位行为能力域到聚合承载者。 */
    @Provides
    @BattleScope
    BattleUnitBehaviorAccess provideBehaviorAccess(BattleUnitCapabilityGatewayImpl impl) {
        return impl;
    }

    /** 绑定单位空间查询窄接口到具名承载者。 */
    @Provides
    @BattleScope
    BattleUnitSpaceLookup provideUnitSpaceLookup(BattleUnitSpaceLookupImpl impl) {
        return impl;
    }

    /** 绑定消息入站网关窄接口到具名句柄。 */
    @Provides
    @BattleScope
    BattleMessageGateway provideMessageGateway(BattleMessageGatewayHandle impl) {
        return impl;
    }

    /** 绑定效果链能力域到具名承载者。 */
    @Provides
    @BattleScope
    BattleEffectChainAccess provideEffectChainAccess(BattleEffectChainAccessImpl impl) {
        return impl;
    }

    /** 绑定生命周期能力域到具名承载者。 */
    @Provides
    @BattleScope
    BattleLifecycleAccess provideLifecycleAccess(BattleLifecycleAccessImpl impl) {
        return impl;
    }

    /** 绑定出站网关到通知网关句柄。 */
    @Provides
    @BattleScope
    BattleOutboundGateway provideOutboundGateway(BattleNotifyGatewayHandle impl) {
        return impl;
    }

    /** 绑定引导战特化能力域到具名承载者。 */
    @Provides
    @BattleScope
    BattleGuideAccess provideGuideAccess(BattleGuideAccessImpl impl) {
        return impl;
    }

    /** 绑定单位事件通知窄接口到本场 service 实现。 */
    @Provides
    @BattleScope
    GameUnitNotifyAccess provideGameUnitNotifyAccess(GameUnitNotifyService impl) {
        return impl;
    }

    /** 绑定向量运算窄接口到本场 service 实现。 */
    @Provides
    @BattleScope
    Vector3Access provideVector3Access(Vector3Service impl) {
        return impl;
    }

    /** 绑定战斗内 pojo 只读查询窄接口到本场 dao 实现。 */
    @Provides
    @BattleScope
    BattlePojoAccess provideBattlePojoAccess(BattlePojoQueryDao impl) {
        return impl;
    }

    /** 绑定 NPC 就近业务规则窄接口到本场 service 实现。 */
    @Provides
    @BattleScope
    NpcAccess provideNpcAccess(NpcService impl) {
        return impl;
    }

    /** 绑定 GameUnit 运行态查询窄接口到进程级 dao 实现。 */
    @Provides
    @BattleScope
    ProcessGameUnitQueryAccess provideProcessGameUnitQueryAccess(ProcessGameUnitQueryDao impl) {
        return impl;
    }

    /** 绑定英雄道具槽写入规则窄接口到 process service 实现。 */
    @Provides
    @BattleScope
    HeroGoodsSlotAccess provideHeroGoodsSlotAccess(HeroGoodsSlotService impl) {
        return impl;
    }

    /** 绑定单位运行态查询窄接口到本场 service 实现。 */
    @Provides
    @BattleScope
    GameUnitQueryAccess provideGameUnitQueryAccess(GameUnitQueryService impl) {
        return impl;
    }

    /** 绑定单位运行态具名更新窄接口到本场 dao 实现。 */
    @Provides
    @BattleScope
    GameUnitTableAccess provideGameUnitTableAccess(GameUnitTableDao impl) {
        return impl;
    }

    /** 绑定单位运行态具名写入窄接口到本场 dao 实现。 */
    @Provides
    @BattleScope
    GameUnitWriteAccess provideGameUnitWriteAccess(GameUnitWriteDao impl) {
        return impl;
    }

    /** 绑定技能状态判定窄接口到 service 实现。 */
    @Provides
    @BattleScope
    SkillStateAccess provideSkillStateAccess(SkillStateAccessImpl impl) {
        return impl;
    }

    /** 绑定场景对象读写窄接口到本场 service 实现。 */
    @Provides
    @BattleScope
    GameObjectAccess provideGameObjectAccess(GameObjectService impl) {
        return impl;
    }

    /** 绑定被动效果配置约束窄接口到纯函数 service 实现。 */
    @Provides
    @BattleScope
    PassiveEffectConfigAccess providePassiveEffectConfigAccess(PassiveEffectConfigService impl) {
        return impl;
    }
    /** 绑定被动技能配置约束窄接口到纯函数 service 实现。 */
    @Provides
    @BattleScope
    PassiveSkillConfigAccess providePassiveSkillConfigAccess(PassiveSkillConfigService impl) {
        return impl;
    }

    /** 绑定战斗信息能力窄接口到本场 service 实现。 */
    @Provides
    @BattleScope
    BattleInfoAccess provideBattleInfoAccess(BattleInfoService impl) {
        return impl;
    }

    /** 绑定战斗中用户信息能力窄接口到本场 service 实现。 */
    @Provides
    @BattleScope
    BattleUserInfoAccess provideBattleUserInfoAccess(BattleUserInfoService impl) {
        return impl;
    }

    /** 绑定战斗内值对象构造能力窄接口到本场 dao 实现。 */
    @Provides
    @BattleScope
    BattleValueFactoryAccess provideBattleValueFactoryAccess(BattleValueFactoryDao impl) {
        return impl;
    }

    /** 绑定英雄贫血化业务能力窄接口到本场 service 实现。 */
    @Provides
    @BattleScope
    HeroServiceAccess provideHeroServiceAccess(HeroService impl) {
        return impl;
    }

    /** 绑定视野通知窄接口到本场通知 service，供视野系统与 SightContext 持有。 */
    @Provides
    @BattleScope
    SightNotifyAccess provideSightNotifyAccess(SightNotifyService impl) {
        return impl;
    }

    /** 绑定绑定子对象补发入口窄接口到本场视野系统。 */
    @Provides
    @BattleScope
    SightNotifyTargetAccess provideSightNotifyTargetAccess(SightSystem impl) {
        return impl;
    }

    /** 绑定进程级战斗 service 具名窄接口，供战斗内承载者消除跨族字段引用。 */
    @Provides
    @BattleScope
    ProcessUnitCombatAccess provideProcessUnitCombatAccess(BattleUnitCombatService impl) {
        return impl;
    }

    /** 绑定进程级移动 service 具名窄接口。 */
    @Provides
    @BattleScope
    ProcessUnitMovementAccess provideProcessUnitMovementAccess(BattleUnitMovementService impl) {
        return impl;
    }

    /** 绑定进程级行为 service 具名窄接口。 */
    @Provides
    @BattleScope
    ProcessUnitBehaviorAccess provideProcessUnitBehaviorAccess(BattleUnitBehaviorService impl) {
        return impl;
    }

    /** 绑定单位能力域提供者的无契约全调用面窄接口到本场实现。 */
    @Provides
    @BattleScope
    UnitCapabilityProviderAccess provideUnitCapabilityProviderAccess(UnitCapabilityProvider impl) {
        return impl;
    }
}
