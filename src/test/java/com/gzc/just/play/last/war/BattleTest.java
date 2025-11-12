package com.gzc.just.play.last.war;

import com.gzc.just.play.last.war.constants.BattleType;
import com.gzc.just.play.last.war.manager.Battle;
import com.gzc.just.play.last.war.manager.BattleManager;
import com.gzc.just.play.last.war.model.User;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.concurrent.CompletableFuture;

/**
 * 战斗系统测试
 */
@SpringBootTest
public class BattleTest {
    
    @Autowired
    private BattleManager battleManager;
    
    @Test
    public void testCreateBattle() {
        // 创建战斗
        CompletableFuture<Battle> battleFuture = battleManager.createBattle(BattleType.FREE, 1);
        
        // 等待创建完成
        battleFuture.thenAccept(battle -> {
            System.out.println("Battle created with ID: " + battle.getId());
            
            // 创建测试用户
            User user1 = new User(1001L, "TestUser1", 10);
            User user2 = new User(1002L, "TestUser2", 10);
            
            // 添加用户到战斗管理器
            battleManager.addUser(user1);
            battleManager.addUser(user2);
            
            // 模拟用户选择英雄
            // 这里应该通过消息处理器处理
            System.out.println("Users added to battle");
        }).join();
    }
    
    @Test
    public void testBattleLoop() {
        // 创建战斗
        CompletableFuture<Battle> battleFuture = battleManager.createBattle(BattleType.FREE, 1);
        
        // 等待创建完成
        battleFuture.thenAccept(battle -> {
            System.out.println("Starting battle test");
            
            // 模拟战斗循环
            for (int i = 0; i < 10; i++) {
                battle.update(System.currentTimeMillis(), 50);
                try {
                    Thread.sleep(50); // 模拟20 TPS
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }
            
            System.out.println("Battle test completed");
        }).join();
    }
}