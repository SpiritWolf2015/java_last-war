package com.gzc.just.play.last.war.sceneserver.battle.goods;

import javax.inject.Inject;

import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleGoodsRuleService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleNotifyService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleCapabilityBundle;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * battle goods 入口编排服务：由每场战斗对象图持有，经编译期图注入子域服务，负责道具规则调用与同步通知。
 *
 * <p>SHALL 只把单位主键交给规则服务，SHALL NOT 持有或传递实体引用。
 */
@BattleScope
public class BattleGoodsService implements InBattleService {

    /** 道具规则服务。 */
    private final BattleGoodsRuleService goodsRuleService;

    /** 单位能力发布承载者。 */
    private final BattleCapabilityBundle capabilityBundle;

    /** 通知服务。 */
    private final BattleNotifyService notifyService;

    /** 由每场战斗对象图构造注入本场子域服务。 */
    @Inject
    public BattleGoodsService(BattleGoodsRuleService goodsRuleService,
        BattleCapabilityBundle capabilityBundle, BattleNotifyService notifyService) {
        this.goodsRuleService = goodsRuleService;
        this.capabilityBundle = capabilityBundle;
        this.notifyService = notifyService;
    }

    public void buyGoods(long userId, int typeId) {
        runBuyGoods(userId, typeId);
    }

    public void sellGoods(long userId, int goodsPos) {
        runSellGoods(userId, goodsPos);
    }

    public void moveGoods(long userId, int fromPos, int toPos) {
        runMoveGoods(userId, fromPos, toPos);
    }

    /**
     * 第一阶段收尾项：通过显式 bridge 把 goods 使用后的技能释放衔接回 combat 入口，避免 goods 反向依赖 handler。
     */
    public void useGoods(long userId, int goodsPos, GoodsUseBridge goodsUseBridge) {
        runUseGoods(userId, goodsPos, goodsUseBridge);
    }

    private void runBuyGoods(long userId, int typeId) {
        long heroId = resolveHeroId(userId);
        if (heroId <= 0) {
            return;
        }
        GoodsMutationResult result = goodsRuleService.buyGoods(heroId, typeId);
        syncMutation(heroId, result);
    }

    private void runSellGoods(long userId, int goodsPos) {
        long heroId = resolveHeroId(userId);
        if (heroId <= 0) {
            return;
        }
        GoodsMutationResult result = goodsRuleService.sellGoods(heroId, goodsPos);
        syncMutation(heroId, result);
    }

    private void runMoveGoods(long userId, int fromPos, int toPos) {
        long heroId = resolveHeroId(userId);
        if (heroId <= 0) {
            return;
        }
        GoodsMutationResult result = goodsRuleService.moveGoods(heroId, fromPos, toPos);
        syncMutation(heroId, result);
    }

    private void runUseGoods(long userId, int goodsPos, GoodsUseBridge goodsUseBridge) {
        long heroId = resolveHeroId(userId);
        if (heroId <= 0) {
            return;
        }
        GoodsUseResult result = goodsRuleService.useGoods(heroId, goodsPos);
        syncUseResult(heroId, result);
        if (result.success() && goodsUseBridge != null && result.skillId() > 0) {
            goodsUseBridge.useSkill(userId, result.skillId());
        }
    }

    private long resolveHeroId(long userId) {
        if (userId <= 0) {
            return 0;
        }

        Long heroObjGuid = capabilityBundle.getPlayerHeroObjGuid(userId);
        return heroObjGuid == null || heroObjGuid <= 0 ? 0 : heroObjGuid;
    }

    private void syncMutation(long heroId,
        GoodsMutationResult result) {
        if (heroId <= 0 || result == null || !result.success()) {
            return;
        }

        if (result.cpChanged()) {
            GameUnit unit = capabilityBundle.getUnit(heroId);
            if (unit != null) {
                notifyService.notifyCurCp(heroId, unit.getPersonalCp(), unit.getTeamCp());
            }
        }
        if (result.goodsChanged()) {
            notifyService.notifyGoodsInfoChanged(heroId);
        }
        if (result.heroChanged()) {
            capabilityBundle.notifyHeroInfoChanged(heroId);
        }
    }

    private void syncUseResult(long heroId,
        GoodsUseResult result) {
        if (heroId <= 0 || result == null || !result.success()) {
            return;
        }

        if (result.goodsChanged()) {
            notifyService.notifyGoodsInfoChanged(heroId);
        }
        if (result.heroChanged()) {
            capabilityBundle.notifyHeroInfoChanged(heroId);
        }
    }

}
