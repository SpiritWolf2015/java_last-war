package com.gzc.just.play.last.war.sceneserver.battle.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.*;

/**
 * 战斗服务系统测试
 * 测试范围：战斗创建、玩家管理、状态管理等
 */
@DisplayName("战斗服务系统测试")
public class BattleServiceTest {

    private BattleService battleService;
    private GameUnit player1;
    private GameUnit player2;

    @BeforeEach
    void setUp() {
        battleService = new BattleService();
        player1 = createMockPlayer(1, "玩家1");
        player2 = createMockPlayer(2, "玩家2");
    }

    private GameUnit createMockPlayer(int id, String name) {
        GameUnit player = new GameUnit();
        player.setUnitId(id);
        player.setName(name);
        player.setHealth(100);
        player.setMaxHealth(100);
        return player;
    }

    @Test
    @DisplayName("创建战斗")
    void testCreateBattle() {
        Battle battle = battleService.createBattle("1v1", 2);
        assertThat(battle).isNotNull();
        assertThat(battle.getStatus()).isEqualTo("WAITING");
    }

    @Test
    @DisplayName("玩家加入战斗")
    void testPlayerJoinBattle() {
        Battle battle = battleService.createBattle("1v1", 2);
        battleService.playerJoinBattle(player1, battle);
        assertThat(battle.getPlayerCount()).isGreaterThan(0);
    }

    @Test
    @DisplayName("玩家离开战斗")
    void testPlayerLeaveBattle() {
        Battle battle = battleService.createBattle("1v1", 2);
        battleService.playerJoinBattle(player1, battle);
        battleService.playerLeaveBattle(player1, battle);
        assertThat(battle.getPlayerCount()).isEqualTo(0);
    }

    @Test
    @DisplayName("战斗开始")
    void testStartBattle() {
        Battle battle = battleService.createBattle("1v1", 2);
        battleService.playerJoinBattle(player1, battle);
        battleService.playerJoinBattle(player2, battle);
        
        battleService.startBattle(battle);
        assertThat(battle.getStatus()).isEqualTo("PLAYING");
    }

    @Test
    @DisplayName("战斗结束")
    void testEndBattle() {
        Battle battle = battleService.createBattle("1v1", 2);
        battleService.playerJoinBattle(player1, battle);
        battleService.playerJoinBattle(player2, battle);
        battleService.startBattle(battle);
        
        battleService.endBattle(battle);
        assertThat(battle.getStatus()).isEqualTo("FINISHED");
    }

    @Test
    @DisplayName("玩家死亡")
    void testPlayerDead() {
        player1.setHealth(0);
        boolean isDead = battleService.isPlayerDead(player1);
        assertThat(isDead).isTrue();
    }

    @Test
    @DisplayName("玩家复活")
    void testPlayerRevive() {
        player1.setHealth(0);
        battleService.revivePlayer(player1);
        assertThat(player1.getHealth()).isGreaterThan(0);
    }

    @Test
    @DisplayName("添加战斗日志")
    void testAddBattleLog() {
        Battle battle = battleService.createBattle("1v1", 2);
        battleService.addBattleLog(battle, "战斗开始");
        assertThat(battle.getLogs()).isNotEmpty();
    }

    @Test
    @DisplayName("获取战斗信息")
    void testGetBattleInfo() {
        Battle battle = battleService.createBattle("1v1", 2);
        String info = battleService.getBattleInfo(battle);
        assertThat(info).isNotEmpty();
    }

    @Test
    @DisplayName("检查战斗是否满员")
    void testBattleIsFull() {
        Battle battle = battleService.createBattle("1v1", 2);
        battleService.playerJoinBattle(player1, battle);
        battleService.playerJoinBattle(player2, battle);
        
        boolean isFull = battleService.isBattleFull(battle);
        assertThat(isFull).isTrue();
    }

    @Test
    @DisplayName("获取活跃战斗")
    void testGetActiveBattles() {
        Battle battle1 = battleService.createBattle("1v1", 2);
        Battle battle2 = battleService.createBattle("1v1", 2);
        
        assertThat(battleService.getActiveBattles()).hasSize(2);
    }

    @Test
    @DisplayName("计算战斗耗时")
    void testCalculateBattleDuration() {
        Battle battle = battleService.createBattle("1v1", 2);
        battleService.startBattle(battle);
        
        long duration = battleService.calculateDuration(battle);
        assertThat(duration).isGreaterThanOrEqualTo(0);
    }

    @Test
    @DisplayName("清除战斗记录")
    void testClearBattleRecords() {
        Battle battle = battleService.createBattle("1v1", 2);
        battleService.clearBattleRecords(battle);
        
        assertThat(battle.getLogs()).isEmpty();
    }

    @Test
    @DisplayName("战斗人数检查")
    void testGetBattlePlayerCount() {
        Battle battle = battleService.createBattle("1v1", 2);
        battleService.playerJoinBattle(player1, battle);
        
        int count = battleService.getBattlePlayerCount(battle);
        assertThat(count).isEqualTo(1);
    }

    @Test
    @DisplayName("战斗容量检查")
    void testGetBattleCapacity() {
        Battle battle = battleService.createBattle("1v1", 2);
        int capacity = battleService.getBattleCapacity(battle);
        assertThat(capacity).isEqualTo(2);
    }

    @Test
    @DisplayName("战斗结束时的胜者判定")
    void testDetermineWinner() {
        Battle battle = battleService.createBattle("1v1", 2);
        player2.setHealth(0);
        
        GameUnit winner = battleService.determineWinner(battle);
        assertThat(winner.getUnitId()).isEqualTo(player1.getUnitId());
    }
}
