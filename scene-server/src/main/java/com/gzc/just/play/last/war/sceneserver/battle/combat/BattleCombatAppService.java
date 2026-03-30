package com.gzc.just.play.last.war.sceneserver.battle.combat;

import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.manager.EnhancedBattleSessionManager;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleInfo;
import com.gzc.just.play.last.war.sceneserver.battle.service.BattleService;
import com.gzc.just.play.last.war.sceneserver.battle.target.TargetSelectionService;
import com.gzc.just.play.last.war.sceneserver.damage.DamageCalculator;
import com.gzc.just.play.last.war.sceneserver.damage.DamageResult;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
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
    private EnhancedBattleSessionManager enhancedBattleSessionManager;

    @Autowired
    private TargetSelectionService targetSelectionService;

    public void attack(long userId, int skillId) {
        BattleSession session = resolveInProgressSession(userId);
        if (session == null) {
            return;
        }

        final long uid = userId;
        final int sid = skillId;
        session.submitCommand(s -> {
            BattleInfo curBattle = battleService.getUserBattle(uid);
            if (curBattle == null || curBattle.getBattleId() != s.getBattleId()) {
                return;
            }
            if (curBattle.getStatus() != BattleInfo.BattleStatus.IN_PROGRESS) {
                return;
            }

            Long attackerObjGuid = s.getPlayerHeroObjGuid(uid);
            if (attackerObjGuid == null || attackerObjGuid <= 0) {
                return;
            }

            GameUnit attacker = s.getUnit(attackerObjGuid);
            if (attacker == null || attacker.isDead()) {
                return;
            }
            if (attacker.isUnderControl() || attacker.isStunned()) {
                return;
            }

            long targetObjGuid = targetSelectionService.resolveAttackTargetObjGuid(s, attacker, uid);
            if (targetObjGuid <= 0) {
                return;
            }

            GameUnit target = s.getUnit(targetObjGuid);
            if (target == null || target.isDead()) {
                return;
            }
            if (!GameObjectCamp.isEnemy(attacker.getCamp(), target.getCamp())) {
                return;
            }

            int beforeHp = target.getCurrentHealth();
            boolean handledBySkillSystem = false;
            if (sid > 0) {
                handledBySkillSystem = tryStartCastSkill(s, attackerObjGuid, targetObjGuid, sid, target);
            }

            if (!handledBySkillSystem && sid <= 0) {
                DamageResult dmg = DamageCalculator.calculateNormalAttackDamage(attacker, target);
                if (dmg == null) {
                    return;
                }
                target.takeFinalDamageWithPassive(
                        Math.max(0, dmg.getFinalDamage()),
                        attacker,
                        true,
                        dmg.isCritical(),
                        Math.max(0, dmg.getBaseDamage()),
                        System.currentTimeMillis()
                );
            }

            int afterHp = target.getCurrentHealth();
            if (target.isDead() && beforeHp > 0) {
                if (log.isInfoEnabled()) {
                    log.info("[BATTLE_DAMAGE] kill: battleId={} attacker={} target={} skillId={} hp {}->0 (bySkillSystem={})",
                            s.getBattleId(), attackerObjGuid, targetObjGuid, sid, beforeHp, handledBySkillSystem);
                }
            } else if (log.isDebugEnabled()) {
                log.debug("[BATTLE_DAMAGE] hit: battleId={} attacker={} target={} skillId={} hp {}->{} (bySkillSystem={})",
                        s.getBattleId(), attackerObjGuid, targetObjGuid, sid, beforeHp, afterHp, handledBySkillSystem);
            }
        });
    }

    public void lockTarget(long userId, long targetObjGuid) {
        BattleSession session = resolveBattleSession(userId);
        if (session == null) {
            return;
        }

        final long uid = userId;
        final long tid = Math.max(0L, targetObjGuid);
        session.submitCommand(s -> s.setLockedTarget(uid, tid));

        if (log.isDebugEnabled()) {
            log.debug("[BATTLE_TARGET] userId={} lockTarget={}", uid, tid);
        }
    }

    private boolean tryStartCastSkill(BattleSession session,
                                      long attackerObjGuid,
                                      long targetObjGuid,
                                      int skillId,
                                      GameUnit target) {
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
                    System.currentTimeMillis()
            );
        } catch (Exception e) {
            log.debug("startCastSkill failed: battleId={} attacker={} target={} skillId={}",
                    session.getBattleId(), attackerObjGuid, targetObjGuid, skillId, e);
            return false;
        }
    }

    private BattleSession resolveInProgressSession(long userId) {
        BattleInfo battle = battleService.getUserBattle(userId);
        if (battle == null || battle.getBattleId() <= 0) {
            return null;
        }
        if (battle.getStatus() != BattleInfo.BattleStatus.IN_PROGRESS) {
            return null;
        }
        return enhancedBattleSessionManager.getBattleSession(battle.getBattleId());
    }

    private BattleSession resolveBattleSession(long userId) {
        if (userId <= 0) {
            return null;
        }

        BattleInfo battle = battleService.getUserBattle(userId);
        if (battle == null || battle.getBattleId() <= 0) {
            return null;
        }
        return enhancedBattleSessionManager.getBattleSession(battle.getBattleId());
    }
}
