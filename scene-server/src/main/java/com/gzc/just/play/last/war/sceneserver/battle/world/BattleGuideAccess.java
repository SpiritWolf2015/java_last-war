package com.gzc.just.play.last.war.sceneserver.battle.world;

import com.gzc.just.play.last.war.sceneserver.battle.system.GuideBattleEventRule;

/**
 * 引导专属能力：引导战规则开关、受击与出兵脚本分支。
 */
public interface BattleGuideAccess {

    void onGuideHeroDead(long heroObjGuid);

    boolean supportsGuideBattleSpecialization();

    GuideBattleEventRule enableGuideBattleEventRule();

    void setGuideHeroInvincible(long heroObjGuid, boolean invincible);

    void allowGuideBuildingTypeBeHurt(int npcTypeId, int objType, int atkType);

    void enableGuideBornSoldierByStep(int mapId, int stepId);

    void disableGuideBornSoldierByCloseStep(int closeStepId);
}
