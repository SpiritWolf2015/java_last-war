package com.gzc.just.play.last.war.robotclient;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 机器人玩家类
 * 基于 C++ Player 类的实现
 */
public class RobotPlayer {
    private static final Logger logger = LoggerFactory.getLogger(RobotPlayer.class);
    
    // 玩家状态
    public enum PlayerState {
        IDLE,       // 空闲状态
        MOVING,    // 移动中状态
        ATTACKING,  // 攻击中状态
        DEAD        // 死亡状态
    }
    
    // 基础属性
    private final long robotId;
    private final RobotClient client;
    private int heroId;
    private String heroName;
    private int level = 1;
    private int maxHp = 100;
    private int hp = 100;
    private int maxMp = 50;
    private int mp = 50;
    private int attack = 10;
    private int defense = 5;
    private double posX = 0.0;
    private double posY = 0.0;
    private double posZ = 0.0;
    private PlayerState currentState = PlayerState.IDLE;
    
    // 统计信息
    private final AtomicLong lastStateChangeTime = new AtomicLong(0);
    private final AtomicLong deathCount = new AtomicLong(0);
    private final AtomicLong killCount = new AtomicLong(0);
    private final AtomicLong assistCount = new AtomicLong(0);
    
    // 背包与装备
    private final List<Integer> purchasedGoods = new ArrayList<>();
    private final Map<Integer, SkillInfo> skills = new HashMap<>();
    private long lockedTargetId = -1;
    
    public RobotPlayer(RobotClient client) {
        this.robotId = client.getRobotId();
        this.client = client;
        
        logger.info("Robot player created: id={}", robotId);
    }
    
    /**
     * 更新状态
     */
    public void updateState(PlayerState newState, double x, double y, double z) {
        if (currentState != newState) {
            currentState = newState;
            lastStateChangeTime.set(System.currentTimeMillis());
        }
        this.posX = x;
        this.posY = y;
        this.posZ = z;
    }
    
    /**
     * 更新 HP
     */
    public void updateHP(int hp) {
        this.hp = Math.max(0, Math.min(hp, maxHp));
        if (this.hp <= 0) {
            updateState(PlayerState.DEAD, posX, posY, posZ);
            deathCount.incrementAndGet();
        }
    }
    
    /**
     * 更新 MP
     */
    public void updateMP(int mp) {
        this.mp = Math.max(0, Math.min(mp, maxMp));
    }
    
    /**
     * 学习技能
     */
    public void learnSkill(int skillId, String skillName, int level, int manaCost) {
        SkillInfo skill = new SkillInfo(skillId, skillName, level, manaCost);
        skills.put(skillId, skill);
    }
    
    /**
     * 购买道具
     */
    public void purchaseGoods(int goodsId) {
        purchasedGoods.add(goodsId);
    }
    
    /**
     * 获取可用技能
     */
    public List<SkillInfo> getAvailableSkills() {
        List<SkillInfo> available = new ArrayList<>();
        for (SkillInfo skill : skills.values()) {
            if (mp >= skill.manaCost) {
                available.add(skill);
            }
        }
        return available;
    }
    
    /**
     * 查找最近的敌人
     */
    public long findNearestEnemy() {
        // TODO: 实现搜索敌人的逻辑
        return -1;
    }
    
    /**
     * 锁定目标
     */
    public void lockTarget(long targetId) {
        this.lockedTargetId = targetId;
    }
    
    /**
     * 清除已锁定目标
     */
    public void clearLockedTarget() {
        this.lockedTargetId = -1;
    }
    
    /**
     * 累加击杀数
     */
    public void addKill() {
        killCount.incrementAndGet();
    }
    
    /**
     * 累加助攻数
     */
    public void addAssist() {
        assistCount.incrementAndGet();
    }
    
    // Getter 与 Setter
    public long getRobotId() {
        return robotId;
    }
    
    public RobotClient getClient() {
        return client;
    }
    
    public int getHeroId() {
        return heroId;
    }
    
    public void setHeroId(int heroId) {
        this.heroId = heroId;
    }
    
    public String getHeroName() {
        return heroName;
    }
    
    public void setHeroName(String heroName) {
        this.heroName = heroName;
    }
    
    public int getLevel() {
        return level;
    }
    
    public void setLevel(int level) {
        this.level = level;
    }
    
    public int getHp() {
        return hp;
    }
    
    public int getMaxHp() {
        return maxHp;
    }
    
    public void setMaxHp(int maxHp) {
        this.maxHp = maxHp;
    }
    
    public int getMp() {
        return mp;
    }
    
    public int getMaxMp() {
        return maxMp;
    }
    
    public void setMaxMp(int maxMp) {
        this.maxMp = maxMp;
    }
    
    public int getAttack() {
        return attack;
    }
    
    public void setAttack(int attack) {
        this.attack = attack;
    }
    
    public int getDefense() {
        return defense;
    }
    
    public void setDefense(int defense) {
        this.defense = defense;
    }
    
    public double getPosX() {
        return posX;
    }
    
    public double getPosY() {
        return posY;
    }
    
    public double getPosZ() {
        return posZ;
    }
    
    public PlayerState getCurrentState() {
        return currentState;
    }
    
    public long getLastStateChangeTime() {
        return lastStateChangeTime.get();
    }
    
    public long getDeathCount() {
        return deathCount.get();
    }
    
    public long getKillCount() {
        return killCount.get();
    }
    
    public long getAssistCount() {
        return assistCount.get();
    }
    
    public List<Integer> getPurchasedGoods() {
        return purchasedGoods;
    }
    
    public Map<Integer, SkillInfo> getSkills() {
        return skills;
    }
    
    public long getLockedTargetId() {
        return lockedTargetId;
    }
    
    /**
     * 技能信息
     */
    public static class SkillInfo {
        public final int skillId;
        public final String skillName;
        public final int level;
        public final int manaCost;
        
        public SkillInfo(int skillId, String skillName, int level, int manaCost) {
            this.skillId = skillId;
            this.skillName = skillName;
            this.level = level;
            this.manaCost = manaCost;
        }
    }
}