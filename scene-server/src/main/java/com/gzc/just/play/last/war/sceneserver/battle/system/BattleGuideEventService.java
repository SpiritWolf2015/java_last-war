package com.gzc.just.play.last.war.sceneserver.battle.system;

import javax.inject.Inject;

import com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS;
import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleConfigLookup;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleGuideAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleIdentityAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattlePlayerIntentLookup;
import com.gzc.just.play.last.war.sceneserver.config.GuideHurtBuildCfg;

/**
 * 引导 battle 事件服务：统一处理 guide step 对 battle 规则/出兵的影响。
 */
@BattleScope
public class BattleGuideEventService implements InBattleService {

    private final BattleGuideAccess guideAccess;

    private final BattleIdentityAccess identity;

    private final BattlePlayerIntentLookup intent;

    private final BattleConfigLookup configLookup;

    @Inject

    public BattleGuideEventService(BattleGuideAccess guideAccess,
        BattleIdentityAccess identity, BattlePlayerIntentLookup intent,
        BattleConfigLookup configLookup) {
        this.guideAccess = guideAccess;
        this.identity = identity;
        this.intent = intent;
        this.configLookup = configLookup;
    }

    public void handleGuideStepComp(long playerId, GCToSS.AskSSGuideStepComp msg) {
        if (playerId <= 0 || msg == null) {
            return;
        }

        long heroObjGuid = resolveHeroObjGuid(playerId);
        guideAccess.enableGuideBattleEventRule();
        int mapId = identity.getMapId() == null ? 0 : identity.getMapId();

        for (GCToSS.AskSSGuideStepComp.taskinfo info : msg.getInfoList()) {
            if (info == null || !info.hasDtype()) {
                continue;
            }

            GCToSS.AskSSGuideStepComp.edotype guideDtype = info.getDtype();
            if (guideDtype == GCToSS.AskSSGuideStepComp.edotype.ebornhero) {
                guideAccess.setGuideHeroInvincible(heroObjGuid, true);
            } else if (guideDtype == GCToSS.AskSSGuideStepComp.edotype.ebornsolder) {
                if (info.hasStepid()) {
                    guideAccess.enableGuideBornSoldierByStep(mapId, info.getStepid());
                }
            } else if (guideDtype == GCToSS.AskSSGuideStepComp.edotype.nextstep) {
                guideAccess.setGuideHeroInvincible(heroObjGuid, false);
                if (info.hasStepid()) {
                    guideAccess.disableGuideBornSoldierByCloseStep(info.getStepid());
                }
            } else if (guideDtype == GCToSS.AskSSGuideStepComp.edotype.ecomptask) {
                guideAccess.setGuideHeroInvincible(heroObjGuid, false);
                if (info.hasStepid()) {
                    guideAccess.disableGuideBornSoldierByCloseStep(info.getStepid());
                    allowConfiguredBuildingTypes(mapId, info.getStepid());
                }
            }

        }
    }

    private long resolveHeroObjGuid(long playerId) {
        Long heroObjGuid = intent.getPlayerHeroObjGuid(playerId);
        return heroObjGuid != null && heroObjGuid > 0 ? heroObjGuid : 0L;
    }

    private void allowConfiguredBuildingTypes(int mapId, int stepId) {
        if (mapId <= 0 || stepId <= 0) {
            return;
        }
        for (GuideHurtBuildCfg cfg : configLookup.getGuideHurtBuildConfig()
            .getConfigs(mapId, stepId)) {
            guideAccess.allowGuideBuildingTypeBeHurt(cfg.objNpcTypeId(), cfg.objType(), cfg.atkType());
        }
    }

}
