package com.gzc.just.play.last.war.sceneserver.battle.goods;

import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.util.BattleCommandExecutor;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;

/**
 * battle goods 入口编排服务：负责 battle/session 定位、提交 command 与同步通知。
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
        Hero hero = resolveHero(session, userId);
        if (hero == null) {
            return;
        }
        GoodsMutationResult result = session.getGoodsRuleService().buyGoods(hero, typeId);
        syncMutation(session, hero, result);
    }

    void runSellGoods(BattleSession session, long userId, int goodsPos) {
        Hero hero = resolveHero(session, userId);
        if (hero == null) {
            return;
        }
        GoodsMutationResult result = session.getGoodsRuleService().sellGoods(hero, goodsPos);
        syncMutation(session, hero, result);
    }

    void runMoveGoods(BattleSession session, long userId, int fromPos, int toPos) {
        Hero hero = resolveHero(session, userId);
        if (hero == null) {
            return;
        }
        GoodsMutationResult result = session.getGoodsRuleService().moveGoods(hero, fromPos, toPos);
        syncMutation(session, hero, result);
    }

    void runUseGoods(BattleSession session, long userId, int goodsPos, GoodsUseBridge goodsUseBridge) {
        Hero hero = resolveHero(session, userId);
        if (hero == null) {
            return;
        }
        GoodsUseResult result = session.getGoodsRuleService().useGoods(hero, goodsPos);
        syncUseResult(session, hero, result);
        if (result.success() && goodsUseBridge != null && result.skillId() > 0) {
            goodsUseBridge.useSkill(userId, result.skillId());
        }
    }

    private Hero resolveHero(BattleSession session, long userId) {
        if (session == null || userId <= 0) {
            return null;
        }

        Long heroObjGuid = session.getCapabilityBundle().getPlayerHeroObjGuid(userId);
        if (heroObjGuid == null || heroObjGuid <= 0) {
            return null;
        }

        GameUnit unit = session.getCapabilityBundle().getUnit(heroObjGuid);
        return unit instanceof Hero hero ? hero : null;
    }

    private void syncMutation(BattleSession session,
        Hero hero,
        GoodsMutationResult result) {
        if (session == null || hero == null || result == null || !result.success()) {
            return;
        }

        long heroObjGuid = hero.getObjectId();
        if (heroObjGuid <= 0) {
            return;
        }

        if (result.cpChanged()) {
            session.notifyCurCp(heroObjGuid, hero.getPersonalCp(), hero.getTeamCp());
        }
        if (result.goodsChanged()) {
            session.notifyService().notifyGoodsInfoChanged(heroObjGuid);
        }
        if (result.heroChanged()) {
            session.getCapabilityBundle().notifyHeroInfoChanged(heroObjGuid);
        }
    }

    private void syncUseResult(BattleSession session,
        Hero hero,
        GoodsUseResult result) {
        if (session == null || hero == null || result == null || !result.success()) {
            return;
        }

        long heroObjGuid = hero.getObjectId();
        if (heroObjGuid <= 0) {
            return;
        }

        if (result.goodsChanged()) {
            session.notifyService().notifyGoodsInfoChanged(heroObjGuid);
        }
        if (result.heroChanged()) {
            session.getCapabilityBundle().notifyHeroInfoChanged(heroObjGuid);
        }
    }

}
