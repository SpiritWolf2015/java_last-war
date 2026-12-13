package com.gzc.just.play.last.war.sceneserver.battle.action;

import javax.inject.Inject;

import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleSpecialActionAppService;

/**
 * 特殊行为类入站消息编排服务（service 层）。
 *
 * <p>承接吸收野怪与爆气两个消息的入口层参数校验与委托，
 * 业务逻辑仍由特殊行为子域服务承载。本服务为战斗级组件，由战斗对象图在构造时注入本场依赖，
 * 不持有跨战斗状态，不提供全局反查入口。
 */
@BattleScope
public class BattleSpecialActionMessageService implements InBattleService {

    /** 特殊行为子域服务：吸收野怪与爆气。 */
    private final BattleSpecialActionAppService battleSpecialActionAppService;

    /**
     * 由 Dagger 战斗对象图构造。
     *
     * @param battleSpecialActionAppService 特殊行为子域服务
     */
    @Inject
    public BattleSpecialActionMessageService(BattleSpecialActionAppService battleSpecialActionAppService) {
        this.battleSpecialActionAppService = battleSpecialActionAppService;
    }

    /**
     * AskAbsorbMonster：入口层仅保留参数校验，并委托给 special action 子域服务。
     */
    public void handleAbsorbMonster(Long userId, Integer removeSlot) {
        if (userId == null || userId <= 0) {
            return;
        }
        int slot = (removeSlot != null && removeSlot >= 0) ? removeSlot : 0;
        battleSpecialActionAppService.absorbMonster(userId, slot);
    }

    /**
     * AskGasExplosion：最小闭环对齐 C++ 爆气入口。
     */
    public void handleGasExplosion(Long userId) {
        if (userId == null || userId <= 0) {
            return;
        }
        battleSpecialActionAppService.gasExplosion(userId);
    }
}
