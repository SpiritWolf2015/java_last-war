package com.gzc.just.play.last.war.sceneserver.battle.system;

import com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleUnitContext;
import com.gzc.just.play.last.war.sceneserver.config.GuideHurtBuildConfigManager;

/**
 * 引导 battle 事件服务：统一处理 guide step 对 battle 规则/出兵的影响。
 */
public class BattleGuideEventService {

    private final BattleUnitContext session;

    public BattleGuideEventService(BattleUnitContext session) {
        this.session = session;
    }

    public void handleGuideStepComp(long playerId, GCToSS.AskSSGuideStepComp msg) {
        if (playerId <= 0 || msg == null) {
            return;
        }

        long heroObjGuid = resolveHeroObjGuid(playerId);
        session.enableGuideBattleEventRule();
        int mapId = session.getMapId() == null ? 0 : session.getMapId();

        for (GCToSS.AskSSGuideStepComp.taskinfo info : msg.getInfoList()) {
            if (info == null || !info.hasDtype()) {
                continue;
            }

            switch (info.getDtype()) {
                case ebornhero -> session.setGuideHeroInvincible(heroObjGuid, true);
                case ebornsolder -> {
                    if (info.hasStepid()) {
                        session.enableGuideBornSoldierByStep(mapId, info.getStepid());
                    }
                }
                case nextstep -> {
                    session.setGuideHeroInvincible(heroObjGuid, false);
                    if (info.hasStepid()) {
                        session.disableGuideBornSoldierByCloseStep(info.getStepid());
                    }
                }
                case ecomptask -> {
                    session.setGuideHeroInvincible(heroObjGuid, false);
                    if (info.hasStepid()) {
                        session.disableGuideBornSoldierByCloseStep(info.getStepid());
                        allowConfiguredBuildingTypes(mapId, info.getStepid());
                    }
                }
                default -> {
                }
            }

        }
    }

    private long resolveHeroObjGuid(long playerId) {
        Long heroObjGuid = session.getPlayerHeroObjGuid(playerId);
        return heroObjGuid != null && heroObjGuid > 0 ? heroObjGuid : 0L;
    }

    private void allowConfiguredBuildingTypes(int mapId, int stepId) {
        if (mapId <= 0 || stepId <= 0) {
            return;
        }
        for (GuideHurtBuildConfigManager.GuideHurtBuildCfg cfg : session.getGuideHurtBuildConfig().getConfigs(mapId,
            stepId)) {
            session.allowGuideBuildingTypeBeHurt(cfg.objNpcTypeId(), cfg.objType(), cfg.atkType());
        }
    }

}
