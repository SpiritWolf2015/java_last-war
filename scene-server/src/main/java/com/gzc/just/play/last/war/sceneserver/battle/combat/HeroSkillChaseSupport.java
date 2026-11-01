package com.gzc.just.play.last.war.sceneserver.battle.combat;

import com.gzc.just.play.last.war.sceneserver.config.SkillConfig;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.skill.Skill;
import com.gzc.just.play.last.war.sceneserver.skill.SkillManager;
import com.gzc.just.play.last.war.sceneserver.skill.SkillType;

/**
 * `CSSAI_Hero`“锁定目标 + 持续追击施法”链的公共判定辅助。
 */
public final class HeroSkillChaseSupport {

    private HeroSkillChaseSupport() {
    }

    public static boolean isSkillRequestAllowed(GameUnit attacker, Skill skill, SkillManager skillManager,
        long nowMillis) {
        if (attacker == null || skill == null || skillManager == null || attacker.isDead()) {
            return false;
        }
        if (attacker.isUnderControl() || attacker.isStunned()) {
            return false;
        }
        SkillType skillType = skill.getSkillType();
        if (attacker.isSilenced() && skillType != SkillType.NORMAL_ATTACK) {
            return false;
        }
        if (attacker.isBlinded() && skillType == SkillType.NORMAL_ATTACK) {
            return false;
        }
        if (attacker.isDisarmed() && skillType == SkillType.NORMAL_ATTACK) {
            return false;
        }
        // 对齐 C++ CSSAI_Hero::AskUseSkill（SSAI_Hero.cpp:213-218）：只有同名技能正在运行才拒绝。
        // 旧实现用 hasOtherRunningSkill（有别的技术在跑就拒）方向相反，会让英雄在有技能 running 时永久放不出招。
        if (skillManager.hasSameRunningSkill(skill.getSkillId())) {
            return false;
        }
        return skill.canCast(nowMillis, attacker.getCurrentMana());
    }

    public static boolean canStartSkillNow(Skill skill, GameUnit attacker, GameUnit target) {
        if (skill == null || attacker == null || target == null || target.isDead() || target.isReliving()) {
            return false;
        }
        SkillConfig cfg = skill.getConfig();
        if (cfg == null || !cfg.isTargetAllowed(attacker, target)) {
            return false;
        }
        return !isTargetOutOfRange(cfg, attacker, target);
    }

    public static boolean shouldEnterWantUseSkill(Skill skill, GameUnit attacker, GameUnit target) {
        if (skill == null || attacker == null || target == null || target.isDead() || target.isReliving()) {
            return false;
        }
        SkillConfig cfg = skill.getConfig();
        if (cfg == null || !cfg.isTargetAllowed(attacker, target)) {
            return false;
        }
        if (!cfg.isRequiresTarget()) {
            return false;
        }
        return isTargetOutOfRange(cfg, attacker, target);
    }

    public static boolean isTargetOutOfRange(SkillConfig cfg, GameUnit attacker, GameUnit target) {
        if (cfg == null || attacker == null || target == null) {
            return false;
        }
        float castRange = cfg.getCastRange();
        if (castRange <= 0f) {
            return false;
        }
        Position cp = attacker.getPosition();
        Position tp = target.getPosition();
        if (cp == null || tp == null) {
            return false;
        }
        double dx = cp.getX() - tp.getX();
        double dz = cp.getZ() - tp.getZ();
        return dx * dx + dz * dz > (double) castRange * (double) castRange;
    }
}
