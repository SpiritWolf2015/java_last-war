package com.gzc.just.play.last.war.sceneserver.battle.system;

import javax.inject.Inject;

import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleCommandAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleConfigLookup;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleNotifyGateway;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattlePlayerIntentLookup;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattlePlayerLookup;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleUnitLookup;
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

    private final GameUnitWriteDao gameUnitWriteDao;

    private final GameUnitQueryService gameUnitQueryService;

    private final AbsorbFpChangeService absorbFpChangeService;

    private final HeroService heroService;

    private final CampRelationService campRelationService;

    /** 通知服务。 */
    private final BattleNotifyService notifyService;

    /** 单位只读查询窄接口。 */
    private final BattleUnitLookup unitLookup;

    /** 玩家映射只读窄接口。 */
    private final BattlePlayerLookup playerLookup;

    /** 配置查询窄接口。 */
    private final BattleConfigLookup configLookup;

    /** 战斗命令入口窄接口。 */
    private final BattleCommandAccess commandAccess;

    /** 通知网关窄接口。 */
    private final BattleNotifyGateway notifyGateway;

    /** 玩家意图查询窄接口。 */
    private final BattlePlayerIntentLookup playerIntent;

    /** 由每场战斗对象图构造注入本场子域服务与窄接口。 */
    @Inject
    public BattleSpecialActionAppService(BattleNotifyService notifyService,
        BattleUnitLookup unitLookup, BattlePlayerLookup playerLookup,
        BattleConfigLookup configLookup, BattleCommandAccess commandAccess,
        BattleNotifyGateway notifyGateway, BattlePlayerIntentLookup playerIntent,
        GameUnitWriteDao gameUnitWriteDao, GameUnitQueryService gameUnitQueryService,
        AbsorbFpChangeService absorbFpChangeService, HeroService heroService,
        CampRelationService campRelationService) {
        this.gameUnitWriteDao = gameUnitWriteDao;
        this.gameUnitQueryService = gameUnitQueryService;
        this.absorbFpChangeService = absorbFpChangeService;
        this.heroService = heroService;
        this.campRelationService = campRelationService;
        this.notifyService = notifyService;
        this.unitLookup = unitLookup;
        this.playerLookup = playerLookup;
        this.configLookup = configLookup;
        this.commandAccess = commandAccess;
        this.notifyGateway = notifyGateway;
        this.playerIntent = playerIntent;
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

        GameUnit heroUnit = unitLookup.getUnit(heroObjGuid);
        return heroUnit instanceof Hero hero ? hero : null;
    }

    private void runAbsorbMonster(long userId, int slot) {
        Long heroObjGuid = playerLookup.getPlayerHeroObjGuid(userId);
        if (heroObjGuid == null || heroObjGuid <= 0) {
            return;
        }

        Hero hero = resolveHero(heroObjGuid);
        if (hero == null || hero.isDead()) {
            return;
        }

        Long lockedTarget = playerIntent.getLockedTarget(userId);
        if (lockedTarget == null || lockedTarget <= 0) {
            return;
        }

        GameUnit targetUnit = unitLookup.getUnit(lockedTarget);
        // 对齐 C++ IfWildNPC()（SSAI_Hero.cpp:327）：Java 以野怪阵营标记近似 NPC 分类
        if (!(targetUnit instanceof NPC npc) || npc.isDead() || npc.getCamp() != GameObjectCamp.ALL_ENEMY) {
            return;
        }
        // 对齐 C++ CFunction::IfEnemy(怪物camp, 英雄camp)（SSAI_Hero.cpp:338）：附加敌对校验
        if (!campRelationService.isEnemy(targetUnit, hero)) {
            return;
        }

        int absorbSkillId = configLookup.getUnitConfig().getNpcAbsorbSkillId(npc.getNpcTypeId());
        if (absorbSkillId <= 0) {
            return;
        }

        int absorbCost = configLookup.getUnitConfig().getNpcAbsorbCost(npc);
        if (absorbCost < 0 || hero.getPersonalCp() < absorbCost) {
            return;
        }
        if (absorbCost > 0 && !gameUnitQueryService.getCombatAccess(hero).changePersonalCp(hero, -absorbCost)) {
            return;
        }

        // 对齐 C++ AskRemoveAbsorbSkill：覆盖旧槽前先回退旧吸附属性
        int oldMonsterTypeId = heroService.getAbsorbMonsterTypeId(hero, slot);
        if (oldMonsterTypeId > 0) {
            UnitConfig oldNpcCfg = configLookup.getUnitConfig()
                .getNpcConfigByTypeId(oldMonsterTypeId);
            absorbFpChangeService.applyAbsorbFpChanges(hero,
                oldNpcCfg != null ? oldNpcCfg.absorbFpEntries : null, false);
        }

        heroService.setAbsorbSlot(hero, slot, npc.getNpcTypeId(), absorbSkillId);

        // 对齐 C++ CSSHero::ChangeFPInAbsorb(pNPCCfg, TRUE)：吸附时加属性
        UnitConfig npcCfg = configLookup.getUnitConfig()
            .getNpcConfigByTypeId(npc.getNpcTypeId());
        absorbFpChangeService.applyAbsorbFpChanges(hero,
            npcCfg != null ? npcCfg.absorbFpEntries : null, true);

        commandAccess.unregisterUnit(npc.getObjectId(), "ask-absorb-monster");
        if (absorbCost > 0) {
            notifyService.notifyCurCp(heroObjGuid, hero.getPersonalCp(), hero.getTeamCp());
        }
        notifyGateway.notifyHeroInfoChanged(heroObjGuid);
    }

    private void runGasExplosion(long userId) {
        Long heroObjGuid = playerLookup.getPlayerHeroObjGuid(userId);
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
        notifyGateway.notifyFuryStateChanged(heroObjGuid);
        notifyService.notifyFuryValueChanged(heroObjGuid);
        notifyGateway.notifySkillInfoChanged(heroObjGuid);
        notifyGateway.notifyHeroInfoChanged(heroObjGuid);

    }
}
