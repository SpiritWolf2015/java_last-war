package com.gzc.just.play.last.war.centralserver.leaderboard;

/**
 * 排行榜类型枚举
 * 
 * @author AI编程助手
 * @version 1.0
 */
public enum LeaderboardType {
    
    /**
     * 积分排行榜
     */
    SCORE_RANKING("积分排行"),
    
    /**
     * 胜场排行榜
     */
    WINS_RANKING("胜场排行"),
    
    /**
     * 击杀排行榜
     */
    KILLS_RANKING("击杀排行"),
    
    /**
     * 胜率排行榜
     */
    WIN_RATE_RANKING("胜率排行"),
    
    /**
     * 等级排行榜
     */
    LEVEL_RANKING("等级排行"),
    
    /**
     * 总战力排行榜
     */
    POWER_RANKING("总战力排行"),
    
    /**
     * 周排行榜（积分）
     */
    WEEKLY_SCORE_RANKING("周积分排行"),
    
    /**
     * 月排行榜（积分）
     */
    MONTHLY_SCORE_RANKING("月积分排行");
    
    private final String displayName;
    
    LeaderboardType(String displayName) {
        this.displayName = displayName;
    }
    
    /**
     * 获取显示名称
     * 
     * @return 显示名称
     */
    public String getDisplayName() {
        return displayName;
    }
}
