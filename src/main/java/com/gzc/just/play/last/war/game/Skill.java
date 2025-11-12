package com.gzc.just.play.last.war.game;

import com.gzc.just.play.last.war.config.SkillConfig;
import com.gzc.just.play.last.war.model.Vector3D;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;

/**
 * 技能类
 * 对应C++中的CSSkill
 */
public class Skill {
    private static final Logger logger = LoggerFactory.getLogger(Skill.class);
    
    private final SkillConfig config;
    private final List<SkillEffect> effects = new ArrayList<>();
    
    private GameUnit master;
    private GameUnit target;
    private Vector3D targetPosition;
    private Vector3D direction;
    
    private SkillState state = SkillState.FREE;
    private long stateStartTime;
    private long cooldownStartTime;
    private long cooldownEndTime;
    
    private boolean canCooldown = true;
    private boolean isOpen = true;
    
    public Skill(SkillConfig config, GameUnit master) {
        this.config = config;
        this.master = master;
        
        // 初始化技能效果
        initEffects();
    }
    
    /**
     * 初始化技能效果
     */
    private void initEffects() {
        // 这里应该从配置中加载技能效果
        // 为了简化，我们创建一个默认效果
        SkillEffect damageEffect = new SkillEffect(1, null, null, null, null, null);
        effects.add(damageEffect);
    }
    
    /**
     * 使用技能
     */
    public boolean use(GameUnit master, Vector3D targetPos, GameUnit targetUnit) {
        if (!canUse()) {
            return false;
        }
        
        this.master = master;
        this.targetPosition = targetPos;
        this.target = targetUnit;
        
        // 设置技能方向
        if (targetUnit != null) {
            this.direction = targetUnit.getPosition().subtract(master.getPosition()).normalize();
        } else if (targetPos != null) {
            this.direction = targetPos.subtract(master.getPosition()).normalize();
        }
        
        // 开始技能流程
        if (config.getPrepareTime() > 0) {
            setState(SkillState.PREPARE);
        } else if (config.getReleaseTime() > 0) {
            setState(SkillState.RELEASING);
        } else {
            executeInstantSkill();
        }
        
        return true;
    }
    
    /**
     * 技能状态更新
     */
    public void update(long currentTime) {
        switch (state) {
            case PREPARE:
                if (currentTime - stateStartTime >= config.getPrepareTime()) {
                    if (config.getReleaseTime() > 0) {
                        setState(SkillState.RELEASING);
                    } else {
                        startLastingEffects();
                    }
                }
                break;
                
            case RELEASING:
                if (currentTime - stateStartTime >= config.getReleaseTime()) {
                    startLastingEffects();
                }
                break;
                
            case LASTING:
                updateLastingEffects(currentTime);
                break;
                
            case COOLDOWN:
                if (currentTime >= cooldownEndTime) {
                    setState(SkillState.FREE);
                }
                break;
        }
    }
    
    /**
     * 执行即时技能
     */
    private void executeInstantSkill() {
        // 创建技能效果
        createSkillEffects();
        
        // 应用即时效果
        effects.forEach(effect -> {
            if (effect.isInstant()) {
                effect.start(master, target, targetPosition);
            }
        });
        
        // 启动持续效果
        startLastingEffects();
    }
    
    /**
     * 启动持续效果
     */
    private void startLastingEffects() {
        setState(SkillState.LASTING);
        effects.stream()
            .filter(effect -> !effect.isInstant())
            .forEach(effect -> effect.start(master, target, targetPosition));
        
        // 如果没有持续效果，直接进入冷却
        if (effects.stream().noneMatch(effect -> !effect.isInstant())) {
            startCooldown();
        }
    }
    
    /**
     * 更新持续效果
     */
    private void updateLastingEffects(long currentTime) {
        boolean allFinished = true;
        for (SkillEffect effect : effects) {
            if (!effect.isInstant() && effect.isActive()) {
                effect.update(currentTime);
                if (!effect.isFinished()) {
                    allFinished = false;
                }
            }
        }
        
        // 如果所有效果都结束了，进入冷却
        if (allFinished) {
            startCooldown();
        }
    }
    
    /**
     * 开始冷却
     */
    public void startCooldown() {
        if (!canCooldown) {
            return;
        }
        
        setState(SkillState.COOLDOWN);
        cooldownStartTime = System.currentTimeMillis();
        cooldownEndTime = cooldownStartTime + config.getCooldownTime();
    }
    
    /**
     * 刷新冷却
     */
    public void refreshCooldown() {
        if (state == SkillState.COOLDOWN) {
            setState(SkillState.FREE);
        }
    }
    
    /**
     * 取消技能
     */
    public boolean cancel() {
        if (state == SkillState.PREPARE || state == SkillState.RELEASING) {
            // 结束所有效果
            effects.forEach(SkillEffect::end);
            setState(SkillState.FREE);
            return true;
        }
        return false;
    }
    
    /**
     * 检查是否可以使用
     */
    public boolean canUse() {
        return state == SkillState.FREE && 
               master.getCurrentMp() >= config.getManaCost() &&
               !master.isDead() &&
               isOpen;
    }
    
    /**
     * 检查是否在冷却中
     */
    public boolean isInCooldown() {
        return state == SkillState.COOLDOWN;
    }
    
    /**
     * 检查是否有准备时间
     */
    public boolean hasPreTime() {
        return config.getPrepareTime() > 0 || config.getReleaseTime() > 0;
    }
    
    /**
     * 检查是否是即时命中技能
     */
    public boolean isImpactSkill() {
        return !hasPreTime() && config.isImpact();
    }
    
    /**
     * 检查是否是技能命中前
     */
    public boolean isBeforeHit() {
        return state.getValue() <= SkillState.RELEASING.getValue();
    }
    
    /**
     * 检查是否正在运行
     */
    public boolean isRunning() {
        return state != SkillState.FREE && state != SkillState.END;
    }
    
    /**
     * 创建技能效果
     */
    private void createSkillEffects() {
        // 这里应该根据技能配置创建效果
        // 为了简化，我们使用默认效果
    }
    
    /**
     * 设置技能状态
     */
    private void setState(SkillState newState) {
        this.state = newState;
        this.stateStartTime = System.currentTimeMillis();
        
        // 发送状态变化消息到客户端
        sendSkillStateToClient();
    }
    
    /**
     * 发送技能状态到客户端
     */
    private void sendSkillStateToClient() {
        // 实现发送技能状态到客户端
        if (master instanceof Hero) {
            ((Hero) master).sendSkillStateToClient(this, state);
        }
    }
    
    // Getters and Setters
    public SkillConfig getConfig() {
        return config;
    }
    
    public GameUnit getMaster() {
        return master;
    }
    
    public GameUnit getTarget() {
        return target;
    }
    
    public void setTarget(GameUnit target) {
        this.target = target;
    }
    
    public Vector3D getTargetPosition() {
        return targetPosition;
    }
    
    public void setTargetPosition(Vector3D targetPosition) {
        this.targetPosition = targetPosition;
    }
    
    public Vector3D getDirection() {
        return direction;
    }
    
    public SkillState getState() {
        return state;
    }
    
    public long getStateStartTime() {
        return stateStartTime;
    }
    
    public long getCooldownStartTime() {
        return cooldownStartTime;
    }
    
    public long getCooldownEndTime() {
        return cooldownEndTime;
    }
    
    public boolean isCanCooldown() {
        return canCooldown;
    }
    
    public void setCanCooldown(boolean canCooldown) {
        this.canCooldown = canCooldown;
    }
    
    public boolean isOpen() {
        return isOpen;
    }
    
    public void setOpen(boolean open) {
        isOpen = open;
    }
    
    public int getId() {
        return config.getId();
    }
    
    public String getName() {
        return config.getName();
    }
    
    public long getPrepareTime() {
        return config.getPrepareTime();
    }
    
    public long getReleaseTime() {
        return config.getReleaseTime();
    }
    
    public long getLastingTime() {
        return config.getLastingTime();
    }
    
    public int getManaCost() {
        return config.getManaCost();
    }
    
    public int getRange() {
        return config.getRange();
    }
    
    public long getCooldownTime() {
        return config.getCooldownTime();
    }
}