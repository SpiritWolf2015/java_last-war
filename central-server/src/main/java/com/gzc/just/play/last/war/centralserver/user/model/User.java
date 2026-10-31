package com.gzc.just.play.last.war.centralserver.user.model;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.ToString;

import com.gzc.just.play.last.war.centralserver.user.UserBattleInfo;

/**
 * 用户实体类
 * 替代C++的CSUser
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "players")
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "player_id")
    private Long userId;

    @Column(nullable = false, unique = true, length = 50)
    private String username;

    @Column(nullable = false, length = 255)
    private String passwordHash;

    @Column(nullable = false, length = 64)
    private String salt = "default_salt";

    @Column(length = 50)
    private String nickname;

    @Column(name = "head_id")
    private Integer headId = 1;

    @Column(name = "gender")
    private Integer gender = 1;

    @Column(nullable = false)
    private Integer level = 1;

    @Column(name = "experience", nullable = false)
    private Long exp = 0L;


    @Column(nullable = false)
    private Long gold = 0L;

    @Column(nullable = false)
    private Long gems = 0L;

    @Column(nullable = false)
    private Integer power = 100;  // 体力值

    @Column(nullable = false)
    private Long maxPower = 100L;  // 最大体力值

    @Column(name = "last_power_recover_time")
    private LocalDateTime lastPowerRecoverTime;

    @Column(name = "guild_id")
    private Long guildId;  // 所属公会ID

    @Column(name = "main_character_id")
    private Long mainCharacterId;  // 主角色ID

    @Column(name = "battle_power")
    private Integer battlePower = 0;  // 战斗力

    @Column(name = "win_count")
    private Integer winCount = 0;  // 胜场数

    @Column(name = "lose_count")
    private Integer loseCount = 0;  // 负场数

    @Column(name = "total_battle_count")
    private Integer totalBattleCount = 0;

    @Column(name = "total_kills")
    private Integer totalKills = 0;

    @Column(name = "total_deaths")
    private Integer totalDeaths = 0;

    @Column(name = "total_assists")
    private Integer totalAssists = 0;

    @Column(name = "total_destroy_buildings")
    private Integer totalDestroyBuildings = 0;

    @Column(name = "total_last_hits")
    private Integer totalLastHits = 0;

    @Column(name = "total_diamond_used")
    private Long totalDiamondUsed = 0L;

    @Column(name = "total_gold_used")
    private Long totalGoldUsed = 0L;

    @Column(name = "rank_score")
    private Integer rankScore = 0;  // 排名分数


    @Column(name = "rank_tier")
    private Integer rankTier = 0;  // 排名段位

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private UserStatus status = UserStatus.OFFLINE;  // 用户状态

    @Column(name = "last_login_time")
    private LocalDateTime lastLoginTime;

    @Column(name = "last_logout_time")
    private LocalDateTime lastLogoutTime;

    @Column(name = "create_time", nullable = false, updatable = false)
    private LocalDateTime createTime = LocalDateTime.now();

    @Column(name = "update_time")
    private LocalDateTime updateTime = LocalDateTime.now();

    @Column(name = "is_vip")
    private Boolean isVip = false;

    @Column(name = "vip_level")
    private Integer vipLevel = 0;

    @Column(name = "vip_expire_time")
    private LocalDateTime vipExpireTime;

    @Column(length = 500)
    private String remarks;

    @Column(name = "is_online")
    private Boolean isOnline = false;  // 是否在线

    @Transient
    private Long serverId;  // 所在服务器ID（非持久化字段）

    /**
     * 战斗状态（移植 C++ `CCSUser::m_sUserBattleInfoEx`）。
     *
     * 运行时状态，不持久化：重连 / 重启后本应回到 Free，落库反而会留下脏状态。
     */
    @Transient
    @EqualsAndHashCode.Exclude
    @ToString.Exclude
    private UserBattleInfo battleInfo = new UserBattleInfo();


    /**
     * 用户状态枚举
     */
    public enum UserStatus {
        OFFLINE,      // 离线
        ONLINE,       // 在线
        IN_BATTLE,    // 战斗中
        IN_MATCH,     // 匹配中
        BUSY          // 忙碌
    }

    /**
     * 更新用户级别和经验
     */
    public void addExp(long expGain) {
        this.exp += expGain;
        // 升级逻辑可以在Service中处理
    }

    /**
     * 增加金币
     */
    public void addGold(long amount) {
        this.gold += amount;
    }

    /**
     * 增加钻石
     */
    public void addGems(long amount) {
        this.gems += amount;
    }

    /**
     * 恢复体力值
     */
    public void recoverPower(int amount) {
        this.power = Math.min((int) (this.power + amount), this.maxPower.intValue());
        this.lastPowerRecoverTime = LocalDateTime.now();
    }

    /**
     * 消耗体力值
     */
    public boolean consumePower(int amount) {
        if (this.power >= amount) {
            this.power -= amount;
            return true;
        }
        return false;
    }

    /**
     * 获取胜率
     */
    public double getWinRate() {
        int totalBattles = winCount + loseCount;
        if (totalBattles == 0) {
            return 0.0;
        }
        return (double) winCount / totalBattles * 100;
    }

    /**
     * 预更新处理
     */
    @PreUpdate
    public void preUpdate() {
        this.updateTime = LocalDateTime.now();
    }

    /**
     * 预持久化处理
     */
    @PrePersist
    public void prePersist() {
        this.createTime = LocalDateTime.now();
        this.updateTime = LocalDateTime.now();
    }
}
