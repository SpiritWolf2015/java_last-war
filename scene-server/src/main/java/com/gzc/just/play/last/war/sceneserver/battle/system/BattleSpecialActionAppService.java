package com.gzc.just.play.last.war.sceneserver.battle.system;

import javax.inject.Inject;

import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameUnitWriteDao;
import com.gzc.just.play.last.war.sceneserver.config.UnitConfig;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.NPC;

/**
 * battle 特殊动作应用服务：由每场战斗对象图持有，负责吸怪、爆气等独立动作的业务编排。
 */
@BattleScope
public class BattleSpecialActionAppService implements InBattleService {

    private final GameUnitWriteDao gameUnitWriteDao = new GameUnitWriteDao();

    private final GameUnitQueryService gameUnitQueryService = new GameUnitQueryService();

    private final AbsorbFpChangeService absorbFpChangeService = new AbsorbFpChangeService();

    private final HeroService heroService = new HeroService();

    private final CampRelationService campRelationService = new CampRelationService();

    private final BattleSession battleSession;

    /** 由每场战斗对象图构造注入本场根对象。 */
    @Inject
    public BattleSpecialActionAppService(BattleSession battleSession) {
        this.battleSession = battleSession;
    }

    public void absorbMonster(long userId, int removeSlot) {
        final int slot = Math.max(0, Math.min(removeSlot, 1));
        runAbsorbMonster(userId, slot);
    }

    public void gasExplosion(long userId) {
        runGasExplosion(userId);
    }

    private Hero resolveHero(long heroObjGuid) {
        if (heroObjGuid <= 0) {
            return null;
        }

        GameUnit heroUnit = battleSession.getCapabilityBundle().getUnit(heroObjGuid);
        return heroUnit instanceof Hero hero ? hero : null;
    }

    private void runAbsorbMonster(long userId, int slot) {
        Long heroObjGuid = battleSession.getCapabilityBundle().getPlayerHeroObjGuid(userId);
        if (heroObjGuid == null || heroObjGuid <= 0) {
            return;
        }

        Hero hero = resolveHero(heroObjGuid);
        if (hero == null || hero.isDead()) {
            return;
        }

        Long lockedTarget = battleSession.getLockedTarget(userId);
        if (lockedTarget == null || lockedTarget <= 0) {
            return;
        }

        GameUnit targetUnit = battleSession.getCapabilityBundle().getUnit(lockedTarget);
        // 对齐 C++ IfWildNPC()（SSAI_Hero.cpp:327）：Java 以野怪阵营标记近似 NPC 分类
        if (!(targetUnit instanceof NPC npc) || npc.isDead() || npc.getCamp() != GameObjectCamp.ALL_ENEMY) {
            return;
        }
        // 对齐 C++ CFunction::IfEnemy(怪物camp, 英雄camp)（SSAI_Hero.cpp:338）：附加敌对校验
        if (!campRelationService.isEnemy(targetUnit, hero)) {
            return;
        }

        int absorbSkillId = battleSession.getCapabilityBundle().getUnitConfig().getNpcAbsorbSkillId(npc.getNpcTypeId());
        if (absorbSkillId <= 0) {
            return;
        }

        int absorbCost = battleSession.getCapabilityBundle().getUnitConfig().getNpcAbsorbCost(npc);
        if (absorbCost < 0 || hero.getPersonalCp() < absorbCost) {
            return;
        }
        if (absorbCost > 0 && !gameUnitQueryService.getCombatAccess(hero).changePersonalCp(hero, -absorbCost)) {
            return;
        }

        // 对齐 C++ AskRemoveAbsorbSkill：覆盖旧槽前先回退旧吸附属性
        int oldMonsterTypeId = heroService.getAbsorbMonsterTypeId(hero, slot);
        if (oldMonsterTypeId > 0) {
            UnitConfig oldNpcCfg = battleSession.getCapabilityBundle().getUnitConfig()
                .getNpcConfigByTypeId(oldMonsterTypeId);
            absorbFpChangeService.applyAbsorbFpChanges(hero,
                oldNpcCfg != null ? oldNpcCfg.absorbFpEntries : null, false);
        }

        heroService.setAbsorbSlot(hero, slot, npc.getNpcTypeId(), absorbSkillId);

        // 对齐 C++ CSSHero::ChangeFPInAbsorb(pNPCCfg, TRUE)：吸附时加属性
        UnitConfig npcCfg = battleSession.getCapabilityBundle().getUnitConfig()
            .getNpcConfigByTypeId(npc.getNpcTypeId());
        absorbFpChangeService.applyAbsorbFpChanges(hero,
            npcCfg != null ? npcCfg.absorbFpEntries : null, true);

        battleSession.getCapabilityBundle().unregisterUnit(npc.getObjectId(), "ask-absorb-monster");
        if (absorbCost > 0) {
            battleSession.notifyCurCp(heroObjGuid, hero.getPersonalCp(), hero.getTeamCp());
        }
        battleSession.getCapabilityBundle().notifyHeroInfoChanged(heroObjGuid);
    }

    private void runGasExplosion(long userId) {
        Long heroObjGuid = battleSession.getCapabilityBundle().getPlayerHeroObjGuid(userId);
        if (heroObjGuid == null || heroObjGuid <= 0) {
            return;
        }

        Hero hero = resolveHero(heroObjGuid);
        if (hero == null || hero.isDead()) {
            return;
        }

        if (gameUnitQueryService.isUnderControl(hero) || hero.isStunned() || hero.isSilenced()) {
            return;
        }
        if (!gameUnitQueryService.getBehaviorAccess(hero).tryEnterFuryRunState(hero)) {
            return;
        }
        battleSession.getCapabilityBundle().notifyFuryStateChanged(heroObjGuid);
        battleSession.notifyService().notifyFuryValueChanged(heroObjGuid);
        battleSession.getCapabilityBundle().notifySkillInfoChanged(heroObjGuid);
        battleSession.getCapabilityBundle().notifyHeroInfoChanged(heroObjGuid);

    }
}
