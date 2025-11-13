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
 * è±éç±?
 * å¯¹åºC++ä¸­çCSSHero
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
        
        // å è½½è±ééç½®
        this.heroConfig = BattleConfigManager.getHeroConfig(heroTypeId);
        if (heroConfig == null) {
            logger.error("Hero config not found: id={}", heroTypeId);
            return;
        }
        
        initSkills();
        initBaseParameters();
    }
    
    /**
     * ç¡®å®éµè¥
     */
    private UnitCamp determineCamp(User user) {
        // æ ¹æ®ç¨æ·å¨ææä¸­çä½ç½®ç¡®å®éµè?
        // è¿éç®åå¤ç?
        return UnitCamp.TEAM_1;
    }
    
    /**
     * åå§åæè?
     */
    private void initSkills() {
        // æ ¹æ®è±éç±»åå è½½æè?
        // è¿éç®åå¤çï¼å®éåºè¯¥ä»éç½®ä¸­å è½½
        
        // æ®éæ»å?
        Skill basicAttack = new Skill(BattleConfigManager.getSkillConfig(1), this);
        skills.add(basicAttack);
        
        // ä¸ä¸ªæè?ä¸ä¸ªå¤§æ?
        for (int i = 1; i <= 4; i++) {
            int skillId = heroConfig.getId() * 100 + i; // ç¤ºä¾æè½IDè®¡ç®
            Skill skill = new Skill(BattleConfigManager.getSkillConfig(skillId), this);
            skills.add(skill);
        }
    }
    
    /**
     * åå§ååºç¡å±æ?
     */
    private void initBaseParameters() {
        // è®¾ç½®åºç¡å±æ?
        int baseHp = heroConfig.getBaseHp() + (level - 1) * heroConfig.getBaseHpGrowth();
        int baseMp = 100; // åè®¾åºç¡é­æ³å¼ä¸º100
        
        setFPData(EffectType.MAX_HP, baseHp);
        setFPData(EffectType.CUR_HP, baseHp);
        setFPData(EffectType.MAX_MP, baseMp);
        setFPData(EffectType.CUR_MP, baseMp);
        setFPData(EffectType.ATTACK_POWER, heroConfig.getBaseAttack() + (level - 1) * heroConfig.getBaseAttackGrowth());
        setFPData(EffectType.MOVE_SPEED, heroConfig.getBaseMoveSpeed());
        
        // è®¾ç½®è§éè·ç¦»
        this.sightDistance = heroConfig.getBaseSightRange();
    }
    
    @Override
    public void update(long currentTime, long deltaTime) {
        // æ´æ°æè½å·å?
        skills.forEach(skill -> skill.update(currentTime));
        
        // æ´æ°Buff
        buffs.forEach(buff -> buff.update(currentTime, deltaTime));
        
        // èªå¨æ»å»é»è¾
        if (autoAttack && attackTarget != null && !attackTarget.isDead()) {
            tryAutoAttack(currentTime);
        }
        
        // åè¡åè
        updateRegeneration(deltaTime);
    }
    
    @Override
    protected void checkDeadState() {
        if (getCurrentHp() <= 0 && !isDead()) {
            die(this); // èªå·±ææ­»èªå·?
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
        return 50; // è±éç¢°æåå¾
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
        
        // åéæ­»äº¡æ¶æ?
        sendDeathMessageToClient(reasonGO);
        
        // è®¡ç®å¤æ´»æ¶é´
        long rebornTime = calculateRebornTime();
        
        // å»¶è¿å¤æ´»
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
     * å¼å§ä½¿ç¨æè?
     */
    public void beginUseSkill(Skill skill, Vector3D targetPos, GameUnit targetUnit) {
        if (skill == null || !skill.canUse()) {
            return;
        }
        
        // å¼å§æè?
        skill.use(this, targetPos, targetUnit);
    }

    /**
     * å°è¯èªå¨æ»å»
     */
    private void tryAutoAttack(long currentTime) {
        if (skills.isEmpty()) {
            return;
        }
        
        // è·åæ®éæ»å»æè?
        Skill basicAttack = skills.get(0);
        if (basicAttack == null || !basicAttack.canUse()) {
            return;
        }
        
        // æ£æ¥è·ç¦?
        float distance = getPosition().distanceTo(attackTarget.getPosition());
        if (distance > basicAttack.getRange()) {
            // è¶åºæ»å»èå´ï¼ç§»å?
            Vector3D direction = attackTarget.getPosition().subtract(getPosition()).normalize();
            beginMove(direction, true);
            return;
        }
        
        // ä½¿ç¨æè?
        beginUseSkill(basicAttack, attackTarget.getPosition(), attackTarget);
    }
    
    /**
     * æ´æ°åå¤
     */
    private void updateRegeneration(long deltaTime) {
        // æ¯ç§åå¤ä¸å®æ¯ä¾çè¡éåé­æ³å?
        if (deltaTime >= 1000) {
            int hpRegen = getMaxHp() / 100; // æ¯ç§åå¤1%æå¤§è¡é?
            int mpRegen = getMaxMp() / 50; // æ¯ç§åå¤2%æå¤§é­æ³å?
            
            changeCurHp(this, HpMpChangeReason.RECOVER, hpRegen, 0, EffectType.HEALTH_REGEN);
            changeCurMp(this, HpMpChangeReason.RECOVER, mpRegen);
        }
    }
    
    /**
     * è®¡ç®å¤æ´»æ¶é´
     */
    private long calculateRebornTime() {
        // åºç¡å¤æ´»æ¶é´ + æ­»äº¡æ¬¡æ° * 5ç§?
        return 5000 + deathCount * 5000;
    }
    
    /**
     * å¤æ´»
     */
    private void reborn() {
        dead = false;
        setMoveState(MoveState.FREE);
        
        // æ¢å¤æ»¡è¡æ»¡è
        fullHp();
        fullMp();
        
        // ä¼ éå°å¤æ´»ç?
        Vector3D rebornPosition = battle.getSpawnPosition(camp.getValue());
        setPosition(rebornPosition);
        
        sendRebornMessageToClient();
    }
    
    /**
     * åçº§
     */
    public void levelUp() {
        level++;
        experience = 0;
        
        // éæ°è®¡ç®å±æ?
        initBaseParameters();
        
        // åçº§åæ»¡è¡è?
        fullHp();
        fullMp();
        
        sendLevelUpToClient();
    }
    
    /**
     * è´­ä¹°è£å¤
     */
    public boolean buyGoods(int goodsId) {
        com.gzc.just.play.last.war.config.GoodsConfig config = BattleConfigManager.getGoodsConfig(goodsId);
        if (config == null || gold < config.getPrice()) {
            return false;
        }
        
        // æ£æ¥èåç©ºé?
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
     * ä½¿ç¨æè?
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
            // æ¶èé­æ³å?
            changeCurMp(this, HpMpChangeReason.SKILL, -skill.getManaCost());
            
            // è¿å¥å·å´
            skill.startCooldown();
            
            return true;
        }
        
        return false;
    }
    
    /**
     * å»æè±éæ¶è°ç?
     */
    public void onKillHero(Hero victim) {
        killCount++;
        gold += 300; // å»æè±éå¥å±
        
        // æ£æ¥æ¯å¦æ¯é¦è¡
        if (battle.isFirstBlood()) {
            gold += 100; // é¦è¡é¢å¤å¥å±
            battle.setFirstBlood(false);
        }
        
        sendKillInfoToClient(victim);
    }
    
    // åéæ¶æ¯å°å®¢æ·ç«¯çæ¹æ³
    private void sendDeathMessageToClient(GameUnit killer) {
        // å®ç°åéæ­»äº¡æ¶æ¯å°å®¢æ·ç«?
    }
    
    private void sendRebornMessageToClient() {
        // å®ç°åéå¤æ´»æ¶æ¯å°å®¢æ·ç«?
    }
    
    private void sendLevelUpToClient() {
        // å®ç°åéåçº§æ¶æ¯å°å®¢æ·ç«?
    }
    
    public void sendGoodsChangeToClient(GoodsOp op, Goods goods) {
        // å®ç°åéè£å¤ååæ¶æ¯å°å®¢æ·ç«?
    }
    
    private void sendKillInfoToClient(Hero victim) {
        // å®ç°åéå»æä¿¡æ¯å°å®¢æ·ç«¯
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
