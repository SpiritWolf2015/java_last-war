package com.gzc.just.play.last.war.sceneserver.battle.system;

import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;

/**
 * 英雄贫血化业务能力的只读窄接口，由编译期图绑定到具名承载者。
 */
public interface HeroServiceAccess {

    /** setReliveTimeMillis 的具名能力入口。 */
    void setReliveTimeMillis(Hero hero, long reliveTimeMillis);

    /** setBornPos 的具名能力入口。 */
    void setBornPos(Hero hero, double x, double y, double z, double angle);

    /** getAvailableGemsForReborn 的具名能力入口。 */
    int getAvailableGemsForReborn(Hero hero);

    /** getBuyRebornCost 的具名能力入口。 */
    int getBuyRebornCost(Hero hero);

    /** canBuyRebornWithCost 的具名能力入口。 */
    boolean canBuyRebornWithCost(Hero hero, int cost);

    /** getGoodsSlotSize 的具名能力入口。 */
    int getGoodsSlotSize(Hero hero);

    /** hasGoodsAt 的具名能力入口。 */
    boolean hasGoodsAt(Hero hero, int pos);

    /** getGoodsTypeIdAt 的具名能力入口。 */
    int getGoodsTypeIdAt(Hero hero, int pos);

    /** getGoodsSkillIdAt 的具名能力入口。 */
    int getGoodsSkillIdAt(Hero hero, int pos);

    /** getGoodsCountAt 的具名能力入口。 */
    int getGoodsCountAt(Hero hero, int pos);

    /** getGoodsNotifyCountAt 的具名能力入口。 */
    int getGoodsNotifyCountAt(Hero hero, int pos);

    /** getGoodsSpecialFlagAt 的具名能力入口。 */
    int getGoodsSpecialFlagAt(Hero hero, int pos);

    /** isGoodsInfiniteUseAt 的具名能力入口。 */
    boolean isGoodsInfiniteUseAt(Hero hero, int pos);

    /** isGoodsInvalidButNotDestroyAt 的具名能力入口。 */
    boolean isGoodsInvalidButNotDestroyAt(Hero hero, int pos);

    /** isGoodsComposedAt 的具名能力入口。 */
    boolean isGoodsComposedAt(Hero hero, int pos);

    /** getGoodsStateAt 的具名能力入口。 */
    int getGoodsStateAt(Hero hero, int pos);

    /** getGoodsStateBeginTimeMillisAt 的具名能力入口。 */
    long getGoodsStateBeginTimeMillisAt(Hero hero, int pos);

    /** getGoodsPassiveUniqueId 的具名能力入口。 */
    long getGoodsPassiveUniqueId(Hero hero, int passiveSkillId);

    /** setGoodsComposedAt 的具名能力入口。 */
    void setGoodsComposedAt(Hero hero, int pos, boolean ifComposed);

    /** setGoodsStateAt 的具名能力入口。 */
    void setGoodsStateAt(Hero hero, int pos, int state, long stateBeginTimeMillis);

    /** getAbsorbMonsterTypeId 的具名能力入口。 */
    int getAbsorbMonsterTypeId(Hero hero, int slot);

    /** getAbsorbSkillId 的具名能力入口。 */
    int getAbsorbSkillId(Hero hero, int slot);

    /** setAbsorbSlot 的具名能力入口。 */
    void setAbsorbSlot(Hero hero, int slot, int monsterTypeId, int skillId);

    /** furyValueOf 的具名能力入口。 */
    int furyValueOf(Hero hero);

    /** setCurrentFuryValue 的具名能力入口。 */
    void setCurrentFuryValue(Hero hero, int furyValue);

    /** getMaxFuryValue 的具名能力入口。 */
    int getMaxFuryValue(Hero hero);

    /** hasFullFuryValue 的具名能力入口。 */
    boolean hasFullFuryValue(Hero hero);

    /** getFuryState 的具名能力入口。 */
    int getFuryState(Hero hero);

    /** setFuryState 的具名能力入口。 */
    void setFuryState(Hero hero, int furyState);

    /** isFuryRunState 的具名能力入口。 */
    boolean isFuryRunState(Hero hero);

    /** setFuryRunState 的具名能力入口。 */
    void setFuryRunState(Hero hero, boolean furyRunState);

    /** getHeroInfoFuryFlag 的具名能力入口。 */
    int getHeroInfoFuryFlag(Hero hero);

    /** isAiControlled 的具名能力入口。 */
    boolean isAiControlled(Hero hero);

    /** toDebugString 的具名能力入口。 */
    String toDebugString(Hero hero);

}
