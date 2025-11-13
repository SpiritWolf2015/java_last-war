package com.gzc.just.play.last.war.game;

import com.gzc.just.play.last.war.config.BattleConfigManager;
import com.gzc.just.play.last.war.config.BuffConfig;
import com.gzc.just.play.last.war.constants.GameConstants;
import com.gzc.just.play.last.war.manager.Battle;
import com.gzc.just.play.last.war.manager.BattleManager;
import com.gzc.just.play.last.war.manager.UnitParameterManager;
import com.gzc.just.play.last.war.model.Vector3D;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * æ¸¸æåä½åºç±»
 * å¯¹åºC++ä¸­çCSSGameUnit
 */
public abstract class GameUnit extends GameObject implements SightLight, SightObject, MoveObject {
    protected final UnitParameterManager parameterManager;
    protected final List<Buff> buffs = new ArrayList<>();
    protected final Map<PassiveSkillType, List<PassiveSkill>> passiveSkills = new ConcurrentHashMap<>();
    
    protected UnitCamp camp;
    protected MoveState moveState = MoveState.FREE;
    protected float sightDistance = 1000.0f; // é»è®¤è§éè·ç¦»
    
    // ç§»å¨ç¸å³
    protected boolean ifActiveMove = true;
    protected int moveEffectId = 0;
    
    // åå¤ç¸å³
    protected int lastRecHp;
    protected int lastShouldRecHp;
    protected int lastRecMp;
    protected int lastShouldRecMp;
    protected long recoverTickCounter = 0;
    protected long lastRecoverTime = 0;
    
    // å¿«éæ°ç»ID
    protected int fastArrayId;
    protected Battle battle;

    public GameUnit(long guid, UnitCamp camp, int objectId, long masterGuid, Battle battle, BattleManager battleManager) {
        super(guid, objectId, masterGuid);
        this.camp = camp;
        this.parameterManager = new UnitParameterManager();
        this.battle = battle;
    }
    
    /**
     * å¿è·³æ´æ°
     */
    @Override
    public abstract void update(long currentTime, long deltaTime);
    
    /**
     * æ£æ¥æ­»äº¡ç¶æ?
     */
    protected abstract void checkDeadState();
    
    /**
     * è·åè§éè·ç¦»
     */
    public abstract float getSight();
    
    /**
     * å¯»æ¾æäºº
     */
    public GameUnit lookForEnemy(GameUnit oldEnemy) {
        return null; // é»è®¤å®ç°ï¼å­ç±»å¯éå
    }
    
    /**
     * æ£æ¥æ¯å¦ä¸ºNPC
     */
    public boolean isNPC() {
        return false;
    }
    
    /**
     * æ£æ¥æ¯å¦ä¸ºNPCå»ºç­
     */
    public boolean isNPC_Building() {
        return false;
    }
    
    /**
     * æ£æ¥æ¯å¦ä¸ºå°åµ
     */
    public boolean isSoldier() {
        return false;
    }
    
    /**
     * æ£æ¥æ¯å¦ä¸ºéæ?
     */
    public boolean isWildNPC() {
        return false;
    }
    
    /**
     * æ£æ¥æ¯å¦ä¸ºè±é
     */
    public boolean isHero() {
        return false;
    }
    
    /**
     * è·åé»è®¤ç¢°æç»ID
     */
    public byte getDefaultImpactGroupId() {
        return 0;
    }
    
    /**
     * è½¬æ¢ä¸ºNPC
     */
    public NPC tryCastToNPC() {
        if (isNPC()) {
            return (NPC) this;
        }
        return null;
    }
    
    /**
     * è½¬æ¢ä¸ºè±é?
     */
    public Hero tryCastToHero() {
        if (isHero()) {
            return (Hero) this;
        }
        return null;
    }
    
    // ç§»å¨ç¸å³æ¹æ³
    /**
     * å¼å§ç§»å?
     */
    public int beginMove(Vector3D dir, boolean notifyGC) {
        this.direction = dir.normalize();
        this.moveState = MoveState.RUNNING;
        if (notifyGC) {
            sendMoveStateToClient();
        }
        return 0;
    }
    
    /**
     * å¼å§ç©ºé²ç¶æ?
     */
    public int beginFree(boolean notifyGC) {
        this.moveState = MoveState.FREE;
        if (notifyGC) {
            sendMoveStateToClient();
        }
        return 0;
    }
    
    /**
     * å¼å§åå¤æè?
     */
    public int beginPrepareSkill(Skill skill, Vector3D dir, boolean notifyGC) {
        this.direction = dir.normalize();
        this.moveState = MoveState.PREPARE_SKILL;
        if (notifyGC) {
            sendSkillStateToClient(skill, SkillState.PREPARE);
        }
        return 0;
    }
    
    /**
     * å¼å§éæ¾æè?
     */
    public int beginReleaseSkill(Skill skill, Vector3D dir, boolean notifyGC) {
        this.direction = dir.normalize();
        this.moveState = MoveState.RELEASING_SKILL;
        if (notifyGC) {
            sendSkillStateToClient(skill, SkillState.RELEASING);
        }
        return 0;
    }
    
    /**
     * å¼å§ä½¿ç¨æè?
     */
    public int beginUsingSkill(Skill skill, Vector3D dir, boolean notifyGC) {
        this.direction = dir.normalize();
        this.moveState = MoveState.USING_SKILL;
        if (notifyGC) {
            sendSkillStateToClient(skill, SkillState.USING);
        }
        return 0;
    }
    
    /**
     * å¼å§æç»­æè?
     */
    public int beginLastingSkill(Skill skill, Vector3D dir, boolean notifyGC) {
        this.direction = dir.normalize();
        this.moveState = MoveState.LASTING_SKILL;
        if (notifyGC) {
            sendSkillStateToClient(skill, SkillState.LASTING);
        }
        return 0;
    }
    
    /**
     * å¼å§æ­»äº?
     */
    public abstract int beginDead(boolean notifyGC, GameUnit reasonGO);
    
    /**
     * å¼å§è¢«æ§å¶
     */
    public int beginControlled(boolean notifyGC, GameUnit reasonGO) {
        this.moveState = MoveState.CONTROLLED;
        if (notifyGC) {
            sendControlStateToClient(true, reasonGO);
        }
        return 0;
    }
    
    /**
     * ç»æè¢«æ§å?
     */
    public int endControlled(boolean notifyGC, GameUnit reasonGO) {
        this.moveState = MoveState.FREE;
        if (notifyGC) {
            sendControlStateToClient(false, reasonGO);
        }
        return 0;
    }
    
    /**
     * å¼å§å¤æ´?
     */
    public int beginReliving(boolean notifyGC, GameUnit reasonGO) {
        // å­ç±»å®ç°å·ä½é»è¾
        return 0;
    }
    
    /**
     * ç»æå¤æ´»
     */
    public int endReliving(boolean notifyGC, GameUnit reasonGO) {
        // å­ç±»å®ç°å·ä½é»è¾
        return 0;
    }
    
    // è¡éåé­æ³å¼ç¸å?
    /**
     * è·åå½åè¡é?
     */
    public int getCurrentHp() {
        return getFPData(EffectType.CUR_HP);
    }
    
    /**
     * è·åå½åé­æ³å?
     */
    public int getCurrentMp() {
        return getFPData(EffectType.CUR_MP);
    }
    
    /**
     * æ¹åè¡é?
     */
    public abstract int changeCurHp(GameUnit reasonGO, HpMpChangeReason reason, int changeValue, int skillId, EffectType effectType);
    
    /**
     * æ¹åé­æ³å?
     */
    public int changeCurMp(GameUnit reasonGO, HpMpChangeReason reason, int changeValue) {
        int newMp = Math.max(0, Math.min(getMaxMp(), getCurrentMp() + changeValue));
        int actualChange = newMp - getCurrentMp();
        
        if (actualChange != 0) {
            setFPData(EffectType.CUR_MP, newMp);
            sendMpChangeToClient(reasonGO, reason, actualChange);
        }
        
        return 0;
    }
    
    /**
     * æ¢å¤æ»¡è¡
     */
    public int fullHp() {
        int maxHp = getMaxHp();
        setFPData(EffectType.CUR_HP, maxHp);
        sendHpChangeToClient(this, HpMpChangeReason.RECOVER, maxHp - getCurrentHp());
        return 0;
    }
    
    /**
     * æ¢å¤æ»¡è
     */
    public int fullMp() {
        int maxMp = getMaxMp();
        setFPData(EffectType.CUR_MP, maxMp);
        sendMpChangeToClient(this, HpMpChangeReason.RECOVER, maxMp - getCurrentMp());
        return 0;
    }
    
    // Buffç³»ç»
    /**
     * æ£æ¥æ¯å¦å¯ä»¥æ·»å Buff
     */
    public boolean canAddBuff() {
        return buffs.size() < GameConstants.MAX_BUFFS;
    }
    
    /**
     * æ·»å Buff
     */
    public int addBuff(int buffTypeId) {
        if (!canAddBuff()) {
            return -1; // Buffæ°éå·²è¾¾ä¸é
        }
        
        BuffConfig config = BattleConfigManager.getBuffConfig(buffTypeId);
        if (config == null) {
            return -1; // Bufféç½®ä¸å­å?
        }
        
        Buff buff = new Buff(config, this);
        buffs.add(buff);
        buff.start();
        
        sendBuffAddToClient(buff);
        return 0;
    }
    
    /**
     * ç§»é¤Buff
     */
    public int removeBuff(int buffProjectId) {
        for (int i = 0; i < buffs.size(); i++) {
            Buff buff = buffs.get(i);
            if (buff.getProjectId() == buffProjectId) {
                buff.end();
                buffs.remove(i);
                sendBuffRemoveToClient(buffProjectId);
                return 0;
            }
        }
        return -1; // æªæ¾å°æå®Buff
    }
    
    // ç§»å¨ææç¸å³
    /**
     * è®¾ç½®ç§»å¨ææ
     */
    public void setMoveEffect(int moveId, boolean activeMove) {
        this.moveEffectId = moveId;
        this.ifActiveMove = activeMove;
    }
    
    /**
     * æ£æ¥æ¯å¦è¢«å¼ºå¶ç§»å¨
     */
    public boolean isForceMoved() {
        return !ifActiveMove && moveEffectId != 0;
    }
    
    /**
     * ç§»é¤ç§»å¨ææ
     */
    public void removeMoveEffect(int moveId) {
        if (this.moveEffectId == moveId) {
            this.moveEffectId = 0;
            this.ifActiveMove = true;
        }
    }
    
    // è¢«å¨æè½ç¸å?
    /**
     * æ·»å è¢«å¨æè?
     */
    public int addPassiveSkill(PassiveSkillType type, int uniqueId) {
        passiveSkills.computeIfAbsent(type, k -> new ArrayList<>()).add(new PassiveSkill(uniqueId));
        return 0;
    }
    
    /**
     * ç§»é¤è¢«å¨æè?
     */
    public int removePassiveSkill(PassiveSkillType type, int uniqueId) {
        List<PassiveSkill> skills = passiveSkills.get(type);
        if (skills != null) {
            skills.removeIf(skill -> skill.getUniqueId() == uniqueId);
            if (skills.isEmpty()) {
                passiveSkills.remove(type);
            }
        }
        return 0;
    }
    
    /**
     * è·åæå®ç±»åçè¢«å¨æè½åè¡?
     */
    public List<PassiveSkill> getPassiveSkillList(PassiveSkillType type) {
        return passiveSkills.getOrDefault(type, new ArrayList<>());
    }
    
    // åä¼¤ç¸å³
    /**
     * åºç¨ä¼¤å®³
     */
    public int applyHurt(GameUnit enemyGO, int hurtValue, EffectType hurtType, int[] finalHurtValue, boolean isNormalAttack, boolean isBlast) {
        int actualHurt = calculateActualHurt(hurtValue, hurtType, isNormalAttack, isBlast);
        finalHurtValue[0] = actualHurt;
        
        changeCurHp(enemyGO, HpMpChangeReason.HURT, -actualHurt, 0, hurtType);
        
        return 0;
    }
    
    /**
     * è®¡ç®å®éä¼¤å®³
     */
    protected int calculateActualHurt(int baseHurt, EffectType hurtType, boolean isNormalAttack, boolean isBlast) {
        // è¿éå¯ä»¥å®ç°ä¼¤å®³è®¡ç®é»è¾
        return baseHurt;
    }
    
    // è¾å©æ¹æ³
    /**
     * è·ååæ°å?
     */
    public int getFPData(EffectType type) {
        return parameterManager.getParameter(type);
    }
    
    /**
     * è®¾ç½®åæ°å?
     */
    public void setFPData(EffectType type, int value) {
        parameterManager.setParameter(type, value);
    }
    
    /**
     * æ¹ååæ°å?
     */
    public int changeFPData(EffectType type, int changeNum, int percent, boolean ifAdd, int uniqueId) {
        int currentValue = getFPData(type);
        int newValue;
        
        if (ifAdd) {
            newValue = currentValue + changeNum + (currentValue * percent / 100);
        } else {
            newValue = currentValue - changeNum - (currentValue * percent / 100);
        }
        
        setFPData(type, newValue);
        return 0;
    }
    
    // æ£æ¥æ¹æ³?
    /**
     * æ£æ¥æ¯å¦æ­»äº?
     */
    public boolean isDead() {
        return moveState == MoveState.DEAD || isExpired();
    }
    
    /**
     * è·åä»æ¨ç­çº§
     */
    public HateLevel getHateLevel(GameUnit go) {
        // å®ç°ä»æ¨è®¡ç®é»è¾
        return HateLevel.NONE;
    }
    
    /**
     * è·åå½åç§»å¨éåº¦
     */
    public int getCurrentMoveSpeed() {
        // åºç¡éåº¦å¯è½åå°Buff/æè½å½±å?
        return getFPData(EffectType.MOVE_SPEED);
    }
    
    // æ½è±¡æ¹æ³
    /**
     * è·åæå¤§è¡é?
     */
    public abstract int getMaxHp();
    
    /**
     * è·åæå¤§é­æ³å?
     */
    public abstract int getMaxMp();
    
    /**
     * è·åç¢°æåå¾
     */
    public abstract int getCollideRadius();
    
    // æ¶æ¯åéæ¹æ³?
    /**
     * åéç§»å¨ç¶æå°å®¢æ·ç«?
     */
    protected abstract void sendMoveStateToClient();
    
    /**
     * åéæè½ç¶æå°å®¢æ·ç«?
     */
    protected abstract void sendSkillStateToClient(Skill skill, SkillState state);
    
    /**
     * åéæ§å¶ç¶æå°å®¢æ·ç«?
     */
    protected abstract void sendControlStateToClient(boolean isControlled, GameUnit reasonGO);
    
    /**
     * åéè¡éååå°å®¢æ·ç«?
     */
    protected abstract void sendHpChangeToClient(GameUnit reasonGO, HpMpChangeReason reason, int changeValue);
    
    /**
     * åéé­æ³å¼ååå°å®¢æ·ç«?
     */
    protected abstract void sendMpChangeToClient(GameUnit reasonGO, HpMpChangeReason reason, int changeValue);
    
    /**
     * åéBuffæ·»å å°å®¢æ·ç«¯
     */
    protected abstract void sendBuffAddToClient(Buff buff);
    
    /**
     * åéBuffç§»é¤å°å®¢æ·ç«¯
     */
    protected abstract void sendBuffRemoveToClient(int buffProjectId);
    
    // MoveState getteråsetter
    public MoveState getMoveState() {
        return moveState;
    }
    
    public void setMoveState(MoveState moveState) {
        this.moveState = moveState;
    }
    
    // Camp getteråsetter
    public UnitCamp getCamp() {
        return camp;
    }
    
    public void setCamp(UnitCamp camp) {
        this.camp = camp;
    }
    
    // SightObjectæ¥å£å®ç°
    @Override
    public int getSightPosX() {
        return (int) getPosition().x;
    }
    
    @Override
    public int getSightPosY() {
        return (int) getPosition().z;
    }
    
    // SightLightæ¥å£å®ç°
    @Override
    public float getSightX() {
        return getPosition().x;
    }
    
    @Override
    public float getSightY() {
        return getPosition().z;
    }
    
    // fastArrayId getteråsetter
    public int getFastArrayId() {
        return fastArrayId;
    }
    
    public void setFastArrayId(int fastArrayId) {
        this.fastArrayId = fastArrayId;
    }
}
