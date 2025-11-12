package com.gzc.just.play.last.war.constants;

/**
 * 游戏常量定义
 */
public class GameConstants {
    // 战斗相关常量
    public static final int SELECT_HERO_TIME = 60000; // 选英雄时间(毫秒)
    public static final int SELECT_RUNE_TIME = 10000; // 选符文时间(毫秒)
    public static final int LOAD_TIME = 10000; // 加载时间(毫秒)
    
    // 战斗相关常量
    public static final int MAX_USERS_IN_BATTLE = 10; // 战斗中最大用户数
    public static final int MAX_HERO_REBORN_TIMES = 3; // 英雄最大复活次数
    public static final int INITIAL_GOLD = 500; // 初始金币
    public static final int MAX_GOODS_COUNT = 6; // 最大装备数量
    public static final int MAX_BUFFS = 32; // 最大Buff数量
    
    // 战斗循环相关
    public static final int BATTLE_TPS = 20; // 战斗每秒更新次数
    public static final int BATTLE_TICK_INTERVAL = 1000 / BATTLE_TPS; // 战斗更新间隔(毫秒)
    
    // 私有构造函数，防止实例化
    private GameConstants() {}
}