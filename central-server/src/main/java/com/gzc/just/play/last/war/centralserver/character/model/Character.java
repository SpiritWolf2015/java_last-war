package com.gzc.just.play.last.war.centralserver.character.model;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 角色实体类
 * 替代C++的SSCharacter
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "characters")
public class Character {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long characterId;

    @Column(nullable = false)
    private Long userId;  // 所属用户ID

    @Column(nullable = false, length = 50)
    private String characterName;

    @Column(nullable = false)
    private Integer characterClass;  // 职业

    @Column(nullable = false)
    private Integer level = 1;

    @Column(nullable = false)
    private Long exp = 0L;

    @Column(nullable = false)
    private Integer attack = 10;  // 攻击力

    @Column(nullable = false)
    private Integer defense = 10;  // 防御力

    @Column(nullable = false)
    private Integer health = 100;  // 生命值

    @Column(nullable = false)
    private Integer maxHealth = 100;  // 最大生命值

    @Column(nullable = false)
    private Integer speed = 10;  // 速度

    @Column(nullable = false)
    private Integer intelligence = 10;  // 智力

    @Column(nullable = false)
    private Integer stamina = 100;  // 耐久力

    @Column(nullable = false)
    private Integer battlePower = 100;  // 战斗力

    @Column(name = "equip_ids", length = 500)
    private String equipIds;  // 装备ID列表（JSON格式）

    @Column(name = "skill_ids", length = 500)
    private String skillIds;  // 技能ID列表（JSON格式）

    @Column(name = "create_time", nullable = false, updatable = false)
    private LocalDateTime createTime = LocalDateTime.now();

    @Column(name = "update_time")
    private LocalDateTime updateTime = LocalDateTime.now();

    @Column(name = "is_main")
    private Boolean isMain = false;  // 是否为主角色

    /**
     * 增加经验
     */
    public void addExp(long expAmount) {
        this.exp += expAmount;
    }

    /**
     * 增加属性
     */
    public void addStat(String statType, int amount) {
        switch (statType.toLowerCase()) {
            case "attack":
                this.attack += amount;
                break;
            case "defense":
                this.defense += amount;
                break;
            case "health":
                this.health = Math.min(this.health + amount, this.maxHealth);
                break;
            case "speed":
                this.speed += amount;
                break;
            case "intelligence":
                this.intelligence += amount;
                break;
            case "stamina":
                this.stamina = Math.min(this.stamina + amount, 100);
                break;
            default:
                break;
        }
        calculateBattlePower();
    }

    /**
     * 计算战斗力
     */
    public void calculateBattlePower() {
        this.battlePower = (attack + defense + maxHealth / 10 + speed + intelligence) / 5;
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
