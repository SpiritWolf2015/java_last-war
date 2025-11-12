package com.gzc.just.play.last.war.game;

import com.gzc.just.play.last.war.config.BattleConfigManager;
import com.gzc.just.play.last.war.config.HeroConfig;
import com.gzc.just.play.last.war.constants.GameConstants;
import com.gzc.just.play.last.war.manager.Battle;
import com.gzc.just.play.last.war.manager.BattleManager;
import com.gzc.just.play.last.war.model.User;
import com.gzc.just.play.last.war.model.Vector3D;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 英雄类
 * 对应C++中的CSSHero
 */
public class Hero extends GameUnit {
    private static final Logger logger = LoggerFactory.getLogger(Hero.class);
    
    private final User owner;
    private final List<Skill> skills = new ArrayList<>();
    private final Map<Integer, Goods> goods = new HashMap<>();
    private final BattleStatistics statistics;
    
    private int level = 1;
    private int experience = 0;
    private int gold = GameConstants.INITIAL_GOLD;
    private int killCount = 0;
    private int deathCount = 0;
    private int assistCount = 0;
    
    private int rebornTimes = GameConstants.MAX_HERO_REBORN_TIMES;
    private boolean dead = false;
    private boolean autoAttack = false;
    private GameUnit attackTarget = null;
    
    private HeroConfig heroConfig;
    
    public Hero(User owner, int heroTypeId, Battle battle, BattleManager battleManager) {
//        super(owner.getGuid(), determineCamp(owner), heroTypeId, 0, battle, battleManager);
        super(owner.getGuid(), UnitCamp.TEAM_1, heroTypeId, 0, battle, battleManager);
        this.owner = owner;
        this.statistics = new BattleStatistics();
        
        // 加载英雄配置
        this.heroConfig = BattleConfigManager.getHeroConfig(heroTypeId);
        if (heroConfig == null) {
            logger.error("Hero config not found: id={}", heroTypeId);
            return;
        }
        
        initSkills();
        initBaseParameters();
    }
    
    /**
     * 确定阵营
     */
    private UnitCamp determineCamp(User user) {
        // 根据用户在战斗中的位置确定阵营
        // 这里简化处理
        return UnitCamp.TEAM_1;
    }
    
    /**
     * 初始化技能
     */
    private void initSkills() {
        // 根据英雄类型加载技能
        // 这里简化处理，实际应该从配置中加载
        
        // 普通攻击
        Skill basicAttack = new Skill(BattleConfigManager.getSkillConfig(1), this);
        skills.add(basicAttack);
        
        // 三个技能+一个大招
        for (int i = 1; i <= 4; i++) {
            int skillId = heroConfig.getId() * 100 + i; // 示例技能ID计算
            Skill skill = new Skill(BattleConfigManager.getSkillConfig(skillId), this);
            skills.add(skill);
        }
    }
    
    /**
     * 初始化基础属性
     */
    private void initBaseParameters() {
        // 设置基础属性
        int baseHp = heroConfig.getBaseHp() + (level - 1) * heroConfig.getBaseHpGrowth();
        int baseMp = 100; // 假设基础魔法值为100
        
        setFPData(EffectType.MAX_HP, baseHp);
        setFPData(EffectType.CUR_HP, baseHp);
        setFPData(EffectType.MAX_MP, baseMp);
        setFPData(EffectType.CUR_MP, baseMp);
        setFPData(EffectType.ATTACK_POWER, heroConfig.getBaseAttack() + (level - 1) * heroConfig.getBaseAttackGrowth());
        setFPData(EffectType.MOVE_SPEED, heroConfig.getBaseMoveSpeed());
        
        // 设置视野距离
        this.sightDistance = heroConfig.getBaseSightRange();
    }
    
    @Override
    public void update(long currentTime, long deltaTime) {
        // 更新技能冷却
        skills.forEach(skill -> skill.update(currentTime));
        
        // 更新Buff
        buffs.forEach(buff -> buff.update(currentTime, deltaTime));
        
        // 自动攻击逻辑
        if (autoAttack && attackTarget != null && !attackTarget.isDead()) {
            tryAutoAttack(currentTime);
        }
        
        // 回血回蓝
        updateRegeneration(deltaTime);
    }
    
    @Override
    protected void checkDeadState() {
        if (getCurrentHp() <= 0 && !isDead()) {
            die(this); // 自己杀死自己
        }
    }
    
    @Override
    public float getSight() {
        return sightDistance;
    }
    
    @Override
    public boolean isHero() {
        return true;
    }
    
    @Override
    public int getMaxHp() {
        return getFPData(EffectType.MAX_HP);
    }
    
    @Override
    public int getMaxMp() {
        return getFPData(EffectType.MAX_MP);
    }
    
    @Override
    public int getCollideRadius() {
        return 50; // 英雄碰撞半径
    }

    @Override
    protected void sendMoveStateToClient() {

    }

    @Override
    protected void sendSkillStateToClient(Skill skill, SkillState state) {

    }

    @Override
    protected void sendControlStateToClient(boolean isControlled, GameUnit reasonGO) {

    }

    @Override
    protected void sendHpChangeToClient(GameUnit reasonGO, HpMpChangeReason reason, int changeValue) {

    }

    @Override
    protected void sendMpChangeToClient(GameUnit reasonGO, HpMpChangeReason reason, int changeValue) {

    }

    @Override
    protected void sendBuffAddToClient(Buff buff) {

    }

    @Override
    protected void sendBuffRemoveToClient(int buffProjectId) {

    }

    @Override
    public int getSightPosX() {
        return (int) getPosition().x;
    }

    @Override
    public int getSightPosY() {
        return (int) getPosition().z;
    }

    @Override
    public int beginDead(boolean notifyGC, GameUnit reasonGO) {
        this.moveState = MoveState.DEAD;
        deathCount++;
        
        // 发送死亡消息
        sendDeathMessageToClient(reasonGO);
        
        // 计算复活时间
        long rebornTime = calculateRebornTime();
        
        // 延迟复活
        battle.addDelayMessage(() -> {
            if (rebornTimes > 0) {
                reborn();
                rebornTimes--;
            }
        }, rebornTime);
        
        return 0;
    }
    
    @Override
    public int changeCurHp(GameUnit reasonGO, HpMpChangeReason reason, int changeValue, int skillId, EffectType effectType) {
        int newHp = Math.max(0, Math.min(getMaxHp(), getCurrentHp() + changeValue));
        int actualChange = newHp - getCurrentHp();
        
        if (actualChange != 0) {
            setFPData(EffectType.CUR_HP, newHp);
            sendHpChangeToClient(reasonGO, reason, actualChange);
            
            if (newHp <= 0 && !isDead()) {
                die(reasonGO);
            }
        }
        
        return 0;
    }

    private void die(GameUnit reasonGO) {

    }

    /**
     * 开始使用技能
     */
    public void beginUseSkill(Skill skill, Vector3D targetPos, GameUnit targetUnit) {
        if (skill == null || !skill.canUse()) {
            return;
        }
        
        // 开始技能
        skill.use(this, targetPos, targetUnit);
    }

    /**
     * 尝试自动攻击
     */
    private void tryAutoAttack(long currentTime) {
        if (skills.isEmpty()) {
            return;
        }
        
        // 获取普通攻击技能
        Skill basicAttack = skills.get(0);
        if (basicAttack == null || !basicAttack.canUse()) {
            return;
        }
        
        // 检查距离
        float distance = getPosition().distanceTo(attackTarget.getPosition());
        if (distance > basicAttack.getRange()) {
            // 超出攻击范围，移动
            Vector3D direction = attackTarget.getPosition().subtract(getPosition()).normalize();
            beginMove(direction, true);
            return;
        }
        
        // 使用技能
        beginUseSkill(basicAttack, attackTarget.getPosition(), attackTarget);
    }
    
    /**
     * 更新回复
     */
    private void updateRegeneration(long deltaTime) {
        // 每秒回复一定比例的血量和魔法值
        if (deltaTime >= 1000) {
            int hpRegen = getMaxHp() / 100; // 每秒回复1%最大血量
            int mpRegen = getMaxMp() / 50; // 每秒回复2%最大魔法值
            
            changeCurHp(this, HpMpChangeReason.RECOVER, hpRegen, 0, EffectType.HEALTH_REGEN);
            changeCurMp(this, HpMpChangeReason.RECOVER, mpRegen);
        }
    }
    
    /**
     * 计算复活时间
     */
    private long calculateRebornTime() {
        // 基础复活时间 + 死亡次数 * 5秒
        return 5000 + deathCount * 5000;
    }
    
    /**
     * 复活
     */
    private void reborn() {
        dead = false;
        setMoveState(MoveState.FREE);
        
        // 恢复满血满蓝
        fullHp();
        fullMp();
        
        // 传送到复活点
        Vector3D rebornPosition = battle.getSpawnPosition(camp.getValue());
        setPosition(rebornPosition);
        
        sendRebornMessageToClient();
    }
    
    /**
     * 升级
     */
    public void levelUp() {
        level++;
        experience = 0;
        
        // 重新计算属性
        initBaseParameters();
        
        // 升级回满血蓝
        fullHp();
        fullMp();
        
        sendLevelUpToClient();
    }
    
    /**
     * 购买装备
     */
    public boolean buyGoods(int goodsId) {
        com.gzc.just.play.last.war.config.GoodsConfig config = BattleConfigManager.getGoodsConfig(goodsId);
        if (config == null || gold < config.getPrice()) {
            return false;
        }
        
        // 检查背包空间
        if (goods.size() >= GameConstants.MAX_GOODS_COUNT) {
            return false;
        }
        
        gold -= config.getPrice();
        Goods goods = new Goods(config, this);
        this.goods.put(goodsId, goods);
        
        sendGoodsChangeToClient(GoodsOp.CREATE, goods);
        return true;
    }
    
    /**
     * 使用技能
     */
    public boolean useSkill(int skillIndex, Vector3D targetPos, GameUnit targetUnit) {
        if (skillIndex < 0 || skillIndex >= skills.size()) {
            return false;
        }
        
        Skill skill = skills.get(skillIndex);
        if (!skill.canUse()) {
            return false;
        }
        
        if (skill.use(this, targetPos, targetUnit)) {
            // 消耗魔法值
            changeCurMp(this, HpMpChangeReason.SKILL, -skill.getManaCost());
            
            // 进入冷却
            skill.startCooldown();
            
            return true;
        }
        
        return false;
    }
    
    /**
     * 击杀英雄时调用
     */
    public void onKillHero(Hero victim) {
        killCount++;
        gold += 300; // 击杀英雄奖励
        
        // 检查是否是首血
        if (battle.isFirstBlood()) {
            gold += 100; // 首血额外奖励
            battle.setFirstBlood(false);
        }
        
        sendKillInfoToClient(victim);
    }
    
    // 发送消息到客户端的方法
    private void sendDeathMessageToClient(GameUnit killer) {
        // 实现发送死亡消息到客户端
    }
    
    private void sendRebornMessageToClient() {
        // 实现发送复活消息到客户端
    }
    
    private void sendLevelUpToClient() {
        // 实现发送升级消息到客户端
    }
    
    public void sendGoodsChangeToClient(GoodsOp op, Goods goods) {
        // 实现发送装备变化消息到客户端
    }
    
    private void sendKillInfoToClient(Hero victim) {
        // 实现发送击杀信息到客户端
    }
    
    // Getters and Setters
    public User getOwner() {
        return owner;
    }
    
    public Battle getBattle() {
        return battle;
    }
    
    public int getLevel() {
        return level;
    }
    
    public void setLevel(int level) {
        this.level = level;
    }
    
    public int getExperience() {
        return experience;
    }
    
    public void setExperience(int experience) {
        this.experience = experience;
    }
    
    public int getGold() {
        return gold;
    }
    
    public void setGold(int gold) {
        this.gold = gold;
    }
    
    public int getKillCount() {
        return killCount;
    }
    
    public void setKillCount(int killCount) {
        this.killCount = killCount;
    }
    
    public int getDeathCount() {
        return deathCount;
    }
    
    public void setDeathCount(int deathCount) {
        this.deathCount = deathCount;
    }
    
    public int getAssistCount() {
        return assistCount;
    }
    
    public void setAssistCount(int assistCount) {
        this.assistCount = assistCount;
    }
    
    public boolean isAutoAttack() {
        return autoAttack;
    }
    
    public void setAutoAttack(boolean autoAttack) {
        this.autoAttack = autoAttack;
    }
    
    public GameUnit getAttackTarget() {
        return attackTarget;
    }
    
    public void setAttackTarget(GameUnit attackTarget) {
        this.attackTarget = attackTarget;
    }
    
    public List<Skill> getSkills() {
        return new ArrayList<>(skills);
    }
    
    public Map<Integer, Goods> getGoods() {
        return new HashMap<>(goods);
    }
    
    public HeroConfig getHeroConfig() {
        return heroConfig;
    }

    @Override
    public boolean canImpact() {
        return false;
    }

    @Override
    public CollisionSphere getCollisionSphere() {
        return null;
    }

    @Override
    public CollisionVector getCollisionVector() {
        return null;
    }

    @Override
    public int getCollisionRadius() {
        return 0;
    }

    @Override
    public float getSpeed() {
        return 0;
    }

    @Override
    public MoveObjectImpactType getImpactType() {
        return null;
    }

    @Override
    public void onStartMove(CollisionVector dir) {

    }

    @Override
    public void onMoved(CollisionVector pos) {

    }

    @Override
    public void onMoveBlock() {

    }

    @Override
    public void onChangeDir(CollisionVector dir) {

    }

    @Override
    public void onDizziness() {

    }

    @Override
    public void onDisDizziness() {

    }

    @Override
    public float getSightX() {
        return 0;
    }

    @Override
    public float getSightY() {
        return 0;
    }

    @Override
    public float getLightDistance() {
        return 0;
    }

    @Override
    public SightObjectType getSightObjectType() {
        return null;
    }

    @Override
    public boolean isInvisible() {
        return false;
    }
}