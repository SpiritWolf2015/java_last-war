package com.gzc.just.play.last.war.sceneserver.battle.goods;

import javax.inject.Inject;

import com.gzc.just.play.last.war.sceneserver.battle.combat.BattleCombatAppService;
import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;

/**
 * 道具类入站消息编排服务（service 层）。
 *
 * <p>承接购买 / 使用 / 出售 / 移动道具四个消息的入口层参数校验与委托，
 * 业务逻辑仍由道具子域服务与战斗子域服务承载。本服务为战斗级组件，由战斗对象图在构造时
 * 注入本场依赖，不持有跨战斗状态，不提供全局反查入口。
 */
@BattleScope
public class BattleGoodsMessageService implements InBattleService {

    /** 道具子域服务：道具规则与命令投递。 */
    private final BattleGoodsService battleGoodsService;

    /** 战斗子域服务：使用道具时复用技能释放链路。 */
    private final BattleCombatAppService battleCombatAppService;

    /**
     * 由 Dagger 战斗对象图构造。
     *
     * @param battleGoodsService     道具子域服务
     * @param battleCombatAppService 战斗子域服务
     */
    @Inject
    public BattleGoodsMessageService(BattleGoodsService battleGoodsService,
        BattleCombatAppService battleCombatAppService) {
        this.battleGoodsService = battleGoodsService;
        this.battleCombatAppService = battleCombatAppService;
    }

    /**
     * AskBuyGoods：对齐 C++ 购买长尾语义，入口层仅保留参数校验并委托给 goods 子域服务。
     */
    public void handleBuyGoods(Long userId, Integer typeId) {
        if (userId == null || userId <= 0 || typeId == null || typeId <= 0) {
            return;
        }
        battleGoodsService.buyGoods(userId, typeId);
    }

    /**
     * AskUseGoods：入口层仅保留参数校验，并通过 goods 子域服务 + combat bridge 复用技能释放链路。
     */
    public void handleUseGoods(Long userId, Integer goodsPos) {
        if (userId == null || userId <= 0 || goodsPos == null || goodsPos < 0) {
            return;
        }
        battleGoodsService.useGoods(userId, goodsPos, new CombatSkillUseBridge(battleCombatAppService));
    }

    /**
     * AskSellGoods：对齐 C++ `AskSelGoods`，入口层仅保留参数校验并委托给 goods 子域服务。
     */
    public void handleSellGoods(Long userId, Integer goodsPos) {
        if (userId == null || userId <= 0 || goodsPos == null || goodsPos < 0) {
            return;
        }
        battleGoodsService.sellGoods(userId, goodsPos);
    }

    /**
     * AskMoveGoods：对齐 C++ `AskMoveGoods`，入口层仅保留参数校验并委托给 goods 子域服务。
     */
    public void handleMoveGoods(Long userId, Integer fromPos, Integer toPos) {
        if (userId == null || userId <= 0 || fromPos == null || fromPos < 0 || toPos == null || toPos < 0) {
            return;
        }
        battleGoodsService.moveGoods(userId, fromPos, toPos);
    }
}
