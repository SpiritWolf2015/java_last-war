package com.gzc.just.play.last.war.sceneserver.battle.model;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

/**
 * 战斗用户信息（对应C++的SBattleUserInfo）
 * 存储单个玩家在战斗中的相关信息
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class BattleUserInfo implements Serializable {
    private static final long serialVersionUID = 1L;

    // ==================== 用户基本信息 ====================
    /** 玩家用户ID */
    private Long userId;
    
    /** 玩家昵称 */
    private String nickname;
    
    /** 玩家选择的角色ID */
    private Long characterId;
    
    /** 角色类型ID */
    private Integer characterTypeId;
    
    // ==================== 战斗状态 ====================
    /** 是否已选择角色 */
    private Boolean heroChoosed;
    
    /** 角色已加载 */
    private Boolean loadComplete;
    
    /** 是否重新连接 */
    private Boolean reconnected;
    
    /** 是否掉线 */
    private Boolean offline;
    
    // ==================== 队伍信息 ====================
    /** 队伍ID (1或2) */
    private Integer teamId;
    
    /** 队伍内位置 */
    private Integer position;
    
    // ==================== 角色信息 ====================
    /** 当前生命值 */
    private Integer currentHealth;
    
    /** 最大生命值 */
    private Integer maxHealth;
    
    /** 攻击力 */
    private Integer attack;
    
    /** 防御力 */
    private Integer defense;
    
    /** 速度 */
    private Integer speed;
    
    /** 技能ID列表 */
    private String skillIds;
    
    // ==================== 战斗结果 ====================
    /** 杀敌数 */
    private Integer killCount;
    
    /** 死亡次数 */
    private Integer deathCount;
    
    /** 获得的金币 */
    private Integer goldGain;
    
    /** 获得的经验 */
    private Integer expGain;
    
    /** 连杀数 */
    private Integer killStreak;
    
    /** 最大连杀 */
    private Integer maxKillStreak;
    
    // ==================== 其他信息 ====================
    /** 是否为AI */
    private Boolean isAI;
    
    /** 是否为GM用户 */
    private Boolean isGM;
    
    /** 是否为观战者 */
    private Boolean isObserver;
    
    /** 离线时间 */
    private Long offlineTime;
    
    /**
     * 增加杀敌数
     */
    public void addKill() {
        this.killCount = (this.killCount == null ? 0 : this.killCount) + 1;
        updateKillStreak();
    }
    
    /**
     * 增加死亡次数
     */
    public void addDeath() {
        this.deathCount = (this.deathCount == null ? 0 : this.deathCount) + 1;
        this.killStreak = 0;
    }
    
    /**
     * 更新连杀数
     */
    private void updateKillStreak() {
        if (this.killStreak == null) {
            this.killStreak = 0;
        }
        this.killStreak++;
        
        if (this.maxKillStreak == null || this.killStreak > this.maxKillStreak) {
            this.maxKillStreak = this.killStreak;
        }
    }
    
    /**
     * 检查是否活着
     */
    public boolean isAlive() {
        return currentHealth != null && currentHealth > 0;
    }
    
    /**
     * 恢复生命值
     */
    public void recoverHealth(int amount) {
        if (this.currentHealth == null) {
            this.currentHealth = 0;
        }
        this.currentHealth = Math.min(this.currentHealth + amount, this.maxHealth);
    }
    
    /**
     * 受伤
     */
    public void takeDamage(int damage) {
        if (this.currentHealth == null) {
            this.currentHealth = this.maxHealth;
        }
        this.currentHealth = Math.max(0, this.currentHealth - damage);
    }
}
