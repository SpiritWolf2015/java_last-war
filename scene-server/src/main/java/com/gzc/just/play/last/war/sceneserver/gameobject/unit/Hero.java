package com.gzc.just.play.last.war.sceneserver.gameobject.unit;

import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.Setter;

import com.gzc.just.play.last.war.sceneserver.ai.HeroAiController;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattlePojo;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleContextView;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectType;

/**
 * 英雄类 - 玩家操控的单位
 *
 * 对应C++ SSHero
 * 继承自GameUnit，具有英雄特有的属性和方法
 *
 * @author AI Assistant
 * @version 1.0.0
 * @since 2025-11-22
 */
@Getter
@Setter
@EqualsAndHashCode(callSuper = false)
public class Hero extends GameUnit implements InBattlePojo {

    public static final int BASE_REBORN_TIMES = 3;

    public static final int FIRST_BUY_REBORN_COST = 1;

    public static final int SECOND_BUY_REBORN_COST = 5;

    public static final int THIRD_BUY_REBORN_COST = 9;

    public static final int VIP_FIRST_BUY_REBORN_COST = 3;

    /**
     * 英雄 AI 组件：对齐 C++ {@code CSSAI_Hero}，承载自动普攻与站立普攻运行态。
     *
     * <p>与 {@code AIController} 一致标为 transient：它只服务于战斗内运行态，不参与序列化。
     * <p>非 final：机器人英雄会在标记为 AI 时升级为 {@code HeroRobotAiController}
     * （对齐 C++ {@code CSSAI_HeroRobot : public CSSAI_Hero}）。
     */
    private transient HeroAiController heroAi = new HeroAiController(this);

    // 英雄属性
    private long userId;                // 用户ID

    private int heroTypeId;             // 英雄类型ID

    private String heroName;            // 英雄名称

    private String nickname;            // 玩家昵称

    // 等级和经验
    private int level;                  // 等级

    private long experience;            // 当前经验

    private long nextLevelExp;          // 下一级所需经验

    // 资源
    private int gold;                   // 金币

    private int gems;                   // 宝石/钻石余额

    private int goldSpent;              // 已消费的金币

    private int diamondUsed;            // 已消费的钻石（对齐 C++ DiamondUsed）

    private int vipLevel;               // VIP 等级（影响首购复活价格）

    private int heroRebornTimes;        // 剩余可购买复活次数

    private int buyRebornTimes;         // 已处于第几档购买（对齐 C++ m_un8BuyRebornTimes，默认 1）

    /** 复活时长（毫秒），对齐 C++ eEffectCate_ReliveTime / SFightProperty::n32ReliveSecond。 */
    private long reliveTimeMillis;

    /** 英雄出生点 X（对齐 C++ CSSHero::GetHeroBornPos，入场时写入）。 */
    private double bornX;

    /** 英雄出生点 Y（对齐 C++ CSSHero::GetHeroBornPos，入场时写入）。 */
    private double bornY;

    /** 英雄出生点 Z（对齐 C++ CSSHero::GetHeroBornPos，入场时写入）。 */
    private double bornZ;

    /** 英雄出生朝向角（对齐 C++ 入场时的 Orientation，入场时写入）。 */
    private double bornAngle;

    /** 出生点是否已写入，未写入时复活 SHALL NOT 复位到 (0,0)。 */
    private boolean bornPosInitialized;

    // 英雄状态
    private int killStreak;             // 连杀数

    private int maxKillStreak;          // 最多连杀数

    private int assistCount;            // 助攻数

    private long killNPC;               // 击杀NPC计数（对齐 C++ m_n64KillNPC）

    // 选择状态
    private boolean heroChoosed;        // 是否已选择英雄

    private boolean loadComplete;       // 是否加载完成

    private boolean offline;            // 是否离线

    // 队伍和位置
    private int teamId;                 // 队伍ID (1 or 2)

    private int battlePosition;         // 战斗位置（1-5）

    // 战斗能力值
    private double battlePower;         // 战斗力

    // ==================== 机器人 AI 扩展运行时（P1：BuyItem/Absorb/PrepareSkill） ====================

    public static final int FURY_STATE_NULL = 0;

    public static final int FURY_STATE_FULL = 1;

    public static final int FURY_STATE_RUN = 2;

    public static final long FURY_RUN_DURATION_MS = 18_000L;

    /**
     * Fury 运行时：
     * - 迁移中间态下，未显式初始化前仍允许沿用 mana 近似值，避免既有最小闭环全部失效；
     * - 一旦进入 battle reset / 显式设置 FuryValue，就切换为独立 Fury runtime。
     */
    private boolean furyRuntimeInitialized;

    private int furyValue;

    private int furyState;

    private long furyRunStartTimeMillis;

    /** 对齐 C++ GetAbsorbMonsterID(i)：吸附槽位（0/1）里当前怪物类型（0 表示空）。 */
    private int absorbMonsterTypeId1;

    private int absorbMonsterTypeId2;

    /** 对齐 C++ AbsorbRuntimeInfo::pSkill：吸附槽位对应的技能ID（0 表示无）。 */
    private int absorbSkillId1;

    private int absorbSkillId2;

    /** 对齐 C++ SGoodsRunTimeData：物品运行态默认空闲。 */
    public static final int GOODS_STATE_FREE = 0;

    public static final int GOODS_SPECIFICA_FLAG_INVALID_BUT_NOT_DESTORY = -2;

    public static final int GOODS_SPECIFICA_FLAG_INFINITE_USE = -1;

    public static final int GOODS_SPECIFICA_FLAG_NO_SPECIFICAL = 0;

    public static final int GOODS_SPECIFICA_FLAG_PENDING = 1;

    /** 对齐 C++ SGoodsRunTimeData：物品槽位（pos->goodsTypeId + skillId + count + specialFlag + 最小展示运行态）。 */
    private final int[] goodsTypeIds = new int[16];

    private final int[] goodsSkillIds = new int[16];

    private final int[] goodsCounts = new int[16];

    private final int[] goodsSpecialFlags = new int[16];

    private final boolean[] goodsComposedFlags = new boolean[16];

    private final int[] goodsStates = new int[16];

    private final long[] goodsStateBeginTimeMillis = new long[16];

    /** 物品被动运行态：passiveSkillId -> uniqueId。用于对齐 C++ `ln32PassSkillUniqueID[]` 的最小卸载语义。 */
    private final java.util.Map<Integer, Long> goodsPassiveUniqueIds = new java.util.HashMap<>();

    /**
     * 构造函数
     */
    public Hero(long objectId, long userId, int heroTypeId, String heroName, String nickname,
        GameObjectCamp camp, int maxHealth, int maxMana) {
        this(objectId, userId, heroTypeId, heroName, nickname, camp, maxHealth, maxMana, null);
    }

    public Hero(long objectId, long userId, int heroTypeId, String heroName, String nickname,
        GameObjectCamp camp, int maxHealth, int maxMana, BattleContextView battleSession) {
        // speed 对齐 C++ HeroCfg.xml 的 n32BaseMoveSpeed=720（世界单位/秒）；
        // 早先是占位值 5，会让 moveSpeed=min(speed, 5) 恒为 5，英雄等于走不动。
        super(objectId, GameObjectType.HERO, camp, maxHealth, maxMana, 50, 10, 720, battleSession);

        this.userId = userId;
        this.heroTypeId = heroTypeId;
        this.heroName = heroName;
        this.nickname = nickname;

        this.level = 1;
        this.experience = 0;
        this.nextLevelExp = 1000;

        this.gold = 0;
        this.gems = 0;
        this.goldSpent = 0;
        this.diamondUsed = 0;
        this.vipLevel = 0;
        this.heroRebornTimes = BASE_REBORN_TIMES;
        this.buyRebornTimes = 1;

        this.killStreak = 0;
        this.maxKillStreak = 0;
        this.assistCount = 0;

        this.heroChoosed = false;
        this.loadComplete = false;
        this.offline = false;

        this.teamId = 0;
        this.battlePosition = 0;

        this.battlePower = 100;
    }
}
