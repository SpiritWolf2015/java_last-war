package com.gzc.just.play.last.war.sceneserver.skill;

import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.config.EffectConfig;
import com.gzc.just.play.last.war.sceneserver.effect.BuffEffect;
import com.gzc.just.play.last.war.sceneserver.effect.DamageEffect;
import com.gzc.just.play.last.war.sceneserver.effect.DebuffEffect;
import com.gzc.just.play.last.war.sceneserver.effect.HealEffect;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Vector3;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.NPC;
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
            int delayMs = Math.max(0, config.getTriggerDelay());
            if (delayMs > 0) {
                // Fly/弹道/延迟命中：使用 triggerDelay 统一处理，确保 DOT/HOT 的 startTime 从“真正触发时刻”开始。
                return new DelayedSkillEffect(config, caster, targets, currentTime, delayMs);
            }

            return createEffectInternal(config, caster, targets, currentTime);

        } catch (Exception e) {
            log.error("创建技能效果失败: effectId={}, effectName={}",
                    config.getEffectId(), config.getEffectName(), e);
            return null;
        }
    }

    /**
     * 创建“立即触发”的效果实例（不处理 triggerDelay）。
     */
    private static SkillEffect createEffectInternal(EffectConfig config, GameUnit caster,
                                                   List<GameUnit> targets, long currentTime) {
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
                // 当前阶段控制统一走 DebuffEffect 的 applyControlEffects；这里保持占位。
                log.warn("控制效果暂未实现(请使用 DEBUFF + effectName 关键字匹配): {}", config.getEffectName());
                return null;

            case PURIFY:
                // Purify/净化：驱散 Buff 或 Debuff。
                // 约定：baseValue > 0 代表驱散负面（Debuff）；baseValue < 0 代表驱散正面（Buff）；abs(baseValue) 为最大驱散数量(<=0 代表全部)。
                return new SkillEffect(config, caster, targets, currentTime) {
                    @Override
                    protected void onBegin() {
                        boolean positive = config.getBaseValue() < 0; // true=驱散Buff，false=驱散Debuff
                        int maxCount = Math.abs(Math.round(config.getBaseValue()));
                        if (maxCount <= 0) {
                            maxCount = Integer.MAX_VALUE;
                        }

                        for (GameUnit t : targets) {
                            if (t == null || t.isDead()) {
                                continue;
                            }
                            if (!isTargetAllowed(config, caster, t)) {
                                continue;
                            }
                            if (t.getBuffManager() == null) {
                                continue;
                            }
                            int removed = t.getBuffManager().dispelBuffs(positive, maxCount);
                            if (removed > 0 && log.isDebugEnabled()) {
                                log.debug("PURIFY: caster={} target={} positive={} removed={} effectId={} name={}",
                                        caster.getObjectId(), t.getObjectId(), positive, removed,
                                        config.getEffectId(), config.getEffectName());
                            }
                        }
                    }

                    @Override
                    protected boolean onUpdate(long currentTime, int tickSpan) {
                        return true;
                    }

                    @Override
                    protected void onEnd() {
                        // no-op
                    }
                };

            case SUMMON:
                // Summon/召唤：在同一 BattleSession 内创建 NPC 并注册到战斗世界。
                return new SkillEffect(config, caster, targets, currentTime) {
                    @Override
                    protected void onBegin() {
                        BattleSession session = BattleSession.getSessionByUnitId(caster.getObjectId());
                        if (session == null) {
                            log.warn("SUMMON skipped (no session): caster={} effectId={} name={}",
                                    caster.getObjectId(), config.getEffectId(), config.getEffectName());
                            return;
                        }

                        int npcTypeId = Math.max(1, Math.round(config.getBaseValue()));
                        int count = Math.max(1, config.getMaxTargets());

                        Position cpos = caster.getPosition();
                        Vector3 cdir = caster.getDirection();

                        for (int i = 0; i < count; i++) {
                            long objGuid = session.nextSummonObjGuid();
                            if (objGuid <= 0) {
                                continue;
                            }

                            NPC npc = new NPC(
                                    objGuid,
                                    npcTypeId,
                                    (config.getEffectName() != null ? config.getEffectName() : "Summon") + "_" + npcTypeId,
                                    caster.getCamp(),
                                    200,
                                    0,
                                    20,
                                    5,
                                    4
                            ) {
                                @Override
                                protected void processAI(long currentTime, long deltaTime) {
                                    // 当前阶段：召唤物只需要作为可被选中的单位存在（后续接入 AI/技能）。
                                }
                            };

                            npc.setMasterGuid(caster.getObjectId());
                            if (cdir != null) {
                                npc.setDirection(cdir);
                            }

                            // 简单环形散开，避免重叠（距离单位同 GameUnit 的坐标系）。
                            double angle = Math.random() * Math.PI * 2.0;
                            double dist = 1.2 + (i * 0.4);
                            Position npos = new Position(
                                    cpos.getX() + Math.cos(angle) * dist,
                                    cpos.getY(),
                                    cpos.getZ() + Math.sin(angle) * dist
                            );
                            npc.setPosition(npos);

                            session.registerUnit(npc);
                        }
                    }

                    @Override
                    protected boolean onUpdate(long currentTime, int tickSpan) {
                        return true;
                    }

                    @Override
                    protected void onEnd() {
                        // no-op
                    }
                };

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
    }

    private static boolean isTargetAllowed(EffectConfig cfg, GameUnit caster, GameUnit target) {
        if (cfg == null || caster == null || target == null) {
            return false;
        }
        switch (cfg.getTargetType()) {
            case ENEMY:
                return caster.isEnemy(target);
            case ALLY:
                return caster.isAlly(target);
            case SELF:
                return caster == target;
            case ALL:
                return true;
            default:
                return false;
        }
    }

    /**
     * 延迟触发包装：用 triggerDelay 做统一的“飞行/延迟命中”实现。
     */
    private static final class DelayedSkillEffect extends SkillEffect {
        private final int delayMs;
        private SkillEffect inner;
        private boolean triggered;

        private DelayedSkillEffect(EffectConfig config, GameUnit caster, List<GameUnit> targets, long startTime, int delayMs) {
            super(config, caster, targets, startTime);
            this.delayMs = delayMs;
        }

        @Override
        protected void onBegin() {
            // 延迟到点后再创建/触发 inner
        }

        @Override
        protected boolean onUpdate(long currentTime, int tickSpan) {
            if (!triggered) {
                if (currentTime - startTime < delayMs) {
                    return false;
                }
                triggered = true;

                inner = createEffectInternal(config, caster, targets, currentTime);
                if (inner == null) {
                    return true;
                }
                inner.begin();
            }

            if (inner == null) {
                return true;
            }

            boolean shouldRemove = inner.update(currentTime, tickSpan);
            if (shouldRemove) {
                inner.end();
            }
            return shouldRemove;
        }

        @Override
        protected void onEnd() {
            if (inner != null) {
                try {
                    inner.end();
                } catch (Exception ignore) {
                    // no-op
                }
            }
        }
    }
}
