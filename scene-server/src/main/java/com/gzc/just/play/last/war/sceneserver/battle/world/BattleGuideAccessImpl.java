package com.gzc.just.play.last.war.sceneserver.battle.world;

import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.system.GuideBattleEventRule;

/**
 * 引导战特化能力承载者。
 *
 * <p>早构造、只依赖战斗根对象；运行期把能力方法委托回根对象，供单位对象图按能力域注入。
 */
public class BattleGuideAccessImpl implements BattleGuideAccess, InBattleService {

    private final BattleSession session;

    public BattleGuideAccessImpl(BattleSession session) {
        this.session = session;
    }

    @Override
    public void onGuideHeroDead(long heroObjGuid) {
        session.getPartialGateway().onGuideHeroDead(heroObjGuid);
    }

    @Override
    public boolean supportsGuideBattleSpecialization() {
        return session.supportsGuideBattleSpecialization();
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
        session.enableGuideBornSoldierByStep(mapId, stepId);
    }

    @Override
    public void disableGuideBornSoldierByCloseStep(int closeStepId) {
        session.disableGuideBornSoldierByCloseStep(closeStepId);
    }
}
