package com.gzc.just.play.last.war.sceneserver.battle.system;

import com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.config.GuideHurtBuildConfigManager;

/**
 * 引导 battle 事件服务：统一处理 guide step 对 battle 规则/出兵的影响。
 */
public class BattleGuideEventService {

    private final BattleSession session;

    public BattleGuideEventService(BattleSession session) {
        this.session = session;
    }

    public void handleGuideStepComp(long playerId, GCToSS.AskSSGuideStepComp msg) {
        if (playerId <= 0 || msg == null) {
            return;
        }

        long heroObjGuid = resolveHeroObjGuid(playerId);
        GuideBattleEventRule rule = session.enableGuideBattleEventRule();
        int mapId = session.getMapId() == null ? 0 : session.getMapId();

        for (GCToSS.AskSSGuideStepComp.taskinfo info : msg.getInfoList()) {
            if (info == null || !info.hasDtype()) {
                continue;
            }

            switch (info.getDtype()) {
                case ebornhero -> setHeroInvincible(rule, heroObjGuid, true);
                case ebornsolder -> {
                    if (info.hasStepid()) {
                        session.enableGuideBornSoldierByStep(mapId, info.getStepid());
                    }
                }
                case nextstep -> {
                    setHeroInvincible(rule, heroObjGuid, false);
                    if (info.hasStepid()) {
                        session.disableGuideBornSoldierByCloseStep(info.getStepid());
                    }
                }
                case ecomptask -> {
                    setHeroInvincible(rule, heroObjGuid, false);
                    if (info.hasStepid()) {
                        session.disableGuideBornSoldierByCloseStep(info.getStepid());
                        allowConfiguredBuildingTypes(rule, mapId, info.getStepid());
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

    private void setHeroInvincible(GuideBattleEventRule rule, long heroObjGuid, boolean invincible) {
        if (rule == null || heroObjGuid <= 0) {
            return;
        }
        rule.setHeroInvincible(heroObjGuid, invincible);
    }

    private void allowConfiguredBuildingTypes(GuideBattleEventRule rule, int mapId, int stepId) {
        if (rule == null || mapId <= 0 || stepId <= 0) {
            return;
        }
        for (GuideHurtBuildConfigManager.GuideHurtBuildCfg cfg : GuideHurtBuildConfigManager.getInstance().getConfigs(mapId, stepId)) {
            rule.allowBuildingTypeBeHurt(cfg.objNpcTypeId(), cfg.objType(), cfg.atkType());
        }
    }
}
