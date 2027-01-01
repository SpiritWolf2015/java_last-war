package com.gzc.just.play.last.war.sceneserver.battle.system;

import java.util.function.BiPredicate;
import javax.inject.Inject;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleIdentityAccess;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * battle 受击规则服务：统一承接 `CheckObjCanBeHurt` 与 GuideBattle 事件规则运行态。
 */
@BattleScope
public class BattleHurtRuleService implements InBattleService {

    /** 纯函数服务，由编译期图注入。 */
    private final BattleUnitImpactService battleUnitImpactService;

    private static final Logger LOGGER = LoggerFactory.getLogger(BattleHurtRuleService.class);

    private final BattleIdentityAccess session;

    /**
     * 对齐 C++ `CSSBattle::CheckObjCanBeHurt`：受击合法性检查（新手引导等特殊 battle 会用到）。
     * <p>
     * 默认为 null（允许受击）；若设置，则由该 checker 决定目标是否可受击。
     */
    private BiPredicate<GameUnit, GameUnit> objCanBeHurtChecker;

    /** 引导战斗事件规则（对齐 C++ `CSSGuideBattle::CheckObjCanBeHurt` 的脚本化阶段开关）。 */
    private GuideBattleEventRule guideBattleEventRule;

    @Inject
    public BattleHurtRuleService(BattleIdentityAccess session, BattleUnitImpactService battleUnitImpactService) {
        this.battleUnitImpactService = battleUnitImpactService;
        this.session = session;
    }

    public void setObjCanBeHurtChecker(BiPredicate<GameUnit, GameUnit> checker) {
        this.objCanBeHurtChecker = checker;
    }

    public GuideBattleEventRule getGuideBattleEventRuleIfPresent() {
        return guideBattleEventRule;
    }

    public GuideBattleEventRule enableGuideBattleEventRule() {
        if (guideBattleEventRule == null) {
            guideBattleEventRule = new GuideBattleEventRule(battleUnitImpactService);
        }
        this.objCanBeHurtChecker = guideBattleEventRule;
        return guideBattleEventRule;
    }

    public void setGuideHeroInvincible(long heroObjGuid, boolean invincible) {
        if (heroObjGuid <= 0) {
            return;
        }
        enableGuideBattleEventRule().setHeroInvincible(heroObjGuid, invincible);
    }

    public void onGuideHeroDead(long heroObjGuid) {
        if (heroObjGuid <= 0) {
            return;
        }
        GuideBattleEventRule rule = guideBattleEventRule;
        if (rule != null) {
            rule.onHeroDead(heroObjGuid);
        }
    }

    public void allowGuideBuildingBeHurt(long buildingObjGuid) {
        if (buildingObjGuid <= 0) {
            return;
        }
        enableGuideBattleEventRule().allowBuildingBeHurt(buildingObjGuid);
    }

    public void allowGuideBuildingTypeBeHurt(int npcTypeId, int objType, int atkType) {
        if (npcTypeId <= 0) {
            return;
        }
        enableGuideBattleEventRule().allowBuildingTypeBeHurt(npcTypeId, objType, atkType);
    }

    /**
     * 检查对象是否允许被攻击/扣血。
     * <p>
     * 默认为 true；当存在 checker 时以 checker 为准。
     */
    public boolean checkObjCanBeHurt(GameUnit beHurtObj, GameUnit atkObj) {
        BiPredicate<GameUnit, GameUnit> checker = this.objCanBeHurtChecker;
        if (checker == null) {
            return true;
        }
        try {
            return checker.test(beHurtObj, atkObj);
        } catch (Exception e) {
            LOGGER.warn("checkObjCanBeHurt checker threw exception, fallback to allow. battleId={}",
                session.getBattleId(),
                e);
            return true;
        }
    }
}
