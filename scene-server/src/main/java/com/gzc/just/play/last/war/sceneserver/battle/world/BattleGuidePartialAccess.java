package com.gzc.just.play.last.war.sceneserver.battle.world;

import com.gzc.just.play.last.war.sceneserver.battle.system.GuideBattleEventRule;

/**
 * 引导战特化所需的部分能力窄接口。
 *
 * <p>把 {@link BattleGuideAccessImpl} 需要的 4 个方法与带 {@code InBattleController}
 * 契约的部分能力网关实现隔离开，使 service 层 SHALL 只依赖无契约标记的层间窄接口。
 */
public interface BattleGuidePartialAccess {

    /**
     * 处理引导战英雄死亡事件。
     *
     * @param heroObjGuid 英雄对象主键
     */
    void onGuideHeroDead(long heroObjGuid);

    /**
     * 启用引导战事件规则。
     *
     * @return 引导战事件规则
     */
    GuideBattleEventRule enableGuideBattleEventRule();

    /**
     * 设置引导战英雄无敌状态。
     *
     * @param heroObjGuid 英雄对象主键
     * @param invincible 是否无敌
     */
    void setGuideHeroInvincible(long heroObjGuid, boolean invincible);

    /**
     * 允许指定建筑类型受击。
     *
     * @param npcTypeId NPC 类型 ID
     * @param objType 对象类型
     * @param atkType 攻击类型
     */
    void allowGuideBuildingTypeBeHurt(int npcTypeId, int objType, int atkType);
}
