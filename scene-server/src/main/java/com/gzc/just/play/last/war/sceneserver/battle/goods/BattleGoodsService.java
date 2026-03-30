package com.gzc.just.play.last.war.sceneserver.battle.goods;

import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.manager.EnhancedBattleSessionManager;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleInfo;
import com.gzc.just.play.last.war.sceneserver.battle.service.BattleService;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.function.Consumer;

/**
 * battle goods 入口编排服务：负责 battle/session 定位、提交 command 与同步通知。
 */
@Service
public class BattleGoodsService {

    @Autowired
    private BattleService battleService;

    @Autowired
    private EnhancedBattleSessionManager enhancedBattleSessionManager;

    public void buyGoods(long userId, int typeId) {
        executeInBattle(userId, session -> {
            Hero hero = resolveHero(session, userId);
            if (hero == null) {
                return;
            }

            BattleGoodsRuleService.GoodsMutationResult result = session.getGoodsRuleService().buyGoods(hero, typeId);
            syncMutation(session, hero, result);
        });
    }

    public void sellGoods(long userId, int goodsPos) {
        executeInBattle(userId, session -> {
            Hero hero = resolveHero(session, userId);
            if (hero == null) {
                return;
            }

            BattleGoodsRuleService.GoodsMutationResult result = session.getGoodsRuleService().sellGoods(hero, goodsPos);
            syncMutation(session, hero, result);
        });
    }

    public void moveGoods(long userId, int fromPos, int toPos) {
        executeInBattle(userId, session -> {
            Hero hero = resolveHero(session, userId);
            if (hero == null) {
                return;
            }

            BattleGoodsRuleService.GoodsMutationResult result = session.getGoodsRuleService().moveGoods(hero, fromPos, toPos);
            syncMutation(session, hero, result);
        });
    }

    /**
     * 第一阶段收尾项：通过显式 bridge 把 goods 使用后的技能释放衔接回 combat 入口，避免 goods 反向依赖 handler。
     */
    public void useGoods(long userId, int goodsPos, GoodsUseBridge goodsUseBridge) {
        executeInBattle(userId, session -> {
            Hero hero = resolveHero(session, userId);
            if (hero == null) {
                return;
            }

            BattleGoodsRuleService.GoodsUseResult result = session.getGoodsRuleService().useGoods(hero, goodsPos);
            syncUseResult(session, hero, result);
            if (result.success() && goodsUseBridge != null && result.skillId() > 0) {
                goodsUseBridge.useSkill(userId, result.skillId());
            }
        });
    }

    private void executeInBattle(long userId, Consumer<BattleSession> action) {

        if (userId <= 0 || action == null) {
            return;
        }

        BattleInfo battle = battleService.getUserBattle(userId);
        if (battle == null || battle.getBattleId() <= 0) {
            return;
        }

        BattleSession session = enhancedBattleSessionManager.getBattleSession(battle.getBattleId());
        if (session == null) {
            return;
        }

        session.submitCommand(action::accept);
    }

    private Hero resolveHero(BattleSession session, long userId) {
        if (session == null || userId <= 0) {
            return null;
        }

        Long heroObjGuid = session.getPlayerHeroObjGuid(userId);
        if (heroObjGuid == null || heroObjGuid <= 0) {
            return null;
        }

        GameUnit unit = session.getUnit(heroObjGuid);
        return unit instanceof Hero hero ? hero : null;
    }

    private void syncMutation(BattleSession session,
                              Hero hero,
                              BattleGoodsRuleService.GoodsMutationResult result) {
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
            session.notifyGoodsInfoChanged(heroObjGuid);
        }
        if (result.heroChanged()) {
            session.notifyHeroInfoChanged(heroObjGuid);
        }
    }

    private void syncUseResult(BattleSession session,
                               Hero hero,
                               BattleGoodsRuleService.GoodsUseResult result) {
        if (session == null || hero == null || result == null || !result.success()) {
            return;
        }

        long heroObjGuid = hero.getObjectId();
        if (heroObjGuid <= 0) {
            return;
        }

        if (result.goodsChanged()) {
            session.notifyGoodsInfoChanged(heroObjGuid);
        }
        if (result.heroChanged()) {
            session.notifyHeroInfoChanged(heroObjGuid);
        }
    }

    @FunctionalInterface
    public interface GoodsUseBridge {
        void useSkill(long userId, int skillId);
    }
}

