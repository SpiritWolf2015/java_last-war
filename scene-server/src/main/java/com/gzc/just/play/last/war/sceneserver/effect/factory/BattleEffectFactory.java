package com.gzc.just.play.last.war.sceneserver.effect.factory;

import java.util.List;
import javax.inject.Inject;

import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.system.AttributeService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleMathService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleUnitAccessFallbackService;
import com.gzc.just.play.last.war.sceneserver.battle.system.GameUnitQueryAccess;
import com.gzc.just.play.last.war.sceneserver.battle.system.PassiveEffectService;
import com.gzc.just.play.last.war.sceneserver.battle.system.PassiveSkillConfigAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleEffectChainAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleNotifyGateway;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameObjectAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameUnitTableAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameUnitWriteAccess;
import com.gzc.just.play.last.war.sceneserver.buff.BuffInstance;
import com.gzc.just.play.last.war.sceneserver.config.EffectConfig;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillConfig;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillInstance;
import com.gzc.just.play.last.war.sceneserver.process.DamageService;
import com.gzc.just.play.last.war.sceneserver.process.UnitCapabilityProviderAccess;
import com.gzc.just.play.last.war.sceneserver.skill.Skill;
import com.gzc.just.play.last.war.sceneserver.skill.SkillEffect;
import com.gzc.just.play.last.war.sceneserver.skill.SkillEffectFactory;

/**
 * 效果运行时工厂：承接各 effect / BuffInstance / PassiveSkillInstance 的创建。
 *
 * <p>对齐 design D4 与 5.4：调用方 SHALL 经本工厂创建运行时对象，
 * SHALL NOT 再直接 new 或调用静态工厂入口。各 effect 的按配置分支创建逻辑由
 * {@link SkillEffectFactory} 实例承载（本工厂委托），后续 change 可整体迁入本类。
 *
 * <p>per-battle 实例：每场战斗一份，由 BattleSession 持有。
 */
@BattleScope
public class BattleEffectFactory implements InBattleService {

    /** 战斗数学纯函数服务，由编译期图注入。 */
    private final BattleMathService battleMathService;

    /** 场景对象读写窄接口，由编译期图注入。 */
    private final GameObjectAccess gameObjectAccess;

    /** 被动效果创建服务，由编译期图注入。 */
    private final PassiveEffectService passiveEffectService;

    /** 单位运行态具名写入窄接口，由编译期图注入。 */
    private final GameUnitWriteAccess gameUnitWriteAccess;

    /** 单位运行态具名更新窄接口，由编译期图注入。 */
    private final GameUnitTableAccess gameUnitTableAccess;

    /** 属性计算纯函数服务，由编译期图注入。 */
    private final AttributeService attributeService;

    /** 单位运行态查询窄接口，由编译期图注入。 */
    private final GameUnitQueryAccess gameUnitQueryAccess;

    /** 被动技能配置约束窄接口，由编译期图注入。 */
    private final PassiveSkillConfigAccess passiveSkillConfigAccess;
    private final SkillEffectFactory effectFactoryDelegate = new SkillEffectFactory();

    private final UnitCapabilityProviderAccess capabilityProvider;

    @Inject
    public BattleEffectFactory(UnitCapabilityProviderAccess capabilityProvider,
            GameUnitQueryAccess gameUnitQueryAccess,
        AttributeService attributeService, GameUnitTableAccess gameUnitTableAccess,
            GameUnitWriteAccess gameUnitWriteAccess, PassiveEffectService passiveEffectService,
                GameObjectAccess gameObjectAccess, BattleMathService battleMathService,
        PassiveSkillConfigAccess passiveSkillConfigAccess) {
        this.passiveSkillConfigAccess = passiveSkillConfigAccess;
        this.battleMathService = battleMathService;
        this.gameObjectAccess = gameObjectAccess;
        this.passiveEffectService = passiveEffectService;
        this.gameUnitWriteAccess = gameUnitWriteAccess;
        this.gameUnitTableAccess = gameUnitTableAccess;
        this.attributeService = attributeService;
        this.gameUnitQueryAccess = gameUnitQueryAccess;
        this.capabilityProvider = capabilityProvider;
        effectFactoryDelegate.bindCapabilityProvider(capabilityProvider);
    }

    /** 本场战斗的单位能力域访问回退服务，由装配期绑定，供运行期工厂逐级传递。 */
    private BattleUnitAccessFallbackService accessFallback;

    /** 装配期把本场战斗的能力域提供者转发给技能效果工厂（图构造时为同一实例）。 */
    public void bindCapabilityProvider(UnitCapabilityProviderAccess capabilityProvider) {
        effectFactoryDelegate.bindCapabilityProvider(capabilityProvider);
    }

    /**
     * 装配期绑定本场战斗的单位能力域访问回退服务。
     *
     * @param accessFallback 本场战斗由图构造的访问回退服务
     */
    public void bindAccessFallback(BattleUnitAccessFallbackService accessFallback) {
        this.accessFallback = accessFallback;
        effectFactoryDelegate.bindAccessFallback(accessFallback);
    }

    /** 装配期把本场伤害计算服务逐级下传给技能效果工厂。 */
    public void bindDamageService(DamageService damageService) {
        effectFactoryDelegate.bindDamageService(damageService);

        effectFactoryDelegate.bindAttributeService(attributeService);
        effectFactoryDelegate.bindGameObjectAccess(gameObjectAccess);
        effectFactoryDelegate.bindBattleMathService(battleMathService);
    }

    /**
     * 读取本场单位能力域访问回退服务，供运行期工厂逐级传递。
     *
     * @return 本场访问回退服务，未走装配期绑定时为 null
     */
    public BattleUnitAccessFallbackService accessFallback() {
        return accessFallback;
    }

    /** 读取本场能力域提供者，供运行时工厂传递。 */
    public UnitCapabilityProviderAccess capabilityProvider() {
        return capabilityProvider;
    }

    /**
     * 按效果配置创建效果实例。
     *
     * @param config 效果配置
     * @param caster 施法者
     * @param targets 目标列表
     * @param currentTime 当前时间
     * @return 效果实例；配置不支持时返回 null
     */
    public SkillEffect createEffect(EffectConfig config, GameUnit caster, List<GameUnit> targets, long currentTime) {
        return effectFactoryDelegate.createEffect(config, caster, targets, currentTime);
    }

    /**
     * 创建 Buff / Debuff 实例。
     *
     * @param buffId buff 实例 ID
     * @param effectConfig 效果配置
     * @param caster 施加者
     * @param target 受击者
     * @param startTime 开始时间
     * @param startSkillUnit 起始技能单位
     * @param sourceSkill 来源技能
     * @return Buff 实例
     */
    public BuffInstance createBuffInstance(int buffId, EffectConfig effectConfig, GameUnit caster, GameUnit target,
        long startTime, GameUnit startSkillUnit, Skill sourceSkill) {
        return new BuffInstance(buffId, effectConfig, caster, target, startTime, startSkillUnit,
            sourceSkill, accessFallback, gameUnitQueryAccess, gameUnitTableAccess, gameUnitWriteAccess);
    }

    /**
     * 创建被动技能实例。
     *
     * @param cfg 被动技能配置
     * @param session 本场战斗上下文
     * @return 被动技能实例
     */
    public PassiveSkillInstance createPassiveSkillInstance(PassiveSkillConfig cfg,
        BattleEffectChainAccess effectChain, BattleNotifyGateway notifyGateway) {
        return new PassiveSkillInstance(cfg, effectChain, notifyGateway, capabilityProvider, accessFallback,
            gameUnitQueryAccess, passiveEffectService, passiveSkillConfigAccess);
    }
}
