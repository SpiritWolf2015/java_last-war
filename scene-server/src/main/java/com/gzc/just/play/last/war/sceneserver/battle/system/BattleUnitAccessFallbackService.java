package com.gzc.just.play.last.war.sceneserver.battle.system;

import javax.inject.Inject;

import com.gzc.just.play.last.war.sceneserver.ai.AiBehaviorAccess;
import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleCombatAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleEffectChainAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleMovementAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleUnitBehaviorAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameUnitQueryDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameUnitWriteDao;
import com.gzc.just.play.last.war.sceneserver.buff.BuffManagerAccess;
import com.gzc.just.play.last.war.sceneserver.config.BuffType;
import com.gzc.just.play.last.war.sceneserver.effect.factory.BattleEffectFactory;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Vector3;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.process.ProcessUnitBehaviorAccess;
import com.gzc.just.play.last.war.sceneserver.process.ProcessUnitCombatAccess;
import com.gzc.just.play.last.war.sceneserver.process.ProcessUnitMovementAccess;
import com.gzc.just.play.last.war.sceneserver.process.UnitCapabilityProviderAccess;
import com.gzc.just.play.last.war.sceneserver.skill.SkillState;

/**
 * 单位能力域入口的无 session 兜底与值换算承接者（由 GameUnitQueryService 按职责下沉）。
 *
 * <p>本场三个能力域 service 与三个值换算 service 由 @Inject 构造注入，无 session 时
 * 返回图构造的实例，逐字保持原有 {@code session != null ? session : new XxxService(...)}
 * 兜底语义，SHALL NOT 在运行期手工 new 三层契约类。
 *
 * <p>另承接技能运行期对象所需的叶子 service 与效果工厂，经 bindAccessFallback 逐级下传，
 * 使 Skill / SkillEffect 等运行期对象 SHALL NOT 手工 new 三层契约类。
 */
@BattleScope
public class BattleUnitAccessFallbackService implements InBattleService {
    private final ProcessUnitCombatAccess combatService;

    private final ProcessUnitBehaviorAccess behaviorService;

    private final ProcessUnitMovementAccess movementService;

    private final GameObjectService gameObjectService;

    private final SkillStateService skillStateService;

    private final BattleMathService battleMathService;

    private final GameUnitQueryDao queryDao;

    private final BattleEffectFactory effectFactory;

    private final Vector3Service vector3Service;

    private final CampRelationService campRelationService;

    private final PositionService positionService;

    private final AttributeService attributeService;

    private final GameUnitWriteDao gameUnitWriteDao;

    private final HeroService heroService;

    @Inject
    public BattleUnitAccessFallbackService(ProcessUnitCombatAccess combatService,
        ProcessUnitBehaviorAccess behaviorService, ProcessUnitMovementAccess movementService,
        GameObjectService gameObjectService, SkillStateService skillStateService,
        BattleMathService battleMathService, GameUnitQueryDao queryDao,
        BattleEffectFactory effectFactory, Vector3Service vector3Service,
        CampRelationService campRelationService, PositionService positionService,
        AttributeService attributeService, GameUnitWriteDao gameUnitWriteDao, HeroService heroService) {
        this.combatService = combatService;
        this.behaviorService = behaviorService;
        this.movementService = movementService;
        this.gameObjectService = gameObjectService;
        this.skillStateService = skillStateService;
        this.battleMathService = battleMathService;
        this.queryDao = queryDao;
        this.effectFactory = effectFactory;
        this.vector3Service = vector3Service;
        this.campRelationService = campRelationService;
        this.positionService = positionService;
        this.attributeService = attributeService;
        this.gameUnitWriteDao = gameUnitWriteDao;
        this.heroService = heroService;
    }

    /** 读取本场效果运行时工厂，供技能运行期对象级联取用。 */
    public BattleEffectFactory effectFactory() {
        return effectFactory;
    }

    /** 读取本场能力域提供者，供技能运行期对象级联取用。 */
    public UnitCapabilityProviderAccess capabilityProvider() {
        return effectFactory.capabilityProvider();
    }

    /** 读取本场游戏对象坐标换算 service。 */
    public GameObjectService gameObjectService() {
        return gameObjectService;
    }

    /** 读取本场技能状态 service。 */
    public SkillStateService skillStateService() {
        return skillStateService;
    }

    /** 读取本场战斗数学 service。 */
    public BattleMathService battleMathService() {
        return battleMathService;
    }

    /** 读取本场向量运算 service。 */
    public Vector3Service vector3Service() {
        return vector3Service;
    }

    /** 读取本场阵营关系 service。 */
    public CampRelationService campRelationService() {
        return campRelationService;
    }

    /** 读取本场位置运算 service。 */
    public PositionService positionService() {
        return positionService;
    }

    /** 读取本场属性换算 service。 */
    public AttributeService attributeService() {
        return attributeService;
    }

    /** 读取本场单位写入 dao。 */
    public GameUnitWriteDao gameUnitWriteDao() {
        return gameUnitWriteDao;
    }

    /** 读取本场英雄 service。 */
    public HeroService heroService() {
        return heroService;
    }

    /** 取得战斗能力域，无 session 时回落到本场战斗能力域 service。 */
    public BattleCombatAccess getCombatAccess(GameUnit unit) {
        BattleCombatAccess session = unit == null ? null : unit.getBattleSession();
        return session != null ? session : combatService;
    }

    /** 取得行为能力域，无 session 时回落到本场行为能力域 service。 */
    public BattleUnitBehaviorAccess getBehaviorAccess(GameUnit unit) {
        BattleUnitBehaviorAccess session = unit == null ? null : unit.getBattleSession();
        return session != null ? session : behaviorService;
    }

    /** 取得移动能力域，无 session 时回落到本场移动能力域 service。 */
    public BattleMovementAccess getMovementAccess(GameUnit unit) {
        BattleMovementAccess session = unit == null ? null : unit.getBattleSession();
        return session != null ? session : movementService;
    }

    public Position getEmitPosition(GameUnit unit) {
        return queryDao.applyPositionOffset(gameObjectService.getPosition(unit), unit.getEmitPosOffsetOverride());
    }

    public Position getOnHitPosition(GameUnit unit) {
        return queryDao.applyPositionOffset(gameObjectService.getPosition(unit), unit.getOnHitPosOffsetOverride());
    }

    public boolean isInSkillSyncState(GameUnit unit) {
        SkillState state = unit.getSkillSyncState();
        return state != null && skillStateService.isRunning(state);
    }

    public int getLifeStealPermilleInt(GameUnit unit) {
        return battleMathService.truncToInt(unit.getLifeSteal());
    }

    public int getSpellVampPermilleInt(GameUnit unit) {
        return battleMathService.truncToInt(unit.getSpellVamp());
    }

    public float getDirectionAngle(GameUnit unit) {
        Vector3 dir = gameObjectService.getDirection(unit);
        if (dir == null) {
            return 0.0f;
        }
        return (float) Math.atan2(dir.z, dir.x);
    }

    public boolean isCasting(GameUnit unit) {
        SkillState state = unit.getSkillSyncState();
        return state != null && skillStateService.isRunning(state);
    }
    /** 取得本场效果链能力，供 capabilityOf 等就近入口复用。 */
    private com.gzc.just.play.last.war.sceneserver.battle.world.BattleEffectChainAccess getEffectChain(GameUnit unit) {
        return unit == null ? null : unit.getBattleSession();
    }
    public UnitCapabilityProviderAccess capabilityOf(GameUnit unit) {
        BattleEffectChainAccess chain = getEffectChain(unit);
        return chain == null ? null : chain.capabilityProvider();
    }

    public BuffManagerAccess getBuffManager(GameUnit unit) {
        UnitCapabilityProviderAccess provider = capabilityOf(unit);
        return provider != null ? provider.getBuffManager(unit) : null;
    }

    public AiBehaviorAccess getAiController(GameUnit unit) {
        UnitCapabilityProviderAccess provider = capabilityOf(unit);
        return provider != null ? provider.getAiController(unit) : null;
    }

    public boolean hasBuffType(GameUnit unit, BuffType buffType) {
        UnitCapabilityProviderAccess provider = capabilityOf(unit);
        return provider != null && provider.getBuffManager(unit).hasBuffType(buffType);
    }
    public boolean isInvisibleForSight(GameUnit unit) {
        return unit.getSightInvisibleCounter() > 0 || hasBuffType(unit, BuffType.STEALTH);
    }

}
