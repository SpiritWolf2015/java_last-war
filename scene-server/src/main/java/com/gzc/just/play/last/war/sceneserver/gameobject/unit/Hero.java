package com.gzc.just.play.last.war.sceneserver.gameobject.unit;

import lombok.Data;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.sceneserver.ai.HeroAiController;
import com.gzc.just.play.last.war.sceneserver.ai.HeroRobotAiController;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleLifecycleAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleUnitContext;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleUnitSpaceLookup;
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
@Data
@lombok.EqualsAndHashCode(callSuper = false)
public class Hero extends GameUnit {

    private static final Logger LOGGER = LoggerFactory.getLogger(Hero.class);

    private static final long serialVersionUID = 1L;

    public static final int BASE_REBORN_TIMES = 3;

    public static final int FIRST_BUY_REBORN_COST = 1;

    public static final int SECOND_BUY_REBORN_COST = 5;

    public static final int THIRD_BUY_REBORN_COST = 9;

    public static final int VIP_FIRST_BUY_REBORN_COST = 3;

    /**
     * 英雄 AI 组件：对齐 C++ {@code CSSAI_Hero}，承载自动普攻与站立普攻运行态。
     *
     * <p>与 {@code AIController} 一致标为 transient：它只服务于战斗内运行态，不参与序列化。
     * <p>非 final：机器人英雄会在标记为 AI 时升级为 {@link HeroRobotAiController}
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
        GameObjectCamp camp, int maxHealth, int maxMana, BattleUnitContext battleSession) {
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

    /**
     * 初始化英雄
     */
    @Override
    public void initialize() {
        super.initialize();
        LOGGER.info("Initialized Hero: userId={}, heroId={}, heroName={}, nickname={}",
            userId, heroTypeId, heroName, nickname);
    }

    /**
     * 英雄类型 ID（对齐 C++ SHeroCfg::eOT / XML 的 szNOStr，形如 10021）。
     */
    public int getHeroTypeId() {
        return heroTypeId;
    }

    /**
    * 销毁英雄
    */
    @Override
    public void destroy() {
        LOGGER.info("Destroyed Hero: userId={}, heroId={}", userId, heroTypeId);
        super.destroy();
    }

    /**
     * 处理心跳（对齐 C++ CSSHero::OnHeartBeat()）
     * <p>英雄是玩家控制的，不需要 AI 逻辑
     */
    @Override
    public void onHeartBeat(long currentTime, long deltaTime) {
        if (!isAlive() || offline) {
            // 对齐 C++ CSSGameUnit::OnGameUnitHeartBeat（SSGameUnit.cpp:83-89）：死亡态也要走死亡分支，
            // 英雄「到期自动复活」就挂在 checkDeadState 上，直接 return 会让它永远没有入口。
            checkDeadState();
            return;
        }
        super.onHeartBeat(currentTime, deltaTime);
    }

    /**
     * 检查死亡状态
     */
    @Override
    protected void checkDeadState() {
        if (!isDead()) {
            if (getCurrentHealth() <= 0) {
                die();
            }
            return;
        }

        // 对齐 C++ CSSHero::CheckDeadState（SSHero.cpp:1846-1850）：死亡满 ReliveTime 后自动复活。
        if (!isReliving()) {
            BattleLifecycleAccess session = getSession();
            if (session != null) {
                session.beginReliving(this, getDeathTime() + reliveTimeMillis);
            }
            return;
        }
        if (System.currentTimeMillis() >= getReliveEndTimeMillis()) {
            BattleLifecycleAccess session = getSession();
            if (session != null) {
                session.rebornHero(getObjectId());
            }
        }
    }

    /**
     * 取复活时长（毫秒），对齐 C++ GetFPData(eEffectCate_ReliveTime)。
     *
     * @return 复活时长；未配置时为 0
     */
    public long getReliveTimeMillis() {
        return reliveTimeMillis;
    }

    /**
     * 设置复活时长（毫秒），由创建英雄的一处按单位配置写入。
     *
     * @param reliveTimeMillis 复活时长（毫秒）
     */
    public void setReliveTimeMillis(long reliveTimeMillis) {
        this.reliveTimeMillis = Math.max(0L, reliveTimeMillis);
    }

    /**
     * 写入英雄出生点与朝向，对齐 C++ CSSHero::GetHeroBornPos（入场时确定，复活时用它复位）。
     *
     * @param x     出生点 X
     * @param y     出生点 Y
     * @param z     出生点 Z
     * @param angle 出生朝向角
     */
    public void setBornPos(double x, double y, double z, double angle) {
        this.bornX = x;
        this.bornY = y;
        this.bornZ = z;
        this.bornAngle = angle;
        this.bornPosInitialized = true;
    }

    /**
     * 出生点是否已写入。
     *
     * @return 已写入返回 true
     */
    public boolean isBornPosInitialized() {
        return bornPosInitialized;
    }

    public double getBornX() {
        return bornX;
    }

    public double getBornY() {
        return bornY;
    }

    public double getBornZ() {
        return bornZ;
    }

    public double getBornAngle() {
        return bornAngle;
    }

    /**
     * 获得经验
     */
    public void gainExperience(long amount) {
        if (isDead() || offline) {
            return;
        }

        experience += amount;
        LOGGER.debug("Hero {} gained {} exp, current exp {}/{}",
            userId, amount, experience, nextLevelExp);

        // 检查升级
        while (experience >= nextLevelExp) {
            levelUp();
        }
    }

    /**
     * 升级
     */
    public void levelUp() {
        level++;
        experience -= nextLevelExp;
        nextLevelExp = (long) (nextLevelExp * 1.2); // 下一级需要更多经验

        // 提升属性
        setMaxHealth((int) (getMaxHealth() * 1.1));
        setMaxMana((int) (getMaxMana() * 1.1));
        setAttack(getAttack() * 1.05);
        setDefense(getDefense() * 1.05);

        LOGGER.info("Hero {} leveled up to {}", userId, level);
    }

    /**
     * 获得金币
     */
    public void gainGold(int amount) {
        if (isDead()) {
            return;
        }

        gold += amount;
        LOGGER.debug("Hero {} gained {} gold, current gold {}", userId, amount, gold);
    }

    /**
     * 消费金币
     */
    public boolean spendGold(int amount) {
        if (amount < 0) {
            return false;
        }

        if (gold < amount) {
            LOGGER.warn("Hero {} gold insufficient: need {}, current {}", userId, amount, gold);
            return false;
        }

        gold -= amount;
        goldSpent += amount;
        LOGGER.debug("Hero {} spent {} gold, remaining {}", userId, amount, gold);
        return true;
    }

    public int getAvailableGemsForReborn() {
        return Math.max(0, gems - diamondUsed);
    }

    public int getBuyRebornCost() {
        if (heroRebornTimes <= 0) {
            return 0;
        }
        return switch (buyRebornTimes) {
            case 1 -> vipLevel > 0 ? VIP_FIRST_BUY_REBORN_COST : FIRST_BUY_REBORN_COST;
            case 2 -> SECOND_BUY_REBORN_COST;
            case 3 -> THIRD_BUY_REBORN_COST;
            default -> 0;
        };
    }

    public boolean canBuyRebornWithCost(int cost) {
        return isDead()
            && heroRebornTimes > 0
            && cost > 0
            && getAvailableGemsForReborn() >= cost;
    }

    public void applyBuyRebornSuccess(int cost) {
        if (cost <= 0 || heroRebornTimes <= 0) {
            return;
        }
        diamondUsed += cost;
        heroRebornTimes = Math.max(0, heroRebornTimes - 1);
        buyRebornTimes++;
    }

    /**
     * 对齐 C++ `CSSHero::AddKillNPC()`：增加击杀NPC计数
     */
    public void addKillNPC() {
        killNPC++;
    }

    /**
     * 增加连杀
     */
    public void addKillStreak() {
        killStreak++;
        if (killStreak > maxKillStreak) {
            maxKillStreak = killStreak;
        }
        LOGGER.debug("Hero {} kill streak: {}", userId, killStreak);
    }

    /**
     * 重置连杀
     */
    public void resetKillStreak() {
        if (killStreak > 0) {
            LOGGER.debug("Hero {} kill streak reset, final streak: {}", userId, killStreak);
        }
        killStreak = 0;
    }

    // ==================== AI 扩展：工具方法 ====================

    public int getGoodsSlotSize() {
        return goodsTypeIds.length;
    }

    public boolean hasGoodsAt(int pos) {
        return pos >= 0 && pos < goodsTypeIds.length && goodsTypeIds[pos] > 0 && goodsCounts[pos] > 0;
    }

    public int getGoodsTypeIdAt(int pos) {
        if (pos < 0 || pos >= goodsTypeIds.length) {
            return 0;
        }
        return goodsTypeIds[pos];
    }

    public int getGoodsSkillIdAt(int pos) {
        if (pos < 0 || pos >= goodsSkillIds.length) {
            return 0;
        }
        return goodsSkillIds[pos];
    }

    public int getGoodsCountAt(int pos) {
        if (pos < 0 || pos >= goodsCounts.length) {
            return 0;
        }
        return goodsCounts[pos];
    }

    public int getGoodsNotifyCountAt(int pos) {
        if (pos < 0 || pos >= goodsCounts.length) {
            return 0;
        }
        if (goodsSpecialFlags[pos] == GOODS_SPECIFICA_FLAG_INFINITE_USE) {
            return GOODS_SPECIFICA_FLAG_INFINITE_USE;
        }
        return goodsCounts[pos];
    }

    public int getGoodsSpecialFlagAt(int pos) {
        if (pos < 0 || pos >= goodsSpecialFlags.length) {
            return GOODS_SPECIFICA_FLAG_NO_SPECIFICAL;
        }
        return goodsSpecialFlags[pos];
    }

    public boolean isGoodsInfiniteUseAt(int pos) {
        return getGoodsSpecialFlagAt(pos) == GOODS_SPECIFICA_FLAG_INFINITE_USE;
    }

    public boolean isGoodsInvalidButNotDestroyAt(int pos) {
        return getGoodsSpecialFlagAt(pos) == GOODS_SPECIFICA_FLAG_INVALID_BUT_NOT_DESTORY;
    }

    public boolean isGoodsComposedAt(int pos) {
        if (pos < 0 || pos >= goodsComposedFlags.length) {
            return false;
        }
        return goodsComposedFlags[pos] && hasGoodsAt(pos);
    }

    public int getGoodsStateAt(int pos) {
        if (pos < 0 || pos >= goodsStates.length) {
            return GOODS_STATE_FREE;
        }
        return goodsStates[pos];
    }

    public long getGoodsStateBeginTimeMillisAt(int pos) {
        if (pos < 0 || pos >= goodsStateBeginTimeMillis.length) {
            return 0L;
        }
        return goodsStateBeginTimeMillis[pos];
    }

    public void setGoodsSlot(int pos, int skillId, int count) {
        setGoodsSlot(pos, skillId, skillId, count, false, GOODS_SPECIFICA_FLAG_NO_SPECIFICAL);
    }

    public void setGoodsSlot(int pos, int skillId, int count, boolean ifComposed) {
        setGoodsSlot(pos, skillId, skillId, count, ifComposed, GOODS_SPECIFICA_FLAG_NO_SPECIFICAL);
    }

    public void setGoodsSlot(int pos, int skillId, int count, boolean ifComposed, int specialFlag) {
        setGoodsSlot(pos, skillId, skillId, count, ifComposed, specialFlag);
    }

    public void setGoodsSlot(int pos, int goodsTypeId, int skillId, int count) {
        setGoodsSlot(pos, goodsTypeId, skillId, count, false, GOODS_SPECIFICA_FLAG_NO_SPECIFICAL);
    }

    public void setGoodsSlot(int pos, int goodsTypeId, int skillId, int count, boolean ifComposed) {
        setGoodsSlot(pos, goodsTypeId, skillId, count, ifComposed, GOODS_SPECIFICA_FLAG_NO_SPECIFICAL);
    }

    public void setGoodsSlot(int pos, int goodsTypeId, int skillId, int count, boolean ifComposed, int specialFlag) {
        if (pos < 0 || pos >= goodsTypeIds.length) {
            return;
        }

        int normalizedGoodsTypeId = Math.max(0, goodsTypeId);
        int normalizedSkillId = Math.max(0, skillId);
        int normalizedSpecialFlag = normalizeGoodsSpecialFlag(specialFlag);
        int normalizedCount = normalizeGoodsCount(count, normalizedSpecialFlag);
        if (normalizedGoodsTypeId <= 0 || normalizedCount <= 0) {
            clearGoodsSlot(pos);
            return;
        }

        boolean keepRuntime = goodsTypeIds[pos] == normalizedGoodsTypeId
            && goodsSkillIds[pos] == normalizedSkillId
            && hasGoodsAt(pos);
        goodsTypeIds[pos] = normalizedGoodsTypeId;
        goodsSkillIds[pos] = normalizedSkillId;
        goodsCounts[pos] = normalizedCount;
        goodsSpecialFlags[pos] = normalizedSpecialFlag;
        if (!keepRuntime) {
            goodsStates[pos] = GOODS_STATE_FREE;
            goodsStateBeginTimeMillis[pos] = 0L;
        }
        goodsComposedFlags[pos] = ifComposed && hasGoodsAt(pos);
    }

    public void clearGoodsSlot(int pos) {
        if (pos < 0 || pos >= goodsTypeIds.length) {
            return;
        }
        goodsTypeIds[pos] = 0;
        goodsSkillIds[pos] = 0;
        goodsCounts[pos] = 0;
        goodsSpecialFlags[pos] = GOODS_SPECIFICA_FLAG_NO_SPECIFICAL;
        goodsComposedFlags[pos] = false;
        goodsStates[pos] = GOODS_STATE_FREE;
        goodsStateBeginTimeMillis[pos] = 0L;
    }

    public long getGoodsPassiveUniqueId(int passiveSkillId) {
        if (passiveSkillId <= 0) {
            return 0L;
        }
        return goodsPassiveUniqueIds.getOrDefault(passiveSkillId, 0L);
    }

    public void bindGoodsPassiveUniqueId(int passiveSkillId, long uniqueId) {
        if (passiveSkillId <= 0 || uniqueId <= 0) {
            return;
        }
        goodsPassiveUniqueIds.put(passiveSkillId, uniqueId);
    }

    public long unbindGoodsPassiveUniqueId(int passiveSkillId) {
        if (passiveSkillId <= 0) {
            return 0L;
        }
        Long removed = goodsPassiveUniqueIds.remove(passiveSkillId);
        return removed != null ? removed : 0L;
    }

    public java.util.Map<Integer, Long> snapshotGoodsPassiveUniqueIds() {
        return new java.util.HashMap<>(goodsPassiveUniqueIds);
    }

    public void setGoodsComposedAt(int pos, boolean ifComposed) {

        if (pos < 0 || pos >= goodsComposedFlags.length) {
            return;
        }
        goodsComposedFlags[pos] = ifComposed && hasGoodsAt(pos);
    }

    public void setGoodsStateAt(int pos, int state, long stateBeginTimeMillis) {
        if (pos < 0 || pos >= goodsStates.length) {
            return;
        }
        goodsStates[pos] = Math.max(0, state);
        goodsStateBeginTimeMillis[pos] = Math.max(0L, stateBeginTimeMillis);
    }

    public void resetGoodsStateAt(int pos) {
        setGoodsStateAt(pos, GOODS_STATE_FREE, 0L);
    }

    public void swapGoodsSlots(int fromPos, int toPos) {
        if (fromPos < 0 || fromPos >= goodsTypeIds.length || toPos < 0 || toPos >= goodsTypeIds.length
            || fromPos == toPos) {
            return;
        }

        int tmpTypeId = goodsTypeIds[fromPos];
        goodsTypeIds[fromPos] = goodsTypeIds[toPos];
        goodsTypeIds[toPos] = tmpTypeId;

        int tmpSkillId = goodsSkillIds[fromPos];
        goodsSkillIds[fromPos] = goodsSkillIds[toPos];
        goodsSkillIds[toPos] = tmpSkillId;

        int tmpCount = goodsCounts[fromPos];
        goodsCounts[fromPos] = goodsCounts[toPos];
        goodsCounts[toPos] = tmpCount;

        int tmpSpecialFlag = goodsSpecialFlags[fromPos];
        goodsSpecialFlags[fromPos] = goodsSpecialFlags[toPos];
        goodsSpecialFlags[toPos] = tmpSpecialFlag;

        boolean tmpComposed = goodsComposedFlags[fromPos];
        goodsComposedFlags[fromPos] = goodsComposedFlags[toPos];
        goodsComposedFlags[toPos] = tmpComposed;

        int tmpState = goodsStates[fromPos];
        goodsStates[fromPos] = goodsStates[toPos];
        goodsStates[toPos] = tmpState;

        long tmpBegin = goodsStateBeginTimeMillis[fromPos];
        goodsStateBeginTimeMillis[fromPos] = goodsStateBeginTimeMillis[toPos];
        goodsStateBeginTimeMillis[toPos] = tmpBegin;
    }

    private static int normalizeGoodsSpecialFlag(int specialFlag) {
        return switch (specialFlag) {
            case GOODS_SPECIFICA_FLAG_INVALID_BUT_NOT_DESTORY,
                GOODS_SPECIFICA_FLAG_INFINITE_USE,
                GOODS_SPECIFICA_FLAG_PENDING -> specialFlag;
            default -> GOODS_SPECIFICA_FLAG_NO_SPECIFICAL;
        };
    }

    private static int normalizeGoodsCount(int count, int specialFlag) {
        if (specialFlag == GOODS_SPECIFICA_FLAG_INFINITE_USE
            || specialFlag == GOODS_SPECIFICA_FLAG_INVALID_BUT_NOT_DESTORY) {
            return Math.max(1, count);
        }
        return Math.max(0, count);
    }

    public int getAbsorbMonsterTypeId(int slot) {
        return switch (slot) {
            case 0 -> absorbMonsterTypeId1;
            case 1 -> absorbMonsterTypeId2;
            default -> 0;
        };
    }

    public int getAbsorbSkillId(int slot) {
        return switch (slot) {
            case 0 -> absorbSkillId1;
            case 1 -> absorbSkillId2;
            default -> 0;
        };
    }

    public void setAbsorbSlot(int slot, int monsterTypeId, int skillId) {
        monsterTypeId = Math.max(0, monsterTypeId);
        skillId = Math.max(0, skillId);
        if (slot == 0) {
            absorbMonsterTypeId1 = monsterTypeId;
            absorbSkillId1 = skillId;
        } else if (slot == 1) {
            absorbMonsterTypeId2 = monsterTypeId;
            absorbSkillId2 = skillId;
        }
    }

    /**
     * Fury 当前值。
     * 迁移中间态下，在 battle 入场前仍允许沿用 mana 近似，避免既有最小闭环直接失效；
     * 一旦显式初始化 Fury runtime，则完全按独立 FuryValue 运行。
     */
    public int getCurrentFuryValue() {
        return furyRuntimeInitialized ? Math.max(0, furyValue) : Math.max(0, getCurrentMana());
    }

    public void setCurrentFuryValue(int furyValue) {
        furyRuntimeInitialized = true;
        int maxFuryValue = getMaxFuryValue();
        if (maxFuryValue > 0) {
            this.furyValue = Math.max(0, Math.min(maxFuryValue, furyValue));
        } else {
            this.furyValue = Math.max(0, furyValue);
        }
        if (!isFuryRunState()) {
            this.furyState = hasFullFuryValue() ? FURY_STATE_FULL : FURY_STATE_NULL;
        }
    }

    public int getMaxFuryValue() {
        return Math.max(0, getMaxMana());
    }

    public boolean hasFullFuryValue() {
        int maxFuryValue = getMaxFuryValue();
        int currentFuryValue = getCurrentFuryValue();
        return (maxFuryValue > 0) ? (currentFuryValue >= maxFuryValue) : (currentFuryValue > 0);
    }

    public int getFuryState() {
        if (isFuryRunState()) {
            return FURY_STATE_RUN;
        }
        return hasFullFuryValue() ? FURY_STATE_FULL : FURY_STATE_NULL;
    }

    public void setFuryState(int furyState) {
        furyRuntimeInitialized = true;
        int normalizedState = normalizeFuryState(furyState);
        this.furyState = normalizedState;
        if (normalizedState == FURY_STATE_RUN) {
            if (furyRunStartTimeMillis <= 0L) {
                furyRunStartTimeMillis = System.currentTimeMillis();
            }
            this.furyValue = 0;
            return;
        }

        furyRunStartTimeMillis = 0L;
        if (normalizedState == FURY_STATE_NULL) {
            this.furyValue = 0;
            return;
        }

        int maxFuryValue = getMaxFuryValue();
        this.furyValue = maxFuryValue > 0 ? maxFuryValue : Math.max(1, this.furyValue);
    }

    public boolean isFuryRunState() {
        return furyState == FURY_STATE_RUN;
    }

    public void setFuryRunState(boolean furyRunState) {
        if (furyRunState) {
            setFuryState(FURY_STATE_RUN);
            return;
        }

        furyRunStartTimeMillis = 0L;
        if (!furyRuntimeInitialized) {
            furyState = FURY_STATE_NULL;
            return;
        }
        furyState = hasFullFuryValue() ? FURY_STATE_FULL : FURY_STATE_NULL;
    }

    public void resetFuryOnEnterBattle() {
        furyRuntimeInitialized = true;
        furyValue = 0;
        furyState = FURY_STATE_NULL;
        furyRunStartTimeMillis = 0L;
        clearSkillSyncState();
    }

    /**
     * 对齐爆气入口：仅在“非怒气运行态 + Fury 满值”时进入怒气态，并清空 FuryValue。
     */
    public boolean tryEnterFuryRunState() {
        return tryEnterFuryRunState(System.currentTimeMillis());
    }

    public boolean tryEnterFuryRunState(long currentTime) {
        if (isDead() || isFuryRunState() || !hasFullFuryValue()) {
            return false;
        }
        furyRuntimeInitialized = true;
        furyState = FURY_STATE_RUN;
        furyValue = 0;
        furyRunStartTimeMillis = currentTime > 0L ? currentTime : System.currentTimeMillis();
        clearSkillSyncState();
        return true;
    }

    public boolean checkFuryRunTimeout(long currentTime) {
        if (!isFuryRunState()) {
            return false;
        }

        long now = currentTime > 0L ? currentTime : System.currentTimeMillis();
        if (furyRunStartTimeMillis <= 0L) {
            furyRunStartTimeMillis = now;
            return false;
        }
        if (now - furyRunStartTimeMillis < FURY_RUN_DURATION_MS) {
            return false;
        }

        furyRuntimeInitialized = true;
        furyValue = 0;
        furyState = FURY_STATE_NULL;
        furyRunStartTimeMillis = 0L;
        resetSelfSkillCooldowns();
        return true;
    }

    private void resetSelfSkillCooldowns() {
        BattleUnitSpaceLookup session =
            getSession();
        if (session == null) {
            return;
        }
        com.gzc.just.play.last.war.sceneserver.skill.SkillManager skillManager = session.getSkillManager(getObjectId());
        if (skillManager != null) {
            skillManager.resetAllCooldowns();
        }
    }

    private int normalizeFuryState(int furyState) {
        return switch (furyState) {
            case FURY_STATE_FULL -> FURY_STATE_FULL;
            case FURY_STATE_RUN -> FURY_STATE_RUN;
            default -> FURY_STATE_NULL;
        };
    }

    /**
     * 对齐 C++ `NotifyHeroInfo.fury=GetFuryState()`：直接回传 Null/Full/Run 三态。
     */
    public int getHeroInfoFuryFlag() {
        return getFuryState();
    }

    /**
     * 增加助攻
     */
    public void addAssist() {

        assistCount++;
        LOGGER.debug("Hero {} assist count: {}", userId, assistCount);
    }

    /**
     * 选择英雄
     */
    public void selectHero() {
        this.heroChoosed = true;
        LOGGER.info("Hero {} selected", userId);
    }

    /**
     * 加载完成
     */
    public void completeLoading() {
        this.loadComplete = true;
        LOGGER.info("Hero {} load complete", userId);
    }

    /**
     * 设置离线
     */
    public void setOffline(boolean offline) {
        this.offline = offline;
        if (offline) {
            LOGGER.info("Hero {} offline", userId);
        } else {
            LOGGER.info("Hero {} online", userId);
        }
    }

    /**
     * 计算战斗力
     */
    public double calculateBattlePower() {
        double power = 0;

        // 基础属性贡献
        power += getMaxHealth() * 0.1;
        power += getMaxMana() * 0.05;
        power += getAttack() * 2.0;
        power += getDefense() * 1.5;
        power += getSpeed() * 1.0;

        // 等级贡献
        power += level * 10;

        // 金币贡献（代表装备）
        power += goldSpent * 0.5;

        this.battlePower = power;
        return power;
    }

    /**
     * 覆盖父类的die方法，添加英雄特定逻辑
     */
    @Override
    public void die(GameUnit killer) {
        super.die(killer);
        resetKillStreak();
    }

    /**
     * 覆盖父类的revive方法，添加英雄特定逻辑
     */
    public void reviveHero(int healthPercent) {
        revive(healthPercent);
        killStreak = 0; // 复活时重置连杀
    }

    /**
     * 是否为英雄
     */
    @Override
    public boolean isHero() {
        return true;
    }

    /**
     * 将英雄 AI 组件升级为机器人 AI 组件（对齐 C++ {@code CSSAI_HeroRobot}）。
     *
     * <p>只在玩家被标记为 AI 机器人时调用；升级发生在英雄注册阶段或标记 AI 时，
     * 此时战斗尚未开始、AI 运行态为空，因此不会丢失已建立的自动攻击 / 追击施法状态。
     *
     * @return 机器人 AI 组件（已是机器人组件时直接返回原实例）
     */
    /**
     * 返回本英雄是否由 AI 驱动（对齐 C++ {@code CSSHero::IfAI()}，{@code SSHero.h:636/639}）。
     *
     * <p>「是否由 AI 驱动」等价于「AI 组件是不是机器人那一种」，因此不额外存一份可变状态。
     *
     * @return AI 组件为机器人 AI 组件时返回 true
     */
    public boolean isAiControlled() {
        return heroAi instanceof HeroRobotAiController;
    }

    /**
     * 取消 AI 驱动：把 AI 组件降级回基类，丢弃机器人专属状态（行为树 / 按路径移动运行态）。
     *
     * <p>对齐 C++ {@code SetIfAI(FALSE)}：不再是 AI 英雄时，机器人专属状态一并失效。
     */
    public void demoteRobotAi() {
        if (heroAi instanceof HeroRobotAiController) {
            heroAi = new HeroAiController(this);
        }
    }

    public HeroRobotAiController ensureRobotAi() {
        if (!(heroAi instanceof HeroRobotAiController)) {
            heroAi = new HeroRobotAiController(this);
        }
        return (HeroRobotAiController) heroAi;
    }

    @Override
    public String toString() {
        return String.format("Hero{id=%d, userId=%d, heroId=%d, heroName=%s, nickname=%s, level=%d, " +
            "hp=%d/%d, gold=%d, killStreak=%d, alive=%b, dead=%b}",
            getObjectId(), userId, heroTypeId, heroName, nickname, level,
            getCurrentHealth(), getMaxHealth(), gold, killStreak, !isDead(), isDead());
    }
}
