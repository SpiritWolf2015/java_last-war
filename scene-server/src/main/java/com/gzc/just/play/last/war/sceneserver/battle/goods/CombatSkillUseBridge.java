package com.gzc.just.play.last.war.sceneserver.battle.goods;

import com.gzc.just.play.last.war.sceneserver.battle.combat.BattleCombatAppService;

/**
 * 把道具使用后的技能释放桥接到 combat 入口，以具名顶层类替代方法引用。
 */
public class CombatSkillUseBridge implements BattleGoodsService.GoodsUseBridge {

    private final BattleCombatAppService battleCombatAppService;

    /**
     * 构造技能释放桥接。
     *
     * @param battleCombatAppService 战斗子域服务
     */
    public CombatSkillUseBridge(BattleCombatAppService battleCombatAppService) {
        this.battleCombatAppService = battleCombatAppService;
    }

    @Override
    public void useSkill(long userId, int skillId) {
        battleCombatAppService.attack(userId, skillId);
    }
}
