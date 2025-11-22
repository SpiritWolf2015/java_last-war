package com.gzc.just.play.last.war.testclient.robot;

/**
 * 机器人请求状态枚举
 * 对应C++: RobotAskState
 */
public enum RobotAskState {
    /**
     * 初始状态
     */
    ASK_NONE,
    
    /**
     * 补充用户信息
     */
    ASK_COMPLETE_USER_INFO,
    
    /**
     * 补充用户信息失败
     */
    ASK_COMPLETE_USER_INFO_FAILED,
    
    /**
     * 补充用户信息成功
     */
    ASK_COMPLETE_USER_INFO_OK,
    
    /**
     * 请求重进房间
     */
    ASK_RE_ENTER_ROOM,
    
    /**
     * 重进房间失败
     */
    ASK_RE_ENTER_ROOM_FAILED,
    
    /**
     * 请求匹配队伍列表
     */
    ASK_MATCH_TEAM_LIST,
    
    /**
     * 匹配队伍失败
     */
    ASK_MATCH_TEAM_LIST_FAILED,
    
    /**
     * 创建匹配队伍
     */
    ASK_CREATE_MATCH_TEAM,
    
    /**
     * 创建匹配队伍失败
     */
    ASK_CREATE_MATCH_TEAM_FAILED,
    
    /**
     * 开始匹配
     */
    ASK_START_MATCH,
    
    /**
     * 开始匹配失败
     */
    ASK_START_MATCH_FAILED,
    
    /**
     * 请求房间列表
     */
    ASK_ROOM_LIST,
    
    /**
     * 请求房间列表失败
     */
    ASK_ROOM_LIST_FAILED,
    
    /**
     * 创建房间
     */
    ASK_CREATE_ROOM,
    
    /**
     * 加入房间
     */
    ASK_ADD_ROOM,
    
    /**
     * 离开房间
     */
    ASK_LEAVE_ROOM,
    
    /**
     * 准备房间
     */
    ASK_READY_ROOM,
    
    /**
     * 取消准备
     */
    ASK_CANCEL_READY_ROOM,
    
    /**
     * 开始房间
     */
    ASK_START_ROOM,
    
    /**
     * 开始房间失败
     */
    ASK_START_ROOM_FAILED,
    
    /**
     * 切换房间位置
     */
    ASK_CHANGE_ROOM_SEAT,
    
    /**
     * 进入战斗
     */
    ASK_ENTER_BATTLE,
    
    /**
     * 进入战斗失败
     */
    ASK_ENTER_BATTLE_FAILED,
    
    /**
     * 请求GM命令
     */
    ASK_GM_CMD,
    
    /**
     * 尝试选择英雄
     */
    ASK_TRY_SELECT_HERO,
    
    /**
     * 尝试选择英雄失败
     */
    ASK_TRY_SELECT_HERO_FAILED,
    
    /**
     * 尝试选择英雄成功
     */
    ASK_TRY_SELECT_HERO_OK,
    
    /**
     * 选择英雄
     */
    ASK_SELECT_HERO,
    
    /**
     * 选择英雄失败
     */
    ASK_SELECT_HERO_FAILED,
    
    /**
     * 选择英雄成功
     */
    ASK_SELECT_HERO_OK,
    
    /**
     * 加载地图完成
     */
    ASK_LOAD_MAP_COMPLETE,
    
    /**
     * 请求结束
     */
    ASK_END
}
