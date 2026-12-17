package com.gzc.just.play.last.war.sceneserver.battle.world;

import java.util.function.BiPredicate;

import com.gzc.just.play.last.war.sceneserver.ai.factory.BattleAiFactory;
import com.gzc.just.play.last.war.sceneserver.battle.combat.BattleUnitCombatService;
import com.gzc.just.play.last.war.sceneserver.battle.effect.BattleEffectChainFacade;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleController;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleRuntimeContext;
import com.gzc.just.play.last.war.sceneserver.battle.space.BattleSpaceService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleHurtRuleService;
import com.gzc.just.play.last.war.sceneserver.battle.system.GuideBattleEventRule;
import com.gzc.just.play.last.war.sceneserver.battle.system.SightSystem;
import com.gzc.just.play.last.war.sceneserver.effect.factory.BattleEffectFactory;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.factory.BattleUnitFactory;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * 五接口部分能力委托者：把 space / intent / effectChain / guide / lifecycle 五个窄接口里
 * 无门禁、无覆写、无根对象私有依赖的 18 个纯委托方法从 {@code BattleSession} 迁出。
 *
 * <p>阶段 B 3.3e：design D15 实测 51 个方法里 32 个受规则级硬约束 SHALL 保留在根对象
 * （11 个 {@code gateHelper} 线程门禁、12 个测试子类 / {@code GuideBattleSession} 覆写、
 * 9 个传 {@code this} / 调根对象私有方法 / 写字段 / 静态常量）。5 个接口都含保留方法，
 * 故本类 SHALL NOT implements 任何窄接口，只做部分能力委托；由 {@code BattleAssembler}
 * 装配、不入编译期图（与 design D8 / D13 一致）。
 */
public class BattlePartialCapabilityGatewayImpl implements InBattleController,
    BattleGuidePartialAccess, BattleLifecyclePartialAccess, BattleUnitSpacePartialAccess {

    private final BattleSpaceService spaceService;

    private final BattleHurtRuleService hurtRuleService;

    private final BattleEffectChainFacade effectChainFacade;

    private final BattleRuntimeContext runtimeContext;

    private final BattlePlayerRuntimeService playerRuntimeService;

    private final SightSystem sightSystem;

    private final BattleUnitFactory unitFactory;

    private final BattleAiFactory aiFactory;

    private final BattleEffectFactory effectFactory;

    private final BattleUnitCombatService combatService;

    /**
     * 由装配器注入本场战斗唯一的委托目标。
     *
     * @param spaceService 空间查询服务
     * @param hurtRuleService 受击规则服务
     * @param effectChainFacade 效果链门面
     * @param runtimeContext 随机源与 ID 序列
     * @param playerRuntimeService 玩家运行态服务
     * @param sightSystem 视野系统
     * @param unitFactory 单位工厂
     * @param aiFactory AI 工厂
     * @param effectFactory 效果工厂
     * @param combatService 单位战斗服务
     */
    public BattlePartialCapabilityGatewayImpl(BattleSpaceService spaceService,
        BattleHurtRuleService hurtRuleService, BattleEffectChainFacade effectChainFacade,
        BattleRuntimeContext runtimeContext, BattlePlayerRuntimeService playerRuntimeService,
        SightSystem sightSystem, BattleUnitFactory unitFactory, BattleAiFactory aiFactory,
        BattleEffectFactory effectFactory, BattleUnitCombatService combatService) {
        this.spaceService = spaceService;
        this.hurtRuleService = hurtRuleService;
        this.effectChainFacade = effectChainFacade;
        this.runtimeContext = runtimeContext;
        this.playerRuntimeService = playerRuntimeService;
        this.sightSystem = sightSystem;
        this.unitFactory = unitFactory;
        this.aiFactory = aiFactory;
        this.effectFactory = effectFactory;
        this.combatService = combatService;
    }

    public Position resetPos(Position desired,
        long ignoreObjGuid,
        boolean checkStatic,
        boolean checkDynamic,
        int maxRadiusCells) {
        return spaceService.resetPos(desired, ignoreObjGuid, checkStatic, checkDynamic, maxRadiusCells);
    }

    public Position resetPos(Position desired, long ignoreObjGuid, boolean checkStatic, boolean checkDynamic) {
        return spaceService.resetPos(desired, ignoreObjGuid, checkStatic, checkDynamic);
    }

    public double[] resetPosByPath(long moverObjGuid,
        double startX,
        double startZ,
        double endX,
        double endZ,
        boolean checkStatic,
        boolean checkDynamic) {
        return spaceService.resetPosByPath(moverObjGuid, startX, startZ, endX, endZ, checkStatic, checkDynamic);
    }

    public Position getFirstFreePosByPath(Position start,
        Position end,
        long ignoreObjGuid,
        boolean checkStatic,
        boolean checkDynamic) {
        return spaceService.getFirstFreePosByPath(start, end, ignoreObjGuid, checkStatic, checkDynamic);
    }

    public boolean checkObjCanBeHurt(GameUnit beHurtObj, GameUnit atkObj) {
        return hurtRuleService.checkObjCanBeHurt(beHurtObj, atkObj);
    }

    public GameUnit resolveMasterAsHeroForEffects(GameUnit master) {
        return effectChainFacade.resolveMasterAsHero(master);
    }

    public long nextStaticNpcObjGuid(int objIdx) {
        return runtimeContext.nextStaticNpcObjGuid(objIdx);
    }

    public HeroRuntime getHeroRuntime(long heroObjGuid) {
        return playerRuntimeService.getHeroRuntime(heroObjGuid);
    }

    public SightSystem getSightSystem() {
        return sightSystem;
    }

    public BattleUnitFactory getUnitFactory() {
        return unitFactory;
    }

    public BattleAiFactory getAiFactory() {
        return aiFactory;
    }

    public BattleEffectFactory getEffectFactory() {
        return effectFactory;
    }

    public void onGuideHeroDead(long heroObjGuid) {
        hurtRuleService.onGuideHeroDead(heroObjGuid);
    }

    /** 设置受击合法性检查器，委托到受击规则服务。 */
    public void setObjCanBeHurtChecker(BiPredicate<GameUnit, GameUnit> checker) {
        hurtRuleService.setObjCanBeHurtChecker(checker);
    }

    public GuideBattleEventRule enableGuideBattleEventRule() {
        return hurtRuleService.enableGuideBattleEventRule();
    }

    public void setGuideHeroInvincible(long heroObjGuid, boolean invincible) {
        hurtRuleService.setGuideHeroInvincible(heroObjGuid, invincible);
    }

    public void allowGuideBuildingTypeBeHurt(int npcTypeId, int objType, int atkType) {
        hurtRuleService.allowGuideBuildingTypeBeHurt(npcTypeId, objType, atkType);
    }

    public void beginReliving(GameUnit unit, long reliveEndTimeMillis) {
        combatService.beginReliving(unit, reliveEndTimeMillis);
    }

    public void endReliving(GameUnit unit) {
        combatService.endReliving(unit);
    }
}
