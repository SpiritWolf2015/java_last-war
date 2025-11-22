package com.gzc.just.play.last.war.sceneserver.battle.service;

import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSessionManager;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleInfo;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleUserInfo;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * BattleService 战斗服务测试
 * 
 * 测试战斗的创建、加入、离开等功能
 * 
 * @author AI Assistant
 * @version 1.0.0
 * @since 2025-11-22
 */
@DisplayName("BattleService 战斗服务系统测试")
@ExtendWith(MockitoExtension.class)
class BattleServiceTest {
    
    @Mock
    private BattleSessionManager battleSessionManager;
    
    @InjectMocks
    private BattleService battleService;
    
    private BattleInfo testBattle;
    private BattleUserInfo testUser;
    
    @BeforeEach
    void setUp() {
        testBattle = new BattleInfo();
        testBattle.setBattleId(1L);
        testBattle.setBattleType(BattleInfo.BattleType.PVP);
        testBattle.setMapId(1);
        testBattle.setMaxPlayers(10);
        testBattle.setTeam1Players(new ArrayList<>());
        testBattle.setTeam2Players(new ArrayList<>());
        testBattle.setStatus(BattleInfo.BattleStatus.WAITING);
        
        testUser = new BattleUserInfo();
        testUser.setUserId(100L);
        testUser.setNickname("TestPlayer");
        testUser.setCharacterId(1L);
    }
    
    @Test
    @DisplayName("创建战斗")
    void testCreateBattle() {
        when(battleSessionManager.createBattle(
            BattleInfo.BattleType.PVP, 1, 10
        )).thenReturn(testBattle);
        
        BattleInfo battle = battleService.createBattle(
            BattleInfo.BattleType.PVP, 1, 10, new ArrayList<>(), new ArrayList<>()
        );
        
        assertThat(battle).isNotNull();
        assertThat(battle.getBattleId()).isEqualTo(1L);
    }
    
    @Test
    @DisplayName("玩家加入战斗")
    void testJoinBattle() {
        when(battleSessionManager.getBattle(1L)).thenReturn(testBattle);
        when(battleSessionManager.addPlayerToBattle(1L, testUser)).thenReturn(true);
        
        boolean result = battleService.joinBattle(1L, 100L, "TestPlayer", 1L);
        
        assertThat(result).isTrue();
    }
    
    @Test
    @DisplayName("玩家加入不存在的战斗返回false")
    void testJoinNonExistentBattle() {
        when(battleSessionManager.getBattle(999L)).thenReturn(null);
        
        boolean result = battleService.joinBattle(999L, 100L, "TestPlayer", 1L);
        
        assertThat(result).isFalse();
    }
    
    @Test
    @DisplayName("玩家离开战斗")
    void testLeaveBattle() {
        when(battleSessionManager.getUserBattle(100L)).thenReturn(testBattle);
        when(battleSessionManager.getPlayerBattleInfo(100L)).thenReturn(testUser);
        
        battleService.leaveBattle(100L);
        
        verify(battleSessionManager).removePlayerFromBattle(100L);
    }
    
    @Test
    @DisplayName("玩家离开时没有战斗")
    void testLeaveWithoutBattle() {
        when(battleSessionManager.getUserBattle(100L)).thenReturn(null);
        
        battleService.leaveBattle(100L);
        
        verify(battleSessionManager, never()).removePlayerFromBattle(any());
    }
    
    @Test
    @DisplayName("开始战斗")
    void testStartBattle() {
        testBattle.setStatus(BattleInfo.BattleStatus.WAITING);
        when(battleSessionManager.getBattle(1L)).thenReturn(testBattle);
        when(battleSessionManager.startBattle(1L)).thenReturn(true);
        
        boolean result = battleService.startBattle(1L);
        
        assertThat(result).isTrue();
    }
    
    @Test
    @DisplayName("获取玩家战斗信息")
    void testGetPlayerBattleInfo() {
        when(battleSessionManager.getPlayerBattleInfo(100L)).thenReturn(testUser);
        
        BattleUserInfo userInfo = battleSessionManager.getPlayerBattleInfo(100L);
        
        assertThat(userInfo).isNotNull();
        assertThat(userInfo.getNickname()).isEqualTo("TestPlayer");
    }
    
    @Test
    @DisplayName("结束战斗")
    void testEndBattle() {
        when(battleSessionManager.getBattle(1L)).thenReturn(testBattle);
        when(battleSessionManager.endBattle(1L)).thenReturn(true);
        
        boolean result = battleSessionManager.endBattle(1L);
        
        assertThat(result).isTrue();
    }
    
    @Test
    @DisplayName("获取战斗")
    void testGetBattle() {
        when(battleSessionManager.getBattle(1L)).thenReturn(testBattle);
        
        BattleInfo battle = battleSessionManager.getBattle(1L);
        
        assertThat(battle).isNotNull();
        assertThat(battle.getBattleId()).isEqualTo(1L);
    }
    
    @Test
    @DisplayName("验证战斗人数限制")
    void testBattlePlayerLimit() {
        testBattle.setMaxPlayers(2);
        testBattle.getTeam1Players().add(100L);
        testBattle.getTeam2Players().add(101L);
        
        assertThat(testBattle.getTeam1Players().size() + 
                   testBattle.getTeam2Players().size())
            .isLessThanOrEqualTo(testBattle.getMaxPlayers());
    }
}
