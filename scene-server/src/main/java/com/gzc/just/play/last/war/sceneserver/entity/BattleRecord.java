package com.gzc.just.play.last.war.sceneserver.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/**
 * 战斗记录实体类
 */
@Entity
@Table(name = "battle_records")
public class BattleRecord {
    
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    
    @Column(name = "player_id", nullable = false)
    private Long playerId;
    
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "player_id", referencedColumnName = "player_id", insertable = false, updatable = false)
    private Player player;
    
    @Column(name = "battle_id", nullable = false)
    private Long battleId;
    
    @Column(name = "battle_type", nullable = false)
    private Integer battleType;
    
    @Column(name = "result_type", nullable = false)
    private Integer resultType; // 1-胜利, 2-失败, 3-平局
    
    @Column(name = "duration_seconds")
    private Integer durationSeconds;
    
    @Column(name = "kills")
    private Integer kills = 0;
    
    @Column(name = "deaths")
    private Integer deaths = 0;
    
    @Column(name = "assists")
    private Integer assists = 0;
    
    @Column(name = "damage_dealt")
    private Integer damageDealt = 0;
    
    @Column(name = "damage_taken")
    private Integer damageTaken = 0;
    
    @Column(name = "score")
    private Integer score = 0;
    
    @Column(name = "experience_gained")
    private Integer experienceGained = 0;
    
    @Column(name = "money_gained")
    private Integer moneyGained = 0;
    
    @Column(name = "battle_time", nullable = false)
    private LocalDateTime battleTime;
    
    @Column(name = "created_at")
    private LocalDateTime createdAt;
    
    @Column(name = "updated_at")
    private LocalDateTime updatedAt;
    
    // 构造函数
    public BattleRecord() {
        this.createdAt = LocalDateTime.now();
        this.updatedAt = LocalDateTime.now();
    }
    
    public BattleRecord(Long playerId, Long battleId, Integer battleType, Integer resultType) {
        this();
        this.playerId = playerId;
        this.battleId = battleId;
        this.battleType = battleType;
        this.resultType = resultType;
        this.battleTime = LocalDateTime.now();
    }
    
    // Getter和Setter方法
    public Long getId() {
        return id;
    }
    
    public void setId(Long id) {
        this.id = id;
    }
    
    public Long getPlayerId() {
        return playerId;
    }
    
    public void setPlayerId(Long playerId) {
        this.playerId = playerId;
    }
    
    public Player getPlayer() {
        return player;
    }
    
    public void setPlayer(Player player) {
        this.player = player;
    }
    
    public Long getBattleId() {
        return battleId;
    }
    
    public void setBattleId(Long battleId) {
        this.battleId = battleId;
    }
    
    public Integer getBattleType() {
        return battleType;
    }
    
    public void setBattleType(Integer battleType) {
        this.battleType = battleType;
    }
    
    public Integer getResultType() {
        return resultType;
    }
    
    public void setResultType(Integer resultType) {
        this.resultType = resultType;
    }
    
    public Integer getDurationSeconds() {
        return durationSeconds;
    }
    
    public void setDurationSeconds(Integer durationSeconds) {
        this.durationSeconds = durationSeconds;
    }
    
    public Integer getKills() {
        return kills;
    }
    
    public void setKills(Integer kills) {
        this.kills = kills;
    }
    
    public Integer getDeaths() {
        return deaths;
    }
    
    public void setDeaths(Integer deaths) {
        this.deaths = deaths;
    }
    
    public Integer getAssists() {
        return assists;
    }
    
    public void setAssists(Integer assists) {
        this.assists = assists;
    }
    
    public Integer getDamageDealt() {
        return damageDealt;
    }
    
    public void setDamageDealt(Integer damageDealt) {
        this.damageDealt = damageDealt;
    }
    
    public Integer getDamageTaken() {
        return damageTaken;
    }
    
    public void setDamageTaken(Integer damageTaken) {
        this.damageTaken = damageTaken;
    }
    
    public Integer getScore() {
        return score;
    }
    
    public void setScore(Integer score) {
        this.score = score;
    }
    
    public Integer getExperienceGained() {
        return experienceGained;
    }
    
    public void setExperienceGained(Integer experienceGained) {
        this.experienceGained = experienceGained;
    }
    
    public Integer getMoneyGained() {
        return moneyGained;
    }
    
    public void setMoneyGained(Integer moneyGained) {
        this.moneyGained = moneyGained;
    }
    
    public LocalDateTime getBattleTime() {
        return battleTime;
    }
    
    public void setBattleTime(LocalDateTime battleTime) {
        this.battleTime = battleTime;
    }
    
    public LocalDateTime getCreatedAt() {
        return createdAt;
    }
    
    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }
    
    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }
    
    public void setUpdatedAt(LocalDateTime updatedAt) {
        this.updatedAt = updatedAt;
    }
    
    @PreUpdate
    public void preUpdate() {
        this.updatedAt = LocalDateTime.now();
    }
    
    @Override
    public String toString() {
        return "BattleRecord{" +
                "id=" + id +
                ", playerId=" + playerId +
                ", battleId=" + battleId +
                ", battleType=" + battleType +
                ", resultType=" + resultType +
                ", durationSeconds=" + durationSeconds +
                ", kills=" + kills +
                ", deaths=" + deaths +
                ", assists=" + assists +
                ", damageDealt=" + damageDealt +
                ", damageTaken=" + damageTaken +
                ", score=" + score +
                ", experienceGained=" + experienceGained +
                ", moneyGained=" + moneyGained +
                ", battleTime=" + battleTime +
                '}';
    }
}