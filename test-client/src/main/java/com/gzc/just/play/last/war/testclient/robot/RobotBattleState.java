package com.gzc.just.play.last.war.testclient.robot;

/**
 * 机器人战斗状态枚举
 * 对应C++: RobotBattleState
 */
public enum RobotBattleState {
    /**
     * 初始状态 - 可以选择匹配、房间、新手引导等
     */
    NONE,
    
    /**
     * 在房间中作为房主
     */
    IN_ROOM_AS_MASTER,
    
    /**
     * 在房间中作为房主，等待进入战场
     */
    IN_ROOM_AS_MASTER_START,
    
    /**
     * 在房间中作为玩家
     */
    IN_ROOM_AS_PLAYER,
    
    /**
     * 在房间中已准备好
     */
    IN_ROOM_AS_PLAYER_READY,
    
    /**
     * 在队伍中作为队长
     */
    IN_TEAM_AS_MASTER,
    
    /**
     * 在队伍中匹配战斗
     */
    IN_TEAM_AS_MASTER_MATCH,
    
    /**
     * 在队伍中作为队员
     */
    IN_TEAM_AS_PLAYER,
    
    /**
     * 在队伍中匹配战斗(作为队员)
     */
    IN_TEAM_AS_PLAYER_MATCH,
    
    /**
     * 现在正在战斗
     */
    IN_BATTLE_NOW
}
