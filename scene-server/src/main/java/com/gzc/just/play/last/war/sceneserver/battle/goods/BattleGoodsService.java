package com.gzc.just.play.last.war.sceneserver.battle.goods;

import javax.inject.Inject;

import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * battle goods 入口编排服务：由每场战斗对象图持有，负责道具规则调用与同步通知。
 *
 * <p>SHALL 只把单位主键交给规则服务，SHALL NOT 持有或传递实体引用。
 */
@BattleScope
public class BattleGoodsService implements InBattleService {

    private final BattleSession battleSession;

    /** 由每场战斗对象图构造注入本场根对象。 */
    @Inject
    public BattleGoodsService(BattleSession battleSession) {
        this.battleSession = battleSession;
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
        GoodsMutationResult result = battleSession.getGoodsRuleService().buyGoods(heroId, typeId);
        syncMutation(heroId, result);
    }

    private void runSellGoods(long userId, int goodsPos) {
        long heroId = resolveHeroId(userId);
        if (heroId <= 0) {
            return;
        }
        GoodsMutationResult result = battleSession.getGoodsRuleService().sellGoods(heroId, goodsPos);
        syncMutation(heroId, result);
    }

    private void runMoveGoods(long userId, int fromPos, int toPos) {
        long heroId = resolveHeroId(userId);
        if (heroId <= 0) {
            return;
        }
        GoodsMutationResult result = battleSession.getGoodsRuleService().moveGoods(heroId, fromPos, toPos);
        syncMutation(heroId, result);
    }

    private void runUseGoods(long userId, int goodsPos, GoodsUseBridge goodsUseBridge) {
        long heroId = resolveHeroId(userId);
        if (heroId <= 0) {
            return;
        }
        GoodsUseResult result = battleSession.getGoodsRuleService().useGoods(heroId, goodsPos);
        syncUseResult(heroId, result);
        if (result.success() && goodsUseBridge != null && result.skillId() > 0) {
            goodsUseBridge.useSkill(userId, result.skillId());
        }
    }

    private long resolveHeroId(long userId) {
        if (userId <= 0) {
            return 0;
        }

        Long heroObjGuid = battleSession.getCapabilityBundle().getPlayerHeroObjGuid(userId);
        return heroObjGuid == null || heroObjGuid <= 0 ? 0 : heroObjGuid;
    }

    private void syncMutation(long heroId,
        GoodsMutationResult result) {
        if (heroId <= 0 || result == null || !result.success()) {
            return;
        }

        if (result.cpChanged()) {
            GameUnit unit = battleSession.getCapabilityBundle().getUnit(heroId);
            if (unit != null) {
                battleSession.notifyCurCp(heroId, unit.getPersonalCp(), unit.getTeamCp());
            }
        }
        if (result.goodsChanged()) {
            battleSession.notifyService().notifyGoodsInfoChanged(heroId);
        }
        if (result.heroChanged()) {
            battleSession.getCapabilityBundle().notifyHeroInfoChanged(heroId);
        }
    }

    private void syncUseResult(long heroId,
        GoodsUseResult result) {
        if (heroId <= 0 || result == null || !result.success()) {
            return;
        }

        if (result.goodsChanged()) {
            battleSession.notifyService().notifyGoodsInfoChanged(heroId);
        }
        if (result.heroChanged()) {
            battleSession.getCapabilityBundle().notifyHeroInfoChanged(heroId);
        }
    }

}
