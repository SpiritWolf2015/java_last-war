package com.gzc.just.play.last.war.sceneserver.battle.world;

import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.system.GuideBattleEventRule;

/**
 * 引导战特化能力承载者。
 *
 * <p>早构造、只依赖战斗根对象；特化判定由装配期写入的标志承接，其余能力方法委托到具名承载者，
 * 供单位对象图按能力域注入。
 */
public class BattleGuideAccessImpl implements BattleGuideAccess, InBattleService {

    private final BattleSession session;

    /** 装配期按 GuideBattleSession 实例类型写入，运行期只读。 */
    private final boolean guideSpecialized;

    public BattleGuideAccessImpl(BattleSession session, boolean guideSpecialized) {
        this.session = session;
        this.guideSpecialized = guideSpecialized;
    }

    @Override
    public void onGuideHeroDead(long heroObjGuid) {
        session.getPartialGateway().onGuideHeroDead(heroObjGuid);
    }

    @Override
    public boolean supportsGuideBattleSpecialization() {
        return guideSpecialized;
    }

    @Override
    public GuideBattleEventRule enableGuideBattleEventRule() {
        return session.getPartialGateway().enableGuideBattleEventRule();
    }

    @Override
    public void setGuideHeroInvincible(long heroObjGuid, boolean invincible) {
        session.getPartialGateway().setGuideHeroInvincible(heroObjGuid, invincible);
    }

    @Override
    public void allowGuideBuildingTypeBeHurt(int npcTypeId, int objType, int atkType) {
        session.getPartialGateway().allowGuideBuildingTypeBeHurt(npcTypeId, objType, atkType);
    }

    @Override
    public void enableGuideBornSoldierByStep(int mapId, int stepId) {
        session.getCapabilityBundle().enableGuideBornSoldierByStep(mapId, stepId);
    }

    @Override
    public void disableGuideBornSoldierByCloseStep(int closeStepId) {
        session.getCapabilityBundle().disableGuideBornSoldierByCloseStep(closeStepId);
    }
}
