package com.gzc.just.play.last.war.testclient.robot;

import java.util.*;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * 机器人玩家角色 - 对应C++的CRobotPlayer
 * 
 * 主要职责:
 * 1. 管理机器人角色的游戏状态
 * 2. 执行AI行为
 * 3. 管理技能、物品、属性等
 */
public class RobotPlayer {
    
    /**
     * 玩家状态枚举
     */
    public enum PlayerState {
        IDLE,           // 空闲
        MOVING,         // 移动中
        ATTACKING,      // 攻击中
        USING_SKILL,    // 使用技能中
        DEAD            // 已死亡
    }
    
    private final RobotClient client;
    private final long playerId;
    
    // 基本属性
    private int heroId = -1;
    private String heroName = "";
    private int level = 1;
    private int exp = 0;
    private int nextLevelExp = 1000;
    
    // 战斗属性
    private int hp = 0;
    private int maxHp = 1000;
    private int mp = 0;
    private int maxMp = 500;
    private int attack = 0;
    private int defense = 0;
    private int speed = 0;
    
    // 状态信息
    private volatile PlayerState currentState = PlayerState.IDLE;
    private long lastStateChangeTime = 0;
    
    // 位置信息
    private double posX = 0;
    private double posY = 0;
    private double posZ = 0;
    
    // AI相关
    private RobotAI currentAI = null;
    private final List<RobotAI> aiQueue = new CopyOnWriteArrayList<>();
    
    // 目标和技能
    private long lockedTargetId = -1;
    private int selectedSkillId = -1;
    private final Map<Integer, SkillInfo> skills = new HashMap<>();
    private final Set<Integer> purchasedGoods = new HashSet<>();
    
    // 统计信息
    private int killCount = 0;
    private int deathCount = 0;
    private int assistCount = 0;
    
    public RobotPlayer(RobotClient client, long playerId) {
        this.client = client;
        this.playerId = playerId;
    }
    
    /**
     * 更新心跳
     */
    public void onHeartBeat(long currentTime) {
        if (currentAI != null) {
            currentAI.update(currentTime);
            
            if (currentAI.getAIState() == RobotAI.AIState.COMPLETE) {
                currentAI.end();
                currentAI = null;
                
                // 从队列中取出下一个AI
                if (!aiQueue.isEmpty()) {
                    RobotAI nextAI = aiQueue.remove(0);
                    executeAI(nextAI);
                }
            }
        }
    }
    
    /**
     * 执行AI
     */
    public void executeAI(RobotAI ai) {
        if (currentAI != null) {
            aiQueue.add(ai);
        } else {
            currentAI = ai;
            RobotAI.RobotAIData data = new RobotAI.RobotAIData(
                lockedTargetId, selectedSkillId, 0
            );
            currentAI.begin(data);
        }
    }
    
    /**
     * 清理资源
     */
    public void clear() {
        if (currentAI != null) {
            currentAI.clear();
            currentAI = null;
        }
        aiQueue.clear();
        skills.clear();
        purchasedGoods.clear();
        currentState = PlayerState.IDLE;
    }
    
    /**
     * 更新状态
     */
    public void updateState(PlayerState newState, double x, double y, double z) {
        if (currentState != newState) {
            currentState = newState;
            lastStateChangeTime = System.currentTimeMillis();
        }
        this.posX = x;
        this.posY = y;
        this.posZ = z;
    }
    
    /**
     * 更新HP
     */
    public void updateHP(int hp) {
        this.hp = Math.max(0, Math.min(hp, maxHp));
        if (this.hp <= 0) {
            updateState(PlayerState.DEAD, posX, posY, posZ);
            deathCount++;
        }
    }
    
    /**
     * 更新MP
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
     * 购买物品
     */
    public void purchaseGoods(int goodsId) {
        purchasedGoods.add(goodsId);
    }
    
    /**
     * 获取可用的技能列表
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
     * 获取最近的敌人
     */
    public long findNearestEnemy() {
        // TODO: 实现敌人查找逻辑
        return -1;
    }
    
    /**
     * 锁定目标
     */
    public void lockTarget(long targetId) {
        this.lockedTargetId = targetId;
    }
    
    /**
     * 清除锁定
     */
    public void clearLockedTarget() {
        this.lockedTargetId = -1;
    }
    
    /**
     * 增加击杀数
     */
    public void addKill() {
        killCount++;
    }
    
    /**
     * 增加助攻数
     */
    public void addAssist() {
        assistCount++;
    }
    
    // ==================== Getters/Setters ====================
    
    public long getPlayerId() {
        return playerId;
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
    
    public int getExp() {
        return exp;
    }
    
    public void addExp(int exp) {
        this.exp += exp;
        if (this.exp >= nextLevelExp) {
            levelUp();
        }
    }
    
    private void levelUp() {
        level++;
        exp = 0;
        nextLevelExp = (int)(nextLevelExp * 1.2);
    }
    
    public int getHp() {
        return hp;
    }
    
    public int getMaxHp() {
        return maxHp;
    }
    
    public int getMp() {
        return mp;
    }
    
    public int getMaxMp() {
        return maxMp;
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
    
    public int getSpeed() {
        return speed;
    }
    
    public void setSpeed(int speed) {
        this.speed = speed;
    }
    
    public PlayerState getCurrentState() {
        return currentState;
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
    
    public long getLockedTargetId() {
        return lockedTargetId;
    }
    
    public int getSelectedSkillId() {
        return selectedSkillId;
    }
    
    public void setSelectedSkillId(int skillId) {
        this.selectedSkillId = skillId;
    }
    
    public int getKillCount() {
        return killCount;
    }
    
    public int getDeathCount() {
        return deathCount;
    }
    
    public int getAssistCount() {
        return assistCount;
    }
    
    /**
     * 技能信息
     */
    public static class SkillInfo {
        public final int skillId;
        public final String skillName;
        public final int level;
        public final int manaCost;
        public long lastCastTime = 0;
        public int cooldown = 0; // 冷却时间（秒）
        
        public SkillInfo(int skillId, String skillName, int level, int manaCost) {
            this.skillId = skillId;
            this.skillName = skillName;
            this.level = level;
            this.manaCost = manaCost;
        }
        
        public boolean canCast(long currentTime) {
            return (currentTime - lastCastTime) > (cooldown * 1000);
        }
    }
    
    @Override
    public String toString() {
        return "RobotPlayer{" +
                "playerId=" + playerId +
                ", heroName='" + heroName + '\'' +
                ", level=" + level +
                ", hp=" + hp + "/" + maxHp +
                ", state=" + currentState +
                ", kill/death=" + killCount + "/" + deathCount +
                '}';
    }
}
