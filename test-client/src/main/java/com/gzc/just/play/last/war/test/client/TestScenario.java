package com.gzc.just.play.last.war.test.client;

import com.gzc.just.play.last.war.common.message.MessageConstants;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.Random;

/**
 * 测试场景
 * 模拟Unity客户端发送各种游戏操作消息
 */
@Slf4j
@Component
public class TestScenario {
    
    @Autowired
    private TestNettyClient nettyClient;
    
    private final Random random = new Random();
    
    /**
     * 执行测试场景
     */
    public void execute() {
        if (!nettyClient.getChannel().isActive()) {
            return;
        }
        
        // 随机选择一个测试场景
        int scenarioType = random.nextInt(5);
        switch (scenarioType) {
            case 0:
                simulateHeroMove();
                break;
            case 1:
                simulateSkillUse();
                break;
            case 2:
                simulateAttack();
                break;
            case 3:
                simulatePurchaseItem();
                break;
            case 4:
                simulateUseItem();
                break;
            default:
                break;
        }
    }
    
    /**
     * 模拟英雄移动
     */
    private void simulateHeroMove() {
        try {
            // 生成随机位置
            float x = random.nextFloat() * 1000;
            float z = random.nextFloat() * 1000;
            
            String moveInfo = String.format("{\"x\":%.2f,\"z\":%.2f,\"speed\":5.5}", x, z);
            byte[] moveData = moveInfo.getBytes(StandardCharsets.UTF_8);
            
            boolean success = nettyClient.sendMessage(MessageConstants.CG_MOVE_HERO, moveData);
            if (success) {
                log.debug("Sent hero move message: {}", moveInfo);
            }
        } catch (Exception e) {
            log.error("Error simulating hero move", e);
        }
    }
    
    /**
     * 模拟技能使用
     */
    private void simulateSkillUse() {
        try {
            // 生成随机技能ID和目标
            int skillId = 1000 + random.nextInt(5);
            long targetId = 1000 + random.nextInt(100);
            
            String skillInfo = String.format("{\"skillId\":%d,\"targetId\":%d}", skillId, targetId);
            byte[] skillData = skillInfo.getBytes(StandardCharsets.UTF_8);
            
            boolean success = nettyClient.sendMessage(MessageConstants.CG_USE_SKILL, skillData);
            if (success) {
                log.debug("Sent skill use message: {}", skillInfo);
            }
        } catch (Exception e) {
            log.error("Error simulating skill use", e);
        }
    }
    
    /**
     * 模拟攻击
     */
    private void simulateAttack() {
        try {
            // 生成随机目标
            long targetId = 1000 + random.nextInt(100);
            
            String attackInfo = String.format("{\"targetId\":%d}", targetId);
            byte[] attackData = attackInfo.getBytes(StandardCharsets.UTF_8);
            
            boolean success = nettyClient.sendMessage(MessageConstants.CG_ATTACK_TARGET, attackData);
            if (success) {
                log.debug("Sent attack message: {}", attackInfo);
            }
        } catch (Exception e) {
            log.error("Error simulating attack", e);
        }
    }
    
    /**
     * 模拟购买物品
     */
    private void simulatePurchaseItem() {
        try {
            // 生成随机物品ID
            int itemId = 2000 + random.nextInt(50);
            int count = 1 + random.nextInt(5);
            
            String purchaseInfo = String.format("{\"itemId\":%d,\"count\":%d}", itemId, count);
            byte[] purchaseData = purchaseInfo.getBytes(StandardCharsets.UTF_8);
            
            boolean success = nettyClient.sendMessage(MessageConstants.CG_PURCHASE_ITEM, purchaseData);
            if (success) {
                log.debug("Sent purchase item message: {}", purchaseInfo);
            }
        } catch (Exception e) {
            log.error("Error simulating purchase item", e);
        }
    }
    
    /**
     * 模拟使用物品
     */
    private void simulateUseItem() {
        try {
            // 生成随机物品ID
            int itemId = 2000 + random.nextInt(50);
            long targetId = 1000 + random.nextInt(100);
            
            String useItemInfo = String.format("{\"itemId\":%d,\"targetId\":%d}", itemId, targetId);
            byte[] useItemData = useItemInfo.getBytes(StandardCharsets.UTF_8);
            
            boolean success = nettyClient.sendMessage(MessageConstants.CG_USE_ITEM, useItemData);
            if (success) {
                log.debug("Sent use item message: {}", useItemInfo);
            }
        } catch (Exception e) {
            log.error("Error simulating use item", e);
        }
    }
}