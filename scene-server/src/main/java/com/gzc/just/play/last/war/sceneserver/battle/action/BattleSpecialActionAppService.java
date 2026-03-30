package com.gzc.just.play.last.war.sceneserver.battle.action;

import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.manager.EnhancedBattleSessionManager;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleInfo;
import com.gzc.just.play.last.war.sceneserver.battle.service.BattleService;
import com.gzc.just.play.last.war.sceneserver.config.UnitConfigManager;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.NPC;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.function.Consumer;

/**
 * battle 特殊动作应用服务：负责吸怪、爆气等独立动作的 battle/session 定位与编排。
 */
@Service
public class BattleSpecialActionAppService {

    @Autowired
    private BattleService battleService;

    @Autowired
    private EnhancedBattleSessionManager enhancedBattleSessionManager;

    public void absorbMonster(long userId, int removeSlot) {
        final int slot = Math.max(0, Math.min(removeSlot, 1));
        executeInBattle(userId, session -> {
            Long heroObjGuid = session.getPlayerHeroObjGuid(userId);
            if (heroObjGuid == null || heroObjGuid <= 0) {
                return;
            }

            Hero hero = resolveHero(session, heroObjGuid);
            if (hero == null || hero.isDead()) {
                return;
            }

            Long lockedTarget = session.getLockedTarget(userId);
            if (lockedTarget == null || lockedTarget <= 0) {
                return;
            }

            GameUnit targetUnit = session.getUnit(lockedTarget);
            if (!(targetUnit instanceof NPC npc) || npc.isDead() || npc.getCamp() != GameObjectCamp.MONSTER) {
                return;
            }

            int absorbSkillId = UnitConfigManager.getInstance().getNpcAbsorbSkillId(npc.getNpcTypeId());
            if (absorbSkillId <= 0) {
                return;
            }

            int absorbCost = UnitConfigManager.getInstance().getNpcAbsorbCost(npc);
            if (absorbCost < 0 || hero.getPersonalCp() < absorbCost) {
                return;
            }
            if (absorbCost > 0 && !hero.changePersonalCp(-absorbCost)) {
                return;
            }

            hero.setAbsorbSlot(slot, npc.getNpcTypeId(), absorbSkillId);
            session.unregisterUnit(npc.getObjectId(), "ask-absorb-monster");
            if (absorbCost > 0) {
                session.notifyCurCp(heroObjGuid, hero.getPersonalCp(), hero.getTeamCp());
            }
            session.notifyHeroInfoChanged(heroObjGuid);
        });
    }

    public void gasExplosion(long userId) {
        executeInBattle(userId, session -> {
            Long heroObjGuid = session.getPlayerHeroObjGuid(userId);
            if (heroObjGuid == null || heroObjGuid <= 0) {
                return;
            }

            Hero hero = resolveHero(session, heroObjGuid);
            if (hero == null || hero.isDead()) {
                return;
            }

            if (hero.isUnderControl() || hero.isStunned() || hero.isSilenced()) {
                return;
            }
            if (!hero.tryEnterFuryRunState()) {
                return;
            }
            session.notifyFuryStateChanged(heroObjGuid);
            session.notifyFuryValueChanged(heroObjGuid);
            session.notifyHeroInfoChanged(heroObjGuid);
        });
    }

    private void executeInBattle(long userId, Consumer<BattleSession> action) {
        if (userId <= 0 || action == null) {
            return;
        }

        BattleInfo battle = battleService.getUserBattle(userId);
        if (battle == null || battle.getBattleId() <= 0) {
            return;
        }

        BattleSession session = enhancedBattleSessionManager.getBattleSession(battle.getBattleId());
        if (session == null) {
            return;
        }

        session.submitCommand(action::accept);
    }

    private Hero resolveHero(BattleSession session, long heroObjGuid) {
        if (session == null || heroObjGuid <= 0) {
            return null;
        }

        GameUnit heroUnit = session.getUnit(heroObjGuid);
        return heroUnit instanceof Hero hero ? hero : null;
    }
}
