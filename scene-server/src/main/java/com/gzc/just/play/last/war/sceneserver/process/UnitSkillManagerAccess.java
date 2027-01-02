package com.gzc.just.play.last.war.sceneserver.process;

import java.util.Collection;
import java.util.List;

import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.skill.Skill;
import com.gzc.just.play.last.war.sceneserver.skill.SkillListener;
import com.gzc.just.play.last.war.sceneserver.skill.SkillType;

/**
 * 单位技能运行态管理器的无契约全调用面窄接口：由 {@link UnitSkillManagerAccess} 承接，
 * 供跨契约族持有者替代具体类型引用。
 */
public interface UnitSkillManagerAccess {

    void learnSkill(Skill skill);

    void forgetSkill(int skillId);

    Skill getSkill(int skillId);

    void upgradeSkill(int skillId, int levelUp);

    boolean canCastSkill(int skillId);

    boolean castSkill(int skillId);

    void resetAllCooldowns();

    void resetSkillCooldown(int skillId);

    long getSkillCooldown(int skillId);

    Collection<Skill> getAllSkills();

    List<Skill> getSkillsByType(SkillType skillType);

    int getSkillCount();

    void clearAllSkills();

    void addListener(SkillListener listener);

    void removeListener(SkillListener listener);

    void heartBeat(long currentTime, int tickSpan);

    void setNextSkill(int skillId, long targetObjGuid);

    void clearNextSkill();

    int getNextSkillId();

    void onOwnerAttackSpeedChanged(int oldAttackSpeed, int newAttackSpeed, long currentTime);

    Skill ensureSkill(int skillId);

    boolean startCastSkill(int skillId, GameUnit target, float targetX, float targetY, float targetZ, long currentTime);

    boolean tryPrepareForMove();

    Skill getRunningSkill();

    boolean stopAllSkillExcept(int exceptSkillId);

    boolean hasOtherRunningSkill(int skillId);

    boolean hasSameRunningSkill(int skillId);

    List<Skill> getSkillsInCooldown();

    long getLastSkillCastTime();

    Skill getLastCastedSkill();

    String getSkillsSummary();

}
