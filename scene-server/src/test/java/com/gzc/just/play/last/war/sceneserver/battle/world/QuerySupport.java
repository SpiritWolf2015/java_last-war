package com.gzc.just.play.last.war.sceneserver.battle.world;

import com.gzc.just.play.last.war.sceneserver.battle.system.AttributeService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleMathService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleUnitAccessFallbackService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleUnitImpactService;
import com.gzc.just.play.last.war.sceneserver.battle.system.CampRelationService;
import com.gzc.just.play.last.war.sceneserver.battle.system.GameObjectService;
import com.gzc.just.play.last.war.sceneserver.battle.system.GameUnitNotifyService;
import com.gzc.just.play.last.war.sceneserver.battle.system.GameUnitQueryService;
import com.gzc.just.play.last.war.sceneserver.battle.system.HeroServices;
import com.gzc.just.play.last.war.sceneserver.battle.system.PassiveEffectService;
import com.gzc.just.play.last.war.sceneserver.battle.system.PositionService;
import com.gzc.just.play.last.war.sceneserver.battle.system.SkillStateService;
import com.gzc.just.play.last.war.sceneserver.battle.system.Vector3Service;
import com.gzc.just.play.last.war.sceneserver.effect.factory.BattleEffectFactory;
import com.gzc.just.play.last.war.sceneserver.move.astar.AStarPathFinder;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveConfigServices;
import com.gzc.just.play.last.war.sceneserver.process.BattleUnitBehaviorService;
import com.gzc.just.play.last.war.sceneserver.process.BattleUnitCombatService;
import com.gzc.just.play.last.war.sceneserver.process.BattleUnitMovementService;
import com.gzc.just.play.last.war.sceneserver.process.DamageService;
import com.gzc.just.play.last.war.sceneserver.process.NpcAiKindService;
import com.gzc.just.play.last.war.sceneserver.process.NpcService;
import com.gzc.just.play.last.war.sceneserver.process.UnitCapabilityProvider;
import com.gzc.just.play.last.war.sceneserver.process.UnitCapabilityProviderAccess;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessAStarPathResultQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessAStarPathResultWriteDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessDamageResultQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameObjectCampQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameObjectQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameUnitQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessHeroQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessNpcQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessPositionQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessWorldPointQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessWorldPointWriteDao;
import com.gzc.just.play.last.war.sceneserver.skill.factory.BattleSkillFactory;

/** 查询 / 能力域承接者的单测公共构造，避免每个测试文件重复 new 一串无状态 service。 */
public final class QuerySupport {

    private QuerySupport() {
    }

    public static GameUnitQueryDao dao() {
        return new GameUnitQueryDao();
    }

    /** 带装配期回退服务的单位查询服务，供 standalone 夹具统一创建。 */
    public static GameUnitQueryService unitQuery() {
        GameUnitQueryService service = new GameUnitQueryService(new SkillStateService(),
            new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
                BattleValueFactoryServices.DAO), new BattleMathService(BattleValueFactoryServices.DAO),
                    BattleValueFactoryServices.DAO);
        service.bindAccessFallback(access());
        return service;
    }

    /** 已绑定本场增益状态载体工厂的能力域提供者，供 standalone 夹具使用。 */
    public static UnitCapabilityProviderAccess provider() {
        UnitCapabilityProviderAccess provider = new UnitCapabilityProvider(new ProcessGameUnitQueryDao());
        provider.bindBuffManagerFactory(buffManagerFactory());
        return provider;
    }

    /** 增益状态载体工厂，其效果工厂持有独立的能力域提供者与访问回退服务。 */
    public static BuffManagerFactory buffManagerFactory() {
        BattleEffectFactory effectFactory =
            new BattleEffectFactory(new UnitCapabilityProvider(new ProcessGameUnitQueryDao()),
                new GameUnitQueryService(new SkillStateService(),
                    new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
                        BattleValueFactoryServices.DAO),
                        new BattleMathService(BattleValueFactoryServices.DAO), BattleValueFactoryServices.DAO),
                        new AttributeService(new BattleMathService(BattleValueFactoryServices.DAO)),
                            new GameUnitTableDao(),
                    new GameUnitWriteDao(new SkillStateAccessImpl()),
                    new PassiveEffectService(),
                        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
                            BattleValueFactoryServices.DAO),
                            new BattleMathService(BattleValueFactoryServices.DAO), PassiveConfigServices.SKILL);
        effectFactory.bindAccessFallback(access());
        DamageService damage = new DamageService(new ProcessDamageResultQueryDao(), new ProcessGameUnitQueryDao(),
            new GameUnitQueryService(new SkillStateService(),
                new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
                    BattleValueFactoryServices.DAO),
                    new BattleMathService(BattleValueFactoryServices.DAO), BattleValueFactoryServices.DAO),
                    new AttributeService(new BattleMathService(BattleValueFactoryServices.DAO)),
                        new CampRelationService(new ProcessGameObjectCampQueryDao()),
                        new BattleMathService(BattleValueFactoryServices.DAO), new BattleUnitImpactService(),
                            BattleValueFactoryServices.DAO);
        damage.bindCombatService(combatService());
        effectFactory.bindDamageService(damage);
        return new BuffManagerFactory(effectFactory);
    }

    /** 携带已绑定能力域提供者与访问回退服务的效果运行时工厂。 */
    public static BattleEffectFactory factory() {
        BattleEffectFactory factory = new BattleEffectFactory(provider(),
            new GameUnitQueryService(new SkillStateService(),
                new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
                    BattleValueFactoryServices.DAO),
                    new BattleMathService(BattleValueFactoryServices.DAO), BattleValueFactoryServices.DAO),
            new AttributeService(new BattleMathService(BattleValueFactoryServices.DAO)), new GameUnitTableDao(),
                new GameUnitWriteDao(new SkillStateAccessImpl()),
                new PassiveEffectService(),
                    new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
                        BattleValueFactoryServices.DAO),
                        new BattleMathService(BattleValueFactoryServices.DAO), PassiveConfigServices.SKILL);
        factory.bindAccessFallback(access());
        DamageService damage = new DamageService(new ProcessDamageResultQueryDao(), new ProcessGameUnitQueryDao(),
            new GameUnitQueryService(new SkillStateService(),
                new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
                    BattleValueFactoryServices.DAO),
                    new BattleMathService(BattleValueFactoryServices.DAO), BattleValueFactoryServices.DAO),
                    new AttributeService(new BattleMathService(BattleValueFactoryServices.DAO)),
                        new CampRelationService(new ProcessGameObjectCampQueryDao()),
                        new BattleMathService(BattleValueFactoryServices.DAO), new BattleUnitImpactService(),
                            BattleValueFactoryServices.DAO);
        damage.bindCombatService(combatService());
        factory.bindDamageService(damage);
        return factory;
    }

    /** 携带已绑定访问回退服务的技能运行时工厂，供 standalone 夹具使用。 */
    public static BattleSkillFactory skillFactory() {
        return new BattleSkillFactory(factory(), access());
    }

    /** 携带同族回退能力的战斗能力域 service，供 standalone 夹具使用。 */
    public static BattleUnitCombatService combatService() {
        UnitCapabilityProviderAccess provider = new UnitCapabilityProvider(new ProcessGameUnitQueryDao());
        return new BattleUnitCombatService(provider,
            new BattleUnitBehaviorService(new NpcAiKindService(new NpcService(new BattlePojoQueryDao(),
                new ProcessNpcQueryDao(), new ProcessPositionQueryDao(), BattleValueFactoryServices.DAO),
                new ProcessNpcQueryDao(), new ProcessGameUnitQueryDao()),
                new ProcessNpcQueryDao(), new ProcessWorldPointQueryDao(),
                new ProcessWorldPointWriteDao(), new BattlePojoQueryDao(), new NpcService(new BattlePojoQueryDao(),
                    new ProcessNpcQueryDao(), new ProcessPositionQueryDao(), BattleValueFactoryServices.DAO),
                    new ProcessGameUnitQueryDao(), new ProcessHeroQueryDao(),
                        new GameUnitQueryService(new SkillStateService(),
                            new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
                                BattleValueFactoryServices.DAO),
                                new BattleMathService(BattleValueFactoryServices.DAO), BattleValueFactoryServices.DAO),
                        new GameUnitTableDao(),
                            new GameUnitWriteDao(new SkillStateAccessImpl()), BattleValueFactoryServices.DAO,
                                HeroServices.SERVICE),
            new BattleUnitMovementService(provider, new ProcessAStarPathResultQueryDao(),
                new ProcessWorldPointWriteDao(),
                new AStarPathFinder(new ProcessAStarPathResultWriteDao()),
                new GameUnitNotifyService(), new Vector3Service(new Vector3WriteDao(),
                    BattleValueFactoryServices.DAO), new BattlePojoQueryDao(),
                    new ProcessGameUnitQueryDao(), new GameUnitQueryService(new SkillStateService(),
                        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
                            BattleValueFactoryServices.DAO),
                            new BattleMathService(BattleValueFactoryServices.DAO), BattleValueFactoryServices.DAO),
                        new GameUnitWriteDao(new SkillStateAccessImpl()),
                            new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
                                BattleValueFactoryServices.DAO),
                                new ProcessPositionQueryDao(), new BattleUnitImpactService(),
                                    BattleValueFactoryServices.DAO),
            new ProcessNpcQueryDao(), new GameUnitNotifyService(), new BattlePojoQueryDao(),
                new ProcessGameUnitQueryDao(), new ProcessHeroQueryDao(),
                    new GameUnitQueryService(new SkillStateService(),
                        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
                            BattleValueFactoryServices.DAO),
                            new BattleMathService(BattleValueFactoryServices.DAO), BattleValueFactoryServices.DAO),
                    new AttributeService(new BattleMathService(BattleValueFactoryServices.DAO)), new GameUnitTableDao(),
                        new GameUnitWriteDao(new SkillStateAccessImpl()),
                            new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
                                BattleValueFactoryServices.DAO),
                                new BattleMathService(BattleValueFactoryServices.DAO));
    }

    public static BattleUnitAccessFallbackService access() {
        UnitCapabilityProviderAccess provider = new UnitCapabilityProvider(new ProcessGameUnitQueryDao());
        BattleEffectFactory effectFactory = new BattleEffectFactory(provider,
            new GameUnitQueryService(new SkillStateService(),
                new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
                    BattleValueFactoryServices.DAO),
                    new BattleMathService(BattleValueFactoryServices.DAO), BattleValueFactoryServices.DAO),
            new AttributeService(new BattleMathService(BattleValueFactoryServices.DAO)), new GameUnitTableDao(),
                new GameUnitWriteDao(new SkillStateAccessImpl()),
                new PassiveEffectService(),
                    new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
                        BattleValueFactoryServices.DAO),
                        new BattleMathService(BattleValueFactoryServices.DAO), PassiveConfigServices.SKILL);
        BattleUnitCombatService combat = combatService();
        BattleUnitBehaviorService behavior = new BattleUnitBehaviorService(
            new NpcAiKindService(new NpcService(new BattlePojoQueryDao(), new ProcessNpcQueryDao(),
                new ProcessPositionQueryDao(), BattleValueFactoryServices.DAO),
                    new ProcessNpcQueryDao(), new ProcessGameUnitQueryDao()),
                new ProcessNpcQueryDao(),
            new ProcessWorldPointQueryDao(), new ProcessWorldPointWriteDao(), new BattlePojoQueryDao(),
                new NpcService(new BattlePojoQueryDao(),
                            new ProcessNpcQueryDao(), new ProcessPositionQueryDao(), BattleValueFactoryServices.DAO),
                        new ProcessGameUnitQueryDao(),
                    new ProcessHeroQueryDao(), new GameUnitQueryService(new SkillStateService(),
                        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
                            BattleValueFactoryServices.DAO),
                            new BattleMathService(BattleValueFactoryServices.DAO), BattleValueFactoryServices.DAO),
                        new GameUnitTableDao(),
                        new GameUnitWriteDao(new SkillStateAccessImpl()), BattleValueFactoryServices.DAO,
                            HeroServices.SERVICE);
        BattleUnitMovementService movement =
            new BattleUnitMovementService(provider, new ProcessAStarPathResultQueryDao(),
                new ProcessWorldPointWriteDao(),
                new AStarPathFinder(new ProcessAStarPathResultWriteDao()), new GameUnitNotifyService(),
                    new Vector3Service(new Vector3WriteDao(), BattleValueFactoryServices.DAO),
                        new BattlePojoQueryDao(), new ProcessGameUnitQueryDao(),
                        new GameUnitQueryService(new SkillStateService(),
                            new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
                                BattleValueFactoryServices.DAO),
                                new BattleMathService(BattleValueFactoryServices.DAO), BattleValueFactoryServices.DAO),
                            new GameUnitWriteDao(new SkillStateAccessImpl()),
                                new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
                                    BattleValueFactoryServices.DAO),
                                    new ProcessPositionQueryDao(), new BattleUnitImpactService(),
                                        BattleValueFactoryServices.DAO);
        BattleUnitAccessFallbackService access = new BattleUnitAccessFallbackService(
            combat, behavior, movement,
            new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
                BattleValueFactoryServices.DAO),
                new SkillStateService(), new BattleMathService(BattleValueFactoryServices.DAO), dao(),
            effectFactory, new Vector3Service(new Vector3WriteDao(), BattleValueFactoryServices.DAO),
                new CampRelationService(new ProcessGameObjectCampQueryDao()),
                    new PositionService(BattleValueFactoryServices.DAO),
            new AttributeService(new BattleMathService(BattleValueFactoryServices.DAO)),
                new GameUnitWriteDao(new SkillStateAccessImpl()),
                HeroServices.SERVICE);
        behavior.bindCombatService(combat);
        behavior.bindMovementService(movement);
        effectFactory.bindAccessFallback(access);
        DamageService damage = new DamageService(new ProcessDamageResultQueryDao(), new ProcessGameUnitQueryDao(),
            new GameUnitQueryService(new SkillStateService(),
                new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
                    BattleValueFactoryServices.DAO),
                    new BattleMathService(BattleValueFactoryServices.DAO), BattleValueFactoryServices.DAO),
                    new AttributeService(new BattleMathService(BattleValueFactoryServices.DAO)),
                        new CampRelationService(new ProcessGameObjectCampQueryDao()),
                        new BattleMathService(BattleValueFactoryServices.DAO), new BattleUnitImpactService(),
                            BattleValueFactoryServices.DAO);
        damage.bindCombatService(combat);
        effectFactory.bindDamageService(damage);
        return access;
    }
}
