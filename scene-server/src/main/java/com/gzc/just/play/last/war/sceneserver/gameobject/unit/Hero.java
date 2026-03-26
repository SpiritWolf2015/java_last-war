package com.gzc.just.play.last.war.sceneserver.gameobject.unit;

import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectType;
import lombok.Data;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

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
@lombok.EqualsAndHashCode(callSuper=false)
public class Hero extends GameUnit {
    
    private static final Logger log = LoggerFactory.getLogger(Hero.class);
    private static final long serialVersionUID = 1L;

    public static final int BASE_REBORN_TIMES = 3;
    public static final int FIRST_BUY_REBORN_COST = 1;
    public static final int SECOND_BUY_REBORN_COST = 5;
    public static final int THIRD_BUY_REBORN_COST = 9;
    public static final int VIP_FIRST_BUY_REBORN_COST = 3;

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

    
    // 英雄状态
    private int killStreak;             // 连杀数
    private int maxKillStreak;          // 最多连杀数
    private int assistCount;            // 助攻数
    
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

    /** 对齐 C++ GetFuryState()/eFuryRunState：是否处于“怒气状态运行中”。当前由外部系统驱动/测试注入。 */
    private volatile boolean furyRunState;

    /** 对齐 C++ GetAbsorbMonsterID(i)：吸附槽位（0/1）里当前怪物类型（0 表示空）。 */
    private volatile int absorbMonsterTypeId1;
    private volatile int absorbMonsterTypeId2;

    /** 对齐 C++ AbsorbRuntimeInfo::pSkill：吸附槽位对应的技能ID（0 表示无）。 */
    private volatile int absorbSkillId1;
    private volatile int absorbSkillId2;

    /** 对齐 C++ SGoodsRunTimeData：物品槽位（pos->skillId + count）。当前仅用于 PrepareSkill 候选。 */
    private final int[] goodsSkillIds = new int[16];
    private final int[] goodsCounts = new int[16];

    /**
     * 构造函数
     */
    public Hero(long objectId, long userId, int heroTypeId, String heroName, String nickname,
                GameObjectCamp camp, int maxHealth, int maxMana) {
        super(objectId, GameObjectType.HERO, camp, maxHealth, maxMana, 50, 10, 5);
        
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
        log.info("初始化英雄: userId={}, heroId={}, heroName={}, nickname={}", 
                userId, heroTypeId, heroName, nickname);
    }

    /**
     * 销毁英雄
     */
    @Override
    public void destroy() {
        log.info("销毁英雄: userId={}, heroId={}", userId, heroTypeId);
        super.destroy();
    }

    /**
     * 处理心跳
     */
    @Override
    public void processHeartbeat(long currentTime, long deltaTime) {
        if (!isAlive() || offline) {
            return;
        }
        super.processHeartbeat(currentTime, deltaTime);
    }

    /**
     * 检查死亡状态
     */
    @Override
    protected void checkDeadState() {
        if (getCurrentHealth() <= 0 && !isDead()) {
            die();
        }
    }

    /**
     * 获得经验
     */
    public void gainExperience(long amount) {
        if (isDead() || offline) {
            return;
        }

        experience += amount;
        log.debug("英雄 {} 获得经验 {}, 当前经验 {}/{}", 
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
        setMaxHealth((int)(getMaxHealth() * 1.1));
        setMaxMana((int)(getMaxMana() * 1.1));
        setAttack(getAttack() * 1.05);
        setDefense(getDefense() * 1.05);

        log.info("英雄 {} 升级到 {} 级", userId, level);
    }

    /**
     * 获得金币
     */
    public void gainGold(int amount) {
        if (isDead()) {
            return;
        }

        gold += amount;
        log.debug("英雄 {} 获得金币 {}, 当前金币 {}", userId, amount, gold);
    }

    /**
     * 消费金币
     */
    public boolean spendGold(int amount) {
        if (amount < 0) {
            return false;
        }

        if (gold < amount) {
            log.warn("英雄 {} 金币不足, 需要 {}, 当前 {}", userId, amount, gold);
            return false;
        }

        gold -= amount;
        goldSpent += amount;
        log.debug("英雄 {} 消费金币 {}, 剩余 {}", userId, amount, gold);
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
     * 增加连杀
     */

    public void addKillStreak() {
        killStreak++;
        if (killStreak > maxKillStreak) {
            maxKillStreak = killStreak;
        }
        log.debug("英雄 {} 连杀数 {}", userId, killStreak);
    }

    /**
     * 重置连杀
     */
    public void resetKillStreak() {
        if (killStreak > 0) {
            log.debug("英雄 {} 连杀重置，最终连杀数 {}", userId, killStreak);
        }
        killStreak = 0;
    }

    // ==================== AI 扩展：工具方法 ====================

    public int getGoodsSlotSize() {
        return goodsSkillIds.length;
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

    public void setGoodsSlot(int pos, int skillId, int count) {
        if (pos < 0 || pos >= goodsSkillIds.length) {
            return;
        }
        goodsSkillIds[pos] = Math.max(0, skillId);
        goodsCounts[pos] = Math.max(0, count);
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
     * Java 当前仍以 mana 近似 C++ FuryValue；统一由 Hero helper 收口，便于后续切换到独立 furyValue。
     */
    public int getCurrentFuryValue() {
        return Math.max(0, getCurrentMana());
    }

    public int getMaxFuryValue() {
        return Math.max(0, getMaxMana());
    }

    public boolean hasFullFuryValue() {
        int maxFuryValue = getMaxFuryValue();
        int currentFuryValue = getCurrentFuryValue();
        return (maxFuryValue > 0) ? (currentFuryValue >= maxFuryValue) : (currentFuryValue > 0);
    }

    /**
     * 对齐爆气入口的最小 Fury runtime：仅在“非怒气运行态 + Fury 满值”时进入怒气态，并消费当前代理值。
     */
    public boolean tryEnterFuryRunState() {
        if (isDead() || furyRunState || !hasFullFuryValue()) {
            return false;
        }
        furyRunState = true;
        setCurrentMana(0);
        clearSkillSyncState();
        return true;
    }

    /**
     * 当前 NotifyHeroInfo.fury 仍是布尔态近似值：怒气运行中=1，否则=0。
     */
    public int getHeroInfoFuryFlag() {
        return furyRunState ? 1 : 0;
    }

    /**
     * 增加助攻
     */
    public void addAssist() {

        assistCount++;
        log.debug("英雄 {} 助攻数 {}", userId, assistCount);
    }

    /**
     * 选择英雄
     */
    public void selectHero() {
        this.heroChoosed = true;
        log.info("英雄 {} 已选择", userId);
    }

    /**
     * 加载完成
     */
    public void completeLoading() {
        this.loadComplete = true;
        log.info("英雄 {} 加载完成", userId);
    }

    /**
     * 设置离线
     */
    public void setOffline(boolean offline) {
        this.offline = offline;
        if (offline) {
            log.info("英雄 {} 已离线", userId);
        } else {
            log.info("英雄 {} 已上线", userId);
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
    public void die() {
        super.die();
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

    @Override
    public String toString() {
        return String.format("Hero{id=%d, userId=%d, heroId=%d, heroName=%s, nickname=%s, level=%d, " +
                "hp=%d/%d, gold=%d, killStreak=%d, alive=%b, dead=%b}",
                getObjectId(), userId, heroTypeId, heroName, nickname, level,
                getCurrentHealth(), getMaxHealth(), gold, killStreak, !isDead(), isDead());
    }
}
