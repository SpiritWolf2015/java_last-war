package com.gzc.just.play.last.war.game;

import com.gzc.just.play.last.war.config.BattleConfigManager;
import com.gzc.just.play.last.war.config.HeroConfig;
import com.gzc.just.play.last.war.manager.Battle;
import com.gzc.just.play.last.war.manager.BattleManager;
import com.gzc.just.play.last.war.model.Vector3D;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * NPCç±»ï¼éæªãå°åµãå»ºç­ç­ï¼?
 * å¯¹åºC++ä¸­çCSSNPC
 */
public class NPC extends GameUnit {
    private static final Logger logger = LoggerFactory.getLogger(NPC.class);
    
    private boolean isMainBuilding = false;
    private boolean isSoldier = false;
    private boolean isWildMonster = false;
    
    private NPCType npcType;
    private int moveSpeed;
    private float attackRange;
    private long lastAttackTime = 0;
    private long attackInterval = 1000; // æ»å»é´é1ç§?
    private GameUnit attackTarget = null;
    
    public NPC(long guid, UnitCamp camp, int objectId, long masterGuid, Battle battle, BattleManager battleManager) {
        super(guid, camp, objectId, masterGuid, battle, battleManager);
        
        // æ ¹æ®å¯¹è±¡IDç¡®å®NPCç±»å
        determineNPCType();
        
        // åå§åå±æ?
        initNPCAttributes();
    }
    
    /**
     * ç¡®å®NPCç±»å
     */
    private void determineNPCType() {
        // è¿éåºè¯¥ä»éç½®ä¸­è·å
        // ç®åå¤çï¼æ ¹æ®IDèå´å¤æ­
        if (objectId >= 1000 && objectId < 2000) {
            npcType = NPCType.SOLDIER;
            isSoldier = true;
        } else if (objectId >= 2000 && objectId < 3000) {
            npcType = NPCType.WILD_MONSTER;
            isWildMonster = true;
        } else if (objectId >= 3000 && objectId < 4000) {
            npcType = NPCType.BUILDING;
            isMainBuilding = (objectId == 3001 || objectId == 3002); // åè®¾3001å?002æ¯ä¸»åºå°
        } else {
            npcType = NPCType.NEUTRAL;
        }
    }
    
    /**
     * åå§åNPCå±æ?
     */
    private void initNPCAttributes() {
        switch (npcType) {
            case SOLDIER:
                // å°åµå±æ?
                setFPData(EffectType.MAX_HP, 500);
                setFPData(EffectType.CUR_HP, 500);
                setFPData(EffectType.MAX_MP, 0);
                setFPData(EffectType.CUR_MP, 0);
                setFPData(EffectType.ATTACK_POWER, 20);
                setFPData(EffectType.MOVE_SPEED, 250);
                moveSpeed = 250;
                attackRange = 100;
                attackInterval = 1000;
                break;
                
            case WILD_MONSTER:
                // éæªå±æ?
                setFPData(EffectType.MAX_HP, 1000);
                setFPData(EffectType.CUR_HP, 1000);
                setFPData(EffectType.MAX_MP, 200);
                setFPData(EffectType.CUR_MP, 200);
                setFPData(EffectType.ATTACK_POWER, 50);
                setFPData(EffectType.MOVE_SPEED, 0); // éæªä¸ç§»å¨
                moveSpeed = 0;
                attackRange = 200;
                attackInterval = 1500;
                break;
                
            case BUILDING:
                // å»ºç­å±æ?
                setFPData(EffectType.MAX_HP, 2000);
                setFPData(EffectType.CUR_HP, 2000);
                setFPData(EffectType.MAX_MP, 0);
                setFPData(EffectType.CUR_MP, 0);
                setFPData(EffectType.ATTACK_POWER, 100);
                setFPData(EffectType.MOVE_SPEED, 0); // å»ºç­ä¸ç§»å?
                moveSpeed = 0;
                attackRange = 800;
                attackInterval = 2000;
                break;
                
            case NEUTRAL:
            default:
                // ä¸­ç«å¯¹è±¡å±æ?
                setFPData(EffectType.MAX_HP, 100);
                setFPData(EffectType.CUR_HP, 100);
                setFPData(EffectType.MAX_MP, 0);
                setFPData(EffectType.CUR_MP, 0);
                setFPData(EffectType.ATTACK_POWER, 0);
                setFPData(EffectType.MOVE_SPEED, 0);
                moveSpeed = 0;
                attackRange = 0;
                attackInterval = 0;
                break;
        }
        
        // è®¾ç½®è§é
        sightDistance = 500; // NPCè§é500
    }
    
    @Override
    public void update(long currentTime, long deltaTime) {
        // æ´æ°Buff
        buffs.forEach(buff -> buff.update(currentTime, deltaTime));
        
        // å¦ææ¯å°åµï¼æ§è¡ç§»å¨åæ»å»é»è¾
        if (isSoldier && !isDead()) {
            updateSoldierAI(currentTime);
        }
        
        // å¦ææ¯éæªï¼æ§è¡æ»å»é»è¾
        if (isWildMonster && !isDead()) {
            updateMonsterAI(currentTime);
        }
        
        // å¦ææ¯å»ºç­ï¼æ§è¡æ»å»é»è¾
        if (npcType == NPCType.BUILDING && !isDead()) {
            updateBuildingAI(currentTime);
        }
        
        // æ£æ¥æ­»äº¡ç¶æ?
        checkDeadState();
    }
    
    /**
     * æ´æ°å°åµAI
     */
    private void updateSoldierAI(long currentTime) {
        // å¯»æ¾æè¿çæäºº
        GameUnit nearestEnemy = findNearestEnemy();
        
        if (nearestEnemy != null) {
            float distance = getPosition().distanceTo(nearestEnemy.getPosition());
            
            // å¦æå¨æ»å»èå´åï¼æ»å?
            if (distance <= attackRange) {
                attack(nearestEnemy, currentTime);
            } else {
                // å¦ååæäººç§»å?
                moveToward(nearestEnemy.getPosition());
            }
        } else {
            // æ²¡ææäººï¼æ²¿çåµçº¿åè¿
            moveAlongLane();
        }
    }
    
    /**
     * æ´æ°éæªAI
     */
    private void updateMonsterAI(long currentTime) {
        // å¦ææ²¡ææ»å»ç®æ ï¼å¯»æ¾èå´åçæäº?
        if (attackTarget == null || attackTarget.isDead()) {
            attackTarget = findEnemyInRange(attackRange);
        }
        
        // å¦æææ»å»ç®æ ï¼æ»å»
        if (attackTarget != null) {
            attack(attackTarget, currentTime);
        }
    }
    
    /**
     * æ´æ°å»ºç­AI
     */
    private void updateBuildingAI(long currentTime) {
        // å¦ææ²¡ææ»å»ç®æ ï¼å¯»æ¾èå´åçæäº?
        if (attackTarget == null || attackTarget.isDead()) {
            attackTarget = findEnemyInRange(attackRange);
        }
        
        // å¦æææ»å»ç®æ ï¼æ»å»
        if (attackTarget != null) {
            attack(attackTarget, currentTime);
        }
    }
    
    /**
     * å¯»æ¾æè¿çæäºº
     */
    private GameUnit findNearestEnemy() {
        GameUnit nearestEnemy = null;
        float minDistance = Float.MAX_VALUE;
        
        for (GameUnit unit : battle.getGameObjectMap().values()) {
            if (unit == this || unit.isDead() || unit.getCamp() == this.camp) {
                continue;
            }
            
            float distance = getPosition().distanceTo(unit.getPosition());
            if (distance < minDistance) {
                minDistance = distance;
                nearestEnemy = unit;
            }
        }
        
        return nearestEnemy;
    }
    
    /**
     * å¯»æ¾æ»å»èå´åçæäºº
     */
    private GameUnit findEnemyInRange(float range) {
        for (GameUnit unit : battle.getGameObjectMap().values()) {
            if (unit == this || unit.isDead() || unit.getCamp() == this.camp) {
                continue;
            }
            
            float distance = getPosition().distanceTo(unit.getPosition());
            if (distance <= range) {
                return unit;
            }
        }
        return null;
    }
    
    /**
     * åç®æ ç§»å?
     */
    private void moveToward(Vector3D targetPos) {
        if (moveSpeed <= 0) {
            return;
        }
        
        Vector3D direction = targetPos.subtract(getPosition()).normalize();
        beginMove(direction, true);
    }
    
    /**
     * æ²¿çåµçº¿ç§»å¨
     */
    private void moveAlongLane() {
        if (moveSpeed <= 0) {
            return;
        }
        
        // æ ¹æ®éµè¥ç¡®å®åè¿æ¹å
        Vector3D direction;
        if (camp == UnitCamp.TEAM_1) {
            direction = new Vector3D(1, 0, 0); // åå³ç§»å¨
        } else {
            direction = new Vector3D(-1, 0, 0); // åå·¦ç§»å¨
        }
        
        beginMove(direction, true);
    }
    
    /**
     * æ»å»ç®æ 
     */
    private void attack(GameUnit target, long currentTime) {
        // æ£æ¥æ»å»é´é?
        if (currentTime - lastAttackTime < attackInterval) {
            return;
        }
        
        // æ§è¡æ»å»
        int damage = getFPData(EffectType.ATTACK_POWER);
        int[] finalDamage = new int[1];
        target.applyHurt(this, damage, EffectType.PHYSICAL_DAMAGE, finalDamage, true, false);
        
        // æ´æ°æ»å»æ¶é´
        lastAttackTime = currentTime;
        
        // åéæ»å»æ¶æ?
        sendAttackMessageToClient(target, finalDamage[0]);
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
    public boolean isNPC() {
        return true;
    }
    
    @Override
    public boolean isNPC_Building() {
        return npcType == NPCType.BUILDING;
    }
    
    @Override
    public boolean isSoldier() {
        return isSoldier;
    }
    
    @Override
    public boolean isWildNPC() {
        return isWildMonster;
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
        if (npcType == NPCType.BUILDING) {
            return 100; // å»ºç­ç¢°æåå¾å¤?
        } else {
            return 30; // å¶ä»NPCç¢°æåå¾
        }
    }
    
    @Override
    public int beginDead(boolean notifyGC, GameUnit reasonGO) {
        setMoveState(MoveState.DEAD);
        
        // åéæ­»äº¡æ¶æ?
        sendDeathMessageToClient(reasonGO);
        
        // å¦ææ¯éæªï¼ç»äºå¥å±
        if (isWildMonster && reasonGO instanceof Hero) {
            Hero killer = (Hero) reasonGO;
            giveRewards(killer);
        }
        
        // å¦ææ¯ä¸»å»ºç­ï¼è§¦åæ¸¸æç»ææ¡ä»?
        if (isMainBuilding) {
            battle.checkGameEnd();
        }
        
        return 0;
    }
    
    /**
     * æ­»äº¡å¤ç
     */
    public int die(GameUnit reasonGO) {
        setMoveState(MoveState.DEAD);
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
    
    /**
     * ç»äºå¥å±
     */
    private void giveRewards(Hero killer) {
        // éå¸åç»éªå¥å?
        int goldReward = 50;
        int expReward = 100;
        
        killer.setGold(killer.getGold() + goldReward);
        killer.setExperience(killer.getExperience() + expReward);
        
        // æ£æ¥æ¯å¦åçº?
        int requiredExp = killer.getLevel() * 200; // åè®¾æ¯çº§éè¦?00ç»éª
        if (killer.getExperience() >= requiredExp) {
            killer.levelUp();
        }
        
        sendRewardToClient(killer, goldReward, expReward);
    }
    
    // åéæ¶æ¯å°å®¢æ·ç«¯çæ¹æ³
    private void sendAttackMessageToClient(GameUnit target, int damage) {
        // å®ç°åéæ»å»æ¶æ¯å°å®¢æ·ç«?
    }
    
    private void sendDeathMessageToClient(GameUnit killer) {
        // å®ç°åéæ­»äº¡æ¶æ¯å°å®¢æ·ç«?
    }
    
    private void sendRewardToClient(Hero killer, int gold, int exp) {
        // å®ç°åéå¥å±æ¶æ¯å°å®¢æ·ç«?
    }
    
    // å¶ä»å¿é¡»å®ç°çæ½è±¡æ¹æ³?
    @Override
    protected void sendMoveStateToClient() {
        // å®ç°åéç§»å¨ç¶æå°å®¢æ·ç«?
    }
    
    @Override
    protected void sendSkillStateToClient(Skill skill, SkillState state) {
        // å®ç°åéæè½ç¶æå°å®¢æ·ç«?
    }
    
    @Override
    protected void sendControlStateToClient(boolean isControlled, GameUnit reasonGO) {
        // å®ç°åéæ§å¶ç¶æå°å®¢æ·ç«?
    }
    
    @Override
    protected void sendHpChangeToClient(GameUnit reasonGO, HpMpChangeReason reason, int changeValue) {
        // å®ç°åéè¡éååå°å®¢æ·ç«?
    }
    
    @Override
    protected void sendMpChangeToClient(GameUnit reasonGO, HpMpChangeReason reason, int changeValue) {
        // å®ç°åéé­æ³å¼ååå°å®¢æ·ç«?
    }
    
    @Override
    protected void sendBuffAddToClient(Buff buff) {
        // å®ç°åéBuffæ·»å å°å®¢æ·ç«¯
    }
    
    @Override
    protected void sendBuffRemoveToClient(int buffProjectId) {
        // å®ç°åéBuffç§»é¤å°å®¢æ·ç«¯
    }
    
    // Getters and Setters
    public boolean isMainBuilding() {
        return isMainBuilding;
    }
    
    public void setMainBuilding(boolean mainBuilding) {
        isMainBuilding = mainBuilding;
    }
    
    public NPCType getNpcType() {
        return npcType;
    }
    
    public void setNpcType(NPCType npcType) {
        this.npcType = npcType;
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
    
    @Override
    public int getSightPosX() {
        return (int) getPosition().x;
    }
    
    @Override
    public int getSightPosY() {
        return (int) getPosition().z;
    }
}

/**
 * NPCç±»åæä¸¾
 */
enum NPCType {
    SOLDIER(1, "å°åµ"),
    WILD_MONSTER(2, "éæ?),
    BUILDING(3, "å»ºç­"),
    NEUTRAL(4, "ä¸­ç«");
    
    private final int value;
    private final String description;
    
    NPCType(int value, String description) {
        this.value = value;
        this.description = description;
    }
    
    public int getValue() {
        return value;
    }
    
    public String getDescription() {
        return description;
    }
    
    public static NPCType fromValue(int value) {
        for (NPCType type : values()) {
            if (type.value == value) {
                return type;
            }
        }
        return NEUTRAL; // é»è®¤ä¸­ç«
    }
}
