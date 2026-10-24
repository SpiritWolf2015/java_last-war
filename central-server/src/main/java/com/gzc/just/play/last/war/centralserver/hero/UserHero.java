package com.gzc.just.play.last.war.centralserver.hero;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 玩家拥有的英雄（对齐 C++ DB 表 gameuser_hero）。
 *
 * C++ SQL：select hero_id, hero_end_time, hero_buy_time from gameuser_hero where user_id=?
 * hero_end_time = -1 表示永久（PersistTimeAlways）。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "gameuser_hero",
        indexes = {@Index(name = "idx_gameuser_hero_user", columnList = "user_id")})
public class UserHero {

    /** 与 C++ 一致：永久英雄的结束时间标记 */
    public static final long PERSIST_TIME_ALWAYS = -1L;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "hero_id", nullable = false)
    private Integer heroId;

    /** 过期时间（秒）；-1 表示永久 */
    @Column(name = "hero_end_time")
    private Long heroEndTime = PERSIST_TIME_ALWAYS;

    /** 购买时间（秒） */
    @Column(name = "hero_buy_time")
    private Long heroBuyTime;
}
