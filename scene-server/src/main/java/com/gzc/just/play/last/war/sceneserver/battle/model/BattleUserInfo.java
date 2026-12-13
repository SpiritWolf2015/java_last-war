package com.gzc.just.play.last.war.sceneserver.battle.model;

import lombok.Getter;
import lombok.Setter;

import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattlePojo;

/**
 * 战斗中用户信息（纯数据载体）：只保留字段与访问器，战绩统计由 battle/system 的 service 承接。
 *
 * <p>非标准命名的布尔访问器与带 null 兜底的 setter 见 {@code BattleUserInfoService}。
 */
@Getter
@Setter
public class BattleUserInfo implements InBattlePojo {

    private Long battleId;

    private long userId;

    private long heroId;

    private String userName;

    private String nickname;

    private Integer teamId;

    private int characterId;

    private Integer characterTypeId;

    private int kills;

    private int deaths;

    private int assists;

    private int destroyBuildingCount;

    private int lastHitCount;

    private boolean isAlive;

    private boolean isOffline;

    private boolean isReconnected;

    private boolean isObserver;

    private boolean isGM;

    private boolean isAI;

    private boolean heroChoosed;

    /** CreateBattle 下发的可选英雄（C++ canuseherolist，字段 11） */
    private final java.util.List<Integer> canUseHeroList = new java.util.ArrayList<>();

    private boolean loadComplete;

    /** 选符文页（对齐 GCToSS.SelectRunePage.pageindex）。null 表示尚未选择。 */
    private Integer runePage;

    private int currentHealth;

    private int maxHealth;

    /** 位置/座位 */
    private int position;

    /** 运行时战斗属性（用于简化胜负判定/同步） */
    private Integer attack;

    private Integer defense;

    private Integer speed;

    private long joinTime;

    private Long offlineTime;

    public BattleUserInfo() {
    }

    public BattleUserInfo(long userId, long heroId, String userName) {
        this.userId = userId;
        this.heroId = heroId;
        this.userName = userName;
        this.nickname = userName;

        this.kills = 0;
        this.deaths = 0;
        this.assists = 0;
        this.destroyBuildingCount = 0;
        this.lastHitCount = 0;

        this.isAlive = true;
        this.isOffline = false;
        this.isReconnected = false;
        this.isObserver = false;
        this.isGM = false;
        this.isAI = false;

        this.heroChoosed = false;
        this.loadComplete = false;

        this.currentHealth = 100;
        this.maxHealth = 100;
        this.position = 0;

        this.joinTime = System.currentTimeMillis();
    }
}
