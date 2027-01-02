package com.gzc.just.play.last.war.sceneserver.process;

import javax.inject.Inject;

import com.gzc.just.play.last.war.common.layer.process.ProcessService;
import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattlePojoAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameObjectAccess;
import com.gzc.just.play.last.war.sceneserver.config.SkillConfig;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameUnitQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessPositionQueryDao;
import com.gzc.just.play.last.war.sceneserver.skill.Skill;
import com.gzc.just.play.last.war.sceneserver.skill.SkillType;

/**
 * `CSSAI_Hero`“锁定目标 + 持续追击施法”链的公共判定辅助。
 *
 * <p>无状态且发布后只读，作为跨契约族注入目标 SHALL 保持 final 类、无字段与无写入方法。
 */
@BattleScope
public final class HeroSkillChaseService implements ProcessService {

    /** 纯函数服务 / dao，由编译期图注入。 */
    private final ProcessPositionQueryDao processPositionQueryDao;

    /** 场景对象读写窄接口，由编译期图注入。 */
    private final GameObjectAccess gameObjectAccess;

    /** GameUnit 运行态查询 dao，由编译期图注入。 */
    private final ProcessGameUnitQueryDao processGameUnitQueryDao;

    /** 战斗内 pojo 只读查询窄接口，由编译期图注入。 */
    private final BattlePojoAccess battlePojoAccess;

    @Inject
    public HeroSkillChaseService(BattlePojoAccess battlePojoAccess, ProcessGameUnitQueryDao processGameUnitQueryDao,
        GameObjectAccess gameObjectAccess, ProcessPositionQueryDao processPositionQueryDao) {
        this.processPositionQueryDao = processPositionQueryDao;
        this.gameObjectAccess = gameObjectAccess;
        this.processGameUnitQueryDao = processGameUnitQueryDao;
        this.battlePojoAccess = battlePojoAccess;
    }

    public boolean isSkillRequestAllowed(GameUnit attacker, Skill skill, UnitSkillManagerAccess skillManager,
        long nowMillis) {
        if (attacker == null || skill == null || skillManager == null || attacker.isDead()) {
            return false;
        }
        if ((battlePojoAccess.getMovement(attacker) != null && battlePojoAccess.getMovement(attacker).underControl)
            || attacker.isStunned()) {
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
        return skill.canCast(nowMillis, processGameUnitQueryDao.queryCurrentMana(attacker));
    }

    public boolean canStartSkillNow(Skill skill, GameUnit attacker, GameUnit target) {
        if (skill == null || attacker == null || target == null || processGameUnitQueryDao.queryDead(target)
            || processGameUnitQueryDao.queryReliving(target)) {
            return false;
        }
        SkillConfig cfg = skill.getConfig();
        if (cfg == null || !cfg.isTargetAllowed(attacker, target)) {
            return false;
        }
        return !isTargetOutOfRange(skill, attacker, target);
    }

    public boolean shouldEnterWantUseSkill(Skill skill, GameUnit attacker, GameUnit target) {
        if (skill == null || attacker == null || target == null || processGameUnitQueryDao.queryDead(target)
            || processGameUnitQueryDao.queryReliving(target)) {
            return false;
        }
        SkillConfig cfg = skill.getConfig();
        if (cfg == null || !cfg.isTargetAllowed(attacker, target)) {
            return false;
        }
        if (!cfg.isRequiresTarget()) {
            return false;
        }
        return isTargetOutOfRange(skill, attacker, target);
    }

    /**
     * 距离判定（对齐 C++）：普攻用单位 AttackDist，其它技能用技能配置的释放距离。
     *
     * <p>C++ 的普攻/索敌距离取 GetFPData(eEffectCAte_AttackDist)（SSAI_Soldier.cpp:139、
     * SSBTreeCon_SkillInDist.cpp:13），来源是 SFightProperty.n32AttackDist（SSGUParameterMgr.cpp:64）；
     * 只用技能配置的 castRange 会让普攻距离明显偏大。</p>
     *
     * @param skill    本次技能（可为 null，此时按配置距离判定）
     * @param attacker 施法者
     * @param target   目标
     * @return 超出距离返回 true
     */
    public boolean isTargetOutOfRange(Skill skill, GameUnit attacker, GameUnit target) {
        if (attacker == null || target == null) {
            return false;
        }
        SkillConfig cfg = skill != null ? skill.getConfig() : null;
        float range = cfg != null ? cfg.getCastRange() : 0f;
        if (skill != null && skill.getSkillType() == SkillType.NORMAL_ATTACK
            && processGameUnitQueryDao.queryAttackDist(attacker) > 0) {
            range = processGameUnitQueryDao.queryAttackDist(attacker);
        }
        if (range <= 0f) {
            return false;
        }
        Position cp = gameObjectAccess.getPosition(attacker);
        Position tp = gameObjectAccess.getPosition(target);
        if (cp == null || tp == null) {
            return false;
        }
        double dx = processPositionQueryDao.queryX(cp) - processPositionQueryDao.queryX(tp);
        double dz = processPositionQueryDao.queryZ(cp) - processPositionQueryDao.queryZ(tp);
        return dx * dx + dz * dz > (double) range * (double) range;
    }

    public boolean isTargetOutOfRange(SkillConfig cfg, GameUnit attacker, GameUnit target) {
        if (cfg == null || attacker == null || target == null) {
            return false;
        }
        float castRange = cfg.getCastRange();
        if (castRange <= 0f) {
            return false;
        }
        Position cp = gameObjectAccess.getPosition(attacker);
        Position tp = gameObjectAccess.getPosition(target);
        if (cp == null || tp == null) {
            return false;
        }
        double dx = processPositionQueryDao.queryX(cp) - processPositionQueryDao.queryX(tp);
        double dz = processPositionQueryDao.queryZ(cp) - processPositionQueryDao.queryZ(tp);
        return dx * dx + dz * dz > (double) castRange * (double) castRange;
    }
}
