package com.gzc.just.play.last.war.message;

import com.gzc.just.play.last.war.game.GameUnit;
import com.gzc.just.play.last.war.game.Hero;
import com.gzc.just.play.last.war.manager.Battle;
import com.gzc.just.play.last.war.manager.BattleManager;
import com.gzc.just.play.last.war.model.User;
import com.gzc.just.play.last.war.model.Vector3D;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Component;

import java.util.concurrent.CompletableFuture;

/**
 * æææ¶æ¯å¤çå?
 */
@Component
public class BattleMessageHandler {
    private static final Logger logger = LoggerFactory.getLogger(BattleMessageHandler.class);
    
    @Autowired
    @Lazy
    private BattleManager battleManager;
    
    /**
     * å¤çè¿å¥ææ
     */
    public CompletableFuture<Void> handleEnterBattle(User user, long battleId) {
        return CompletableFuture.runAsync(() -> {
            try {
                Battle battle = battleManager.getBattle(battleId);
                if (battle != null) {
                    // æ·»å ç¨æ·å°ææ?
                    // æ·»å å°ææä¿¡æ¯æ°ç»ä¸­
                    // åéè¿å¥æææåæ¶æ?
                    sendEnterBattleResponse(user, true);
                } else {
                    sendEnterBattleResponse(user, false);
                }
            } catch (Exception e) {
                logger.error("Handle enter battle error", e);
                sendEnterBattleResponse(user, false);
            }
        });
    }
    
    /**
     * å¤çéæ©è±é
     */
    public CompletableFuture<Void> handleSelectHero(User user, int heroTypeId) {
        return CompletableFuture.runAsync(() -> {
            try {
                Battle battle = battleManager.getBattle(user.getBattleId());
                if (battle != null) {
                    // è®¾ç½®è±éç±»å
                    // åééæ©è±éæåæ¶æ¯
                    sendSelectHeroResponse(user, true, heroTypeId);
                } else {
                    sendSelectHeroResponse(user, false, heroTypeId);
                }
            } catch (Exception e) {
                logger.error("Handle select hero error", e);
                sendSelectHeroResponse(user, false, heroTypeId);
            }
        });
    }
    
    /**
     * å¤çç§»å¨æä»¤
     */
    public CompletableFuture<Void> handleMoveDir(User user, float dirX, float dirZ) {
        return CompletableFuture.runAsync(() -> {
            try {
                Battle battle = battleManager.getBattle(user.getBattleId());
                if (battle != null) {
                    Hero hero = battle.getHero(user.getGuid());
                    if (hero != null && !hero.isDead()) {
                        Vector3D direction = new Vector3D(dirX, 0, dirZ);
                        hero.beginMove(direction, true);
                    }
                }
            } catch (Exception e) {
                logger.error("Handle move dir error", e);
            }
        });
    }
    
    /**
     * å¤çåæ­¢ç§»å¨
     */
    public CompletableFuture<Void> handleStopMove(User user) {
        return CompletableFuture.runAsync(() -> {
            try {
                Battle battle = battleManager.getBattle(user.getBattleId());
                if (battle != null) {
                    Hero hero = battle.getHero(user.getGuid());
                    if (hero != null && !hero.isDead()) {
                        hero.beginFree(true);
                    }
                }
            } catch (Exception e) {
                logger.error("Handle stop move error", e);
            }
        });
    }
    
    /**
     * å¤çä½¿ç¨æè?
     */
    public CompletableFuture<Void> handleUseSkill(User user, int skillIndex, 
                                              float targetX, float targetZ, long targetGuid) {
        return CompletableFuture.runAsync(() -> {
            try {
                Battle battle = battleManager.getBattle(user.getBattleId());
                if (battle != null) {
                    Hero hero = battle.getHero(user.getGuid());
                    if (hero != null && !hero.isDead()) {
                        Vector3D targetPos = new Vector3D(targetX, 0, targetZ);
                        GameUnit targetUnit = battle.getGameUnit(targetGuid);
                        hero.useSkill(skillIndex, targetPos, targetUnit);
                    }
                }
            } catch (Exception e) {
                logger.error("Handle use skill error", e);
            }
        });
    }
    
    /**
     * å¤çè´­ä¹°ç©å
     */
    public CompletableFuture<Void> handleBuyGoods(User user, int goodsId) {
        return CompletableFuture.runAsync(() -> {
            try {
                Battle battle = battleManager.getBattle(user.getBattleId());
                if (battle != null) {
                    Hero hero = battle.getHero(user.getGuid());
                    if (hero != null && !hero.isDead()) {
                        boolean success = hero.buyGoods(goodsId);
                        sendBuyGoodsResponse(user, success, goodsId);
                    }
                }
            } catch (Exception e) {
                logger.error("Handle buy goods error", e);
                sendBuyGoodsResponse(user, false, goodsId);
            }
        });
    }
    
    /**
     * å¤çèªå¨æ»å»
     */
    public CompletableFuture<Void> handleAutoAttack(User user, boolean enable) {
        return CompletableFuture.runAsync(() -> {
            try {
                Battle battle = battleManager.getBattle(user.getBattleId());
                if (battle != null) {
                    Hero hero = battle.getHero(user.getGuid());
                    if (hero != null) {
                        hero.setAutoAttack(enable);
                    }
                }
            } catch (Exception e) {
                logger.error("Handle auto attack error", e);
            }
        });
    }
    
    // åéååºæ¶æ¯çæ¹æ³
    private void sendEnterBattleResponse(User user, boolean success) {
        // å®ç°åéè¿å¥ææååºå°å®¢æ·ç«?
    }
    
    private void sendSelectHeroResponse(User user, boolean success, int heroTypeId) {
        // å®ç°åééæ©è±éååºå°å®¢æ·ç«¯
    }
    
    private void sendBuyGoodsResponse(User user, boolean success, int goodsId) {
        // å®ç°åéè´­ä¹°ç©åååºå°å®¢æ·ç«?
    }
}
