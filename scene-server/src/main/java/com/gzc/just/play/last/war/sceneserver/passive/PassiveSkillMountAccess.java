package com.gzc.just.play.last.war.sceneserver.passive;

import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * 被动技能挂载 / 卸载窄接口：由本场 {@link PassiveSkillManager} 承接，
 * 供 dao 层内存表以参数形态使用，SHALL NOT 让 dao 依赖 service 契约类型。
 */
public interface PassiveSkillMountAccess {

    /** 挂载被动技能，返回 uniqueId，失败返回 0。 */
    long addPassiveSkill(GameUnit owner, int passiveSkillId, long nowMillis);

    /** 按 uniqueId 卸载被动技能。 */
    void removePassiveSkill(long passiveSkillUniqueId);
}
