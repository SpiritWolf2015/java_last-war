package com.gzc.just.play.last.war.sceneserver.battle.world;

import javax.inject.Inject;

import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.di.BattleSeed;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.model.SceneBattleType;
import com.gzc.just.play.last.war.sceneserver.battle.system.GuideBattleEventRule;

/**
 * 引导战特化能力承载者。
 *
 * <p>早构造、不依赖战斗根对象；所需能力承载者由装配末尾经具名 bind 注入，解决 bundle 构造期
 * 需要本承载者、而本承载者又需要 bundle 的构造循环。特化判定由装配期写入的标志承接，
 * 供单位对象图按能力域注入。
 */
@BattleScope
public class BattleGuideAccessImpl implements BattleGuideAccess, InBattleService {

    /** 装配末尾注入的部分能力承载者（无契约窄接口）。 */
    private BattleGuidePartialAccess partialGateway;

    /** 装配末尾注入的单位能力发布承载者。 */
    private BattleCapabilityBundle capabilityBundle;

    /** 装配期按 GuideBattleSession 实例类型写入，运行期只读。 */
    private final boolean guideSpecialized;

    @Inject
    public BattleGuideAccessImpl(BattleSeed seed) {
        this(seed.getBattleType() == SceneBattleType.GUIDE1);
    }

    public BattleGuideAccessImpl(boolean guideSpecialized) {
        this.guideSpecialized = guideSpecialized;
    }

    /** 注入部分能力承载者；由 BattleAssembler 在承载者构造完成后调用。 */
    public void bindPartialGateway(BattleGuidePartialAccess partialGateway) {
        this.partialGateway = partialGateway;
    }

    /** 注入单位能力发布承载者；由 BattleAssembler 在 bundle 构造完成后调用。 */
    public void bindCapabilityBundle(BattleCapabilityBundle capabilityBundle) {
        this.capabilityBundle = capabilityBundle;
    }

    @Override
    public void onGuideHeroDead(long heroObjGuid) {
        partialGateway.onGuideHeroDead(heroObjGuid);
    }

    @Override
    public boolean supportsGuideBattleSpecialization() {
        return guideSpecialized;
    }

    @Override
    public GuideBattleEventRule enableGuideBattleEventRule() {
        return partialGateway.enableGuideBattleEventRule();
    }

    @Override
    public void setGuideHeroInvincible(long heroObjGuid, boolean invincible) {
        partialGateway.setGuideHeroInvincible(heroObjGuid, invincible);
    }

    @Override
    public void allowGuideBuildingTypeBeHurt(int npcTypeId, int objType, int atkType) {
        partialGateway.allowGuideBuildingTypeBeHurt(npcTypeId, objType, atkType);
    }

    @Override
    public void enableGuideBornSoldierByStep(int mapId, int stepId) {
        capabilityBundle.enableGuideBornSoldierByStep(mapId, stepId);
    }

    @Override
    public void disableGuideBornSoldierByCloseStep(int closeStepId) {
        capabilityBundle.disableGuideBornSoldierByCloseStep(closeStepId);
    }
}
