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
 * 战斗消息处理器
 */
@Component
public class BattleMessageHandler {
    private static final Logger logger = LoggerFactory.getLogger(BattleMessageHandler.class);
    
    @Autowired
    @Lazy
    private BattleManager battleManager;
    
    /**
     * 处理进入战斗
     */
    public CompletableFuture<Void> handleEnterBattle(User user, long battleId) {
        return CompletableFuture.runAsync(() -> {
            try {
                Battle battle = battleManager.getBattle(battleId);
                if (battle != null) {
                    // 添加用户到战斗
                    // 添加到战斗信息数组中
                    // 发送进入战斗成功消息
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
     * 处理选择英雄
     */
    public CompletableFuture<Void> handleSelectHero(User user, int heroTypeId) {
        return CompletableFuture.runAsync(() -> {
            try {
                Battle battle = battleManager.getBattle(user.getBattleId());
                if (battle != null) {
                    // 设置英雄类型
                    // 发送选择英雄成功消息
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
     * 处理移动指令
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
     * 处理停止移动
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
     * 处理使用技能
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
     * 处理购买物品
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
     * 处理自动攻击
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
    
    // 发送响应消息的方法
    private void sendEnterBattleResponse(User user, boolean success) {
        // 实现发送进入战斗响应到客户端
    }
    
    private void sendSelectHeroResponse(User user, boolean success, int heroTypeId) {
        // 实现发送选择英雄响应到客户端
    }
    
    private void sendBuyGoodsResponse(User user, boolean success, int goodsId) {
        // 实现发送购买物品响应到客户端
    }
}