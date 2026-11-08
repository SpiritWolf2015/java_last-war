package com.gzc.just.play.last.war.sceneserver.battle.combat;

import javax.inject.Inject;

import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;

/**
 * 战斗类入站消息编排服务（service 层）。
 *
 * <p>承接玩家攻击 / 用技能与锁定目标消息的入口层参数校验与委托，
 * 业务逻辑仍由战斗子域服务承载。本服务为战斗级组件，由战斗对象图在构造时注入本场依赖，
 * 不持有跨战斗状态，不提供全局反查入口。
 */
@BattleScope
public class BattleCombatMessageService implements InBattleService {

    /** 战斗子域服务：攻击与锁定目标。 */
    private final BattleCombatAppService battleCombatAppService;

    /**
     * 由 Dagger 战斗对象图构造。
     *
     * @param battleCombatAppService 战斗子域服务
     */
    @Inject
    public BattleCombatMessageService(BattleCombatAppService battleCombatAppService) {
        this.battleCombatAppService = battleCombatAppService;
    }

    /**
     * 正式开打后：处理玩家攻击 / 用技能。
     *
     * <p>现阶段实现目标：
     * - 支持 LockTar 锁定目标 + UseSkill 触发一次伤害
     * - 广播 HPChange（robot-client 已有 handler，可观测）
     */
    public void handlePlayerAttack(Long userId, Long targetIdIgnored, Integer skillId) {
        if (userId == null || userId <= 0) {
            return;
        }
        battleCombatAppService.attack(userId, skillId != null ? skillId : 0);
    }

    /**
     * GCToSS.LockTar：锁定目标。
     */
    public void handleLockTarget(Long userId, Long targetObjGuid) {
        if (userId == null || userId <= 0) {
            return;
        }
        battleCombatAppService.lockTarget(userId, targetObjGuid != null ? targetObjGuid : 0L);
    }
}
