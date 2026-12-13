package com.gzc.just.play.last.war.sceneserver.battle.goods;

import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.util.BattleCommandExecutor;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * battle goods 入口编排服务：负责 battle/session 定位、提交 command 与同步通知。
 *
 * <p>进入 battle 线程后 SHALL 只把单位主键交给规则服务，SHALL NOT 持有或传递实体引用。
 */
public class BattleGoodsService implements InBattleService {

    BattleCommandExecutor battleCommandExecutor;

    /** 兼容历史测试：单测直接 new 本类后通过反射注入依赖。 */
    public BattleGoodsService() {
    }

    /** 由显式装配入口构造注入，SHALL NOT 由 Dagger 图构造。 */
    public BattleGoodsService(BattleCommandExecutor battleCommandExecutor) {
        this.battleCommandExecutor = battleCommandExecutor;
    }

    public void buyGoods(long userId, int typeId) {
        battleCommandExecutor.executeInBattle(userId, new BuyGoodsAction(this, userId, typeId));
    }

    public void sellGoods(long userId, int goodsPos) {
        battleCommandExecutor.executeInBattle(userId, new SellGoodsAction(this, userId, goodsPos));
    }

    public void moveGoods(long userId, int fromPos, int toPos) {
        battleCommandExecutor.executeInBattle(userId, new MoveGoodsAction(this, userId, fromPos, toPos));
    }

    /**
     * 第一阶段收尾项：通过显式 bridge 把 goods 使用后的技能释放衔接回 combat 入口，避免 goods 反向依赖 handler。
     */
    public void useGoods(long userId, int goodsPos, GoodsUseBridge goodsUseBridge) {
        battleCommandExecutor.executeInBattle(userId,
            new UseGoodsAction(this, userId, goodsPos, goodsUseBridge));
    }

    void runBuyGoods(BattleSession session, long userId, int typeId) {
        long heroId = resolveHeroId(session, userId);
        if (heroId <= 0) {
            return;
        }
        GoodsMutationResult result = session.getGoodsRuleService().buyGoods(heroId, typeId);
        syncMutation(session, heroId, result);
    }

    void runSellGoods(BattleSession session, long userId, int goodsPos) {
        long heroId = resolveHeroId(session, userId);
        if (heroId <= 0) {
            return;
        }
        GoodsMutationResult result = session.getGoodsRuleService().sellGoods(heroId, goodsPos);
        syncMutation(session, heroId, result);
    }

    void runMoveGoods(BattleSession session, long userId, int fromPos, int toPos) {
        long heroId = resolveHeroId(session, userId);
        if (heroId <= 0) {
            return;
        }
        GoodsMutationResult result = session.getGoodsRuleService().moveGoods(heroId, fromPos, toPos);
        syncMutation(session, heroId, result);
    }

    void runUseGoods(BattleSession session, long userId, int goodsPos, GoodsUseBridge goodsUseBridge) {
        long heroId = resolveHeroId(session, userId);
        if (heroId <= 0) {
            return;
        }
        GoodsUseResult result = session.getGoodsRuleService().useGoods(heroId, goodsPos);
        syncUseResult(session, heroId, result);
        if (result.success() && goodsUseBridge != null && result.skillId() > 0) {
            goodsUseBridge.useSkill(userId, result.skillId());
        }
    }

    private long resolveHeroId(BattleSession session, long userId) {
        if (session == null || userId <= 0) {
            return 0;
        }

        Long heroObjGuid = session.getCapabilityBundle().getPlayerHeroObjGuid(userId);
        return heroObjGuid == null || heroObjGuid <= 0 ? 0 : heroObjGuid;
    }

    private void syncMutation(BattleSession session,
        long heroId,
        GoodsMutationResult result) {
        if (session == null || heroId <= 0 || result == null || !result.success()) {
            return;
        }

        if (result.cpChanged()) {
            GameUnit unit = session.getCapabilityBundle().getUnit(heroId);
            if (unit != null) {
                session.notifyCurCp(heroId, unit.getPersonalCp(), unit.getTeamCp());
            }
        }
        if (result.goodsChanged()) {
            session.notifyService().notifyGoodsInfoChanged(heroId);
        }
        if (result.heroChanged()) {
            session.getCapabilityBundle().notifyHeroInfoChanged(heroId);
        }
    }

    private void syncUseResult(BattleSession session,
        long heroId,
        GoodsUseResult result) {
        if (session == null || heroId <= 0 || result == null || !result.success()) {
            return;
        }

        if (result.goodsChanged()) {
            session.notifyService().notifyGoodsInfoChanged(heroId);
        }
        if (result.heroChanged()) {
            session.getCapabilityBundle().notifyHeroInfoChanged(heroId);
        }
    }

}
