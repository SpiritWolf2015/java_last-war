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
 * ææç³»ç»æµè¯
 */
@SpringBootTest
public class BattleTest {
    
    @Autowired
    private BattleManager battleManager;
    
    @Test
    public void testCreateBattle() {
        // åå»ºææ
        CompletableFuture<Battle> battleFuture = battleManager.createBattle(BattleType.FREE, 1);
        
        // ç­å¾åå»ºå®æ
        battleFuture.thenAccept(battle -> {
            System.out.println("Battle created with ID: " + battle.getId());
            
            // åå»ºæµè¯ç¨æ·
            User user1 = new User(1001L, "TestUser1", 10);
            User user2 = new User(1002L, "TestUser2", 10);
            
            // æ·»å ç¨æ·å°ææç®¡çå¨
            battleManager.addUser(user1);
            battleManager.addUser(user2);
            
            // æ¨¡æç¨æ·éæ©è±é
            // è¿éåºè¯¥éè¿æ¶æ¯å¤çå¨å¤ç?
            System.out.println("Users added to battle");
        }).join();
    }
    
    @Test
    public void testBattleLoop() {
        // åå»ºææ
        CompletableFuture<Battle> battleFuture = battleManager.createBattle(BattleType.FREE, 1);
        
        // ç­å¾åå»ºå®æ
        battleFuture.thenAccept(battle -> {
            System.out.println("Starting battle test");
            
            // æ¨¡æææå¾ªç¯
            for (int i = 0; i < 10; i++) {
                battle.update(System.currentTimeMillis(), 50);
                try {
                    Thread.sleep(50); // æ¨¡æ20 TPS
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }
            
            System.out.println("Battle test completed");
        }).join();
    }
}
