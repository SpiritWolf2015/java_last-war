package com.gzc.just.play.last.war.sceneserver.skill;

import com.gzc.just.play.last.war.sceneserver.config.EffectConfig;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Vector3;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.effect.DamageEffect;
import com.gzc.just.play.last.war.sceneserver.effect.HealEffect;
import com.gzc.just.play.last.war.sceneserver.effect.BuffEffect;
import com.gzc.just.play.last.war.sceneserver.effect.DebuffEffect;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;

/**
 * 技能效果工厂类
 * 
 * 根据效果配置创建对应的效果实例
 * 
 * @author AI Assistant
 * @version 1.0.0
 * @since 2025-01-07
 */
public class SkillEffectFactory {
    
    private static final Logger log = LoggerFactory.getLogger(SkillEffectFactory.class);
    
    /**
     * 创建技能效果
     */
    public static SkillEffect createEffect(EffectConfig config, GameUnit caster, 
                                         List<GameUnit> targets, long currentTime) {
        if (config == null || caster == null || targets == null) {
            return null;
        }
        
        try {
            switch (config.getEffectType()) {
                case DAMAGE:
                    return new DamageEffect(config, caster, targets, currentTime);
                    
                case HEAL:
                    return new HealEffect(config, caster, targets, currentTime);
                    
                case BUFF:
                    return new BuffEffect(config, caster, targets, currentTime);
                    
                case DEBUFF:
                    return new DebuffEffect(config, caster, targets, currentTime);
                    
                case CONTROL:
                    // TODO: 实现控制效果
                    log.warn("控制效果暂未实现: {}", config.getEffectName());
                    return null;
                    
                case SUMMON:
                    // TODO: 实现召唤效果
                    log.warn("召唤效果暂未实现: {}", config.getEffectName());
                    return null;
                    
                case TELEPORT:
                    // 对齐 C++ CSSSkillEffect_Move 的“瞬移/回城”等分支的最小闭环：
                    // - SELF：按当前朝向前移 baseValue（或 range）距离
                    // - 非 SELF：将目标瞬移到施法者当前位置（可用于拉拽/牵引的最小验证）
                    return new SkillEffect(config, caster, targets, currentTime) {
                        @Override
                        protected void onBegin() {
                            try {
                                float distance = config.getBaseValue();
                                if (distance <= 0) {
                                    distance = config.getRange();
                                }
                                if (distance < 0) {
                                    distance = 0;
                                }

                                if (config.getTargetType() == EffectConfig.TargetType.SELF) {
                                    Position dst = computeForwardDestination(caster, distance);
                                    teleportUnit(caster, dst);
                                } else {
                                    Position casterPos = caster.getPosition();
                                    Position dst = new Position(casterPos.getX(), casterPos.getY(), casterPos.getZ());
                                    for (GameUnit target : targets) {
                                        if (target == null || target.isDead()) {
                                            continue;
                                        }
                                        teleportUnit(target, dst);
                                    }
                                }

                            } catch (Exception e) {
                                log.error("TELEPORT effect failed: effectId={}, effectName={}, caster={}",
                                        config.getEffectId(), config.getEffectName(), caster.getObjectId(), e);
                            }
                        }

                        @Override
                        protected boolean onUpdate(long currentTime, int tickSpan) {
                            // 瞬时效果：begin 即完成
                            return true;
                        }

                        @Override
                        protected void onEnd() {
                            // no-op
                        }

                        private void teleportUnit(GameUnit unit, Position dst) {
                            if (unit == null || dst == null) {
                                return;
                            }
                            unit.setPosition(dst);
                            unit.stopMove();
                        }

                        private Position computeForwardDestination(GameUnit unit, float distance) {
                            Position cur = unit.getPosition();
                            if (distance <= 0) {
                                return cur;
                            }

                            Vector3 dir = unit.getDirection();
                            if (dir == null) {
                                dir = new Vector3(1, 0, 0);
                            }
                            double dx = dir.getX();
                            double dz = dir.getZ();
                            double len = Math.sqrt(dx * dx + dz * dz);
                            if (len < 1e-6) {
                                dx = 1;
                                dz = 0;
                                len = 1;
                            }

                            double nx = dx / len;
                            double nz = dz / len;

                            return new Position(cur.getX() + nx * distance, cur.getY(), cur.getZ() + nz * distance);
                        }
                    };
                    
                case SHIELD:
                    // TODO: 实现护盾效果
                    log.warn("护盾效果暂未实现: {}", config.getEffectName());
                    return null;
                    
                default:
                    log.warn("未知的效果类型: {}", config.getEffectType());
                    return null;
            }
        } catch (Exception e) {
            log.error("创建技能效果失败: effectId={}, effectName={}", 
                    config.getEffectId(), config.getEffectName(), e);
            return null;
        }
    }
}