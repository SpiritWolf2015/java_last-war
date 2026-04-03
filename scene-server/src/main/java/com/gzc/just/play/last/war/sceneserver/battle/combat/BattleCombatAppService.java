package com.gzc.just.play.last.war.sceneserver.battle.combat;

import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleInfo;
import com.gzc.just.play.last.war.sceneserver.battle.service.BattleService;
import com.gzc.just.play.last.war.sceneserver.battle.target.TargetSelectionService;
import com.gzc.just.play.last.war.sceneserver.battle.util.BattleCommandExecutor;
import com.gzc.just.play.last.war.sceneserver.battle.world.HeroSkillChaseRuntime;
import com.gzc.just.play.last.war.sceneserver.damage.DamageCalculator;
import com.gzc.just.play.last.war.sceneserver.damage.DamageResult;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.skill.Skill;
import com.gzc.just.play.last.war.sceneserver.skill.SkillManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/**
 * battle combat 应用服务：负责攻击输入与锁定目标写入的 battle/session 定位与 battle-command 编排。
 */
@Service
public class BattleCombatAppService {

    private static final Logger log = LoggerFactory.getLogger(BattleCombatAppService.class);

    @Autowired
    private BattleService battleService;

    @Autowired
    private BattleCommandExecutor battleCommandExecutor;

    @Autowired
    private TargetSelectionService targetSelectionService;

    public void attack(long userId, int skillId) {
        final int sid = skillId;
        battleCommandExecutor.executeInProgressBattle(userId, s -> handleAttackInBattle(s, userId, sid));
    }

    public void lockTarget(long userId, long targetObjGuid) {
        final long tid = Math.max(0L, targetObjGuid);
        battleCommandExecutor.executeInBattle(userId, s -> {
            HeroSkillChaseRuntime chase = s.getWantUseSkill(userId);
            s.setLockedTarget(userId, tid);
            if (chase != null && (tid <= 0 || chase.getTargetObjGuid() != tid)) {
                s.clearWantUseSkill(userId);
            }
        });

        if (log.isDebugEnabled()) {
            log.debug("[BATTLE_TARGET] userId={} lockTarget={}", userId, tid);
        }
    }

    private void handleAttackInBattle(BattleSession session, long userId, int skillId) {
        BattleInfo curBattle = battleService.getUserBattle(userId);
        if (curBattle == null || curBattle.getBattleId() != session.getBattleId()) {
            return;
        }
        if (curBattle.getStatus() != BattleInfo.BattleStatus.IN_PROGRESS) {
            return;
        }

        Long attackerObjGuid = session.getPlayerHeroObjGuid(userId);
        if (attackerObjGuid == null || attackerObjGuid <= 0) {
            return;
        }

        GameUnit attacker = session.getUnit(attackerObjGuid);
        if (attacker == null || attacker.isDead()) {
            session.clearWantUseSkill(userId);
            return;
        }
        if (attacker.isUnderControl() || attacker.isStunned()) {
            session.clearWantUseSkill(userId);
            return;
        }

        long targetObjGuid = targetSelectionService.resolveAttackTargetObjGuid(session, attacker, userId);
        if (targetObjGuid <= 0) {
            session.clearWantUseSkill(userId);
            return;
        }

        GameUnit target = session.getUnit(targetObjGuid);
        if (target == null || target.isDead()) {
            session.clearWantUseSkill(userId);
            return;
        }
        if (!GameObjectCamp.isEnemy(attacker.getCamp(), target.getCamp())) {
            session.clearWantUseSkill(userId);
            return;
        }

        session.setLockedTarget(userId, targetObjGuid);

        int beforeHp = target.getCurrentHealth();
        boolean handledBySkillSystem = false;
        if (skillId > 0) {
            handledBySkillSystem = tryStartCastSkillOrQueueChase(session, userId, attacker, targetObjGuid, target, skillId);
        }

        if (!handledBySkillSystem && skillId <= 0) {
            session.clearWantUseSkill(userId);
            DamageResult dmg = DamageCalculator.calculateNormalAttackDamage(attacker, target);
            if (dmg == null) {
                return;
            }
            long nowMillis = resolveBattleNow(session);
            target.takeFinalDamageWithPassive(
                    Math.max(0, dmg.getFinalDamage()),
                    attacker,
                    true,
                    dmg.isCritical(),
                    Math.max(0, dmg.getBaseDamage()),
                    nowMillis
            );

        }

        int afterHp = target.getCurrentHealth();
        if (target.isDead() && beforeHp > 0) {
            if (log.isInfoEnabled()) {
                log.info("[BATTLE_DAMAGE] kill: battleId={} attacker={} target={} skillId={} hp {}->0 (bySkillSystem={})",
                        session.getBattleId(), attackerObjGuid, targetObjGuid, skillId, beforeHp, handledBySkillSystem);
            }
        } else if (log.isDebugEnabled()) {
            log.debug("[BATTLE_DAMAGE] hit: battleId={} attacker={} target={} skillId={} hp {}->{} (bySkillSystem={})",
                    session.getBattleId(), attackerObjGuid, targetObjGuid, skillId, beforeHp, afterHp, handledBySkillSystem);
        }
    }

    private boolean tryStartCastSkillOrQueueChase(BattleSession session,
                                                  long userId,
                                                  GameUnit attacker,
                                                  long targetObjGuid,
                                                  GameUnit target,
                                                  int skillId) {
        SkillManager skillManager = session.getSkillManager(attacker.getObjectId());
        if (skillManager == null) {
            session.clearWantUseSkill(userId);
            return false;
        }

        Skill skill = skillManager.ensureSkill(skillId);
        long nowMillis = resolveBattleNow(session);
        if (!HeroSkillChaseSupport.isSkillRequestAllowed(attacker, skill, skillManager, nowMillis)) {

            session.clearWantUseSkill(userId);
            return false;
        }

        if (HeroSkillChaseSupport.canStartSkillNow(skill, attacker, target)) {
            boolean started = tryStartCastSkill(session, attacker.getObjectId(), targetObjGuid, skillId, target, nowMillis);
            if (started) {
                session.clearWantUseSkill(userId);
            }
            return started;
        }

        if (!HeroSkillChaseSupport.shouldEnterWantUseSkill(skill, attacker, target)) {
            session.clearWantUseSkill(userId);
            return false;
        }

        rememberWantUseSkill(session, userId, attacker, skillId, targetObjGuid, target, nowMillis);
        return true;
    }

    private void rememberWantUseSkill(BattleSession session,
                                      long userId,
                                      GameUnit attacker,
                                      int skillId,
                                      long targetObjGuid,
                                      GameUnit target,
                                      long nowMillis) {
        session.setWantUseSkill(userId, skillId, targetObjGuid, target.getPosX(), target.getPosZ(), nowMillis);
        attacker.moveToPosition(target.getPosX(), target.getPosZ(), attacker.getSpeed());
    }

    private long resolveBattleNow(BattleSession session) {
        long battleNow = session != null ? session.getCurrentBattleTimeMillis() : 0L;
        return battleNow > 0L ? battleNow : System.currentTimeMillis();
    }

    private boolean tryStartCastSkill(BattleSession session,
                                      long attackerObjGuid,
                                      long targetObjGuid,
                                      int skillId,
                                      GameUnit target,
                                      long currentTime) {

        try {
            SkillManager skillManager = session.getSkillManager(attackerObjGuid);
            if (skillManager == null) {
                return false;
            }
            return skillManager.startCastSkill(
                    skillId,
                    target,
                    (float) target.getPosX(),
                    (float) target.getPosY(),
                    (float) target.getPosZ(),
                    currentTime
            );
        } catch (Exception e) {
            log.debug("startCastSkill failed: battleId={} attacker={} target={} skillId={}",
                    session.getBattleId(), attackerObjGuid, targetObjGuid, skillId, e);
            return false;
        }
    }
}
