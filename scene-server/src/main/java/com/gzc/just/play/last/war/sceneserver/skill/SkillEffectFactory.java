package com.gzc.just.play.last.war.sceneserver.skill;

import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.attribute.AttributeCalculator;

import com.gzc.just.play.last.war.sceneserver.config.EffectConfig;
import com.gzc.just.play.last.war.sceneserver.effect.DamageEffect;
import com.gzc.just.play.last.war.sceneserver.effect.HealEffect;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Vector3;
import com.gzc.just.play.last.war.sceneserver.move.astar.GridNavMap;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.NPC;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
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
            // 对齐 C++ `CSSEffectMgr::CanEffectBeTriggered`：按触发概率决定是否创建效果实例。
            // Java 侧 triggerChance 取值约定为 [0,1]。
            float chance = config.getTriggerChance();
            if (chance <= 0f) {
                return null;
            }
            if (chance < 1.0f && Math.random() > chance) {
                return null;
            }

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
            case DEBUFF:
                // 统一走 BuffManager，确保：叠层/唯一性/驱散(PURIFY) 等语义在同一套实现里闭环。
                // 注意：BuffManager 的心跳由 BattleSession tick 驱动（见 BattleSession.updateBattleState）。
                return new SkillEffect(config, caster, targets, currentTime) {
                    @Override
                    protected void onBegin() {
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
                            t.getBuffManager().addBuff(config, caster, currentTime);
                        }
                    }

                    @Override
                    protected boolean onUpdate(long currentTime, int tickSpan) {
                        // buff 的生命周期由 BuffManager 接管，这里立即结束即可。
                        return true;
                    }

                    @Override
                    protected void onEnd() {
                        // no-op
                    }
                };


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
                            float rawDistance = config.getBaseValue();
                            if (rawDistance == 0) {
                                rawDistance = config.getRange();
                            }

                            float distance = Math.abs(rawDistance);
                            if (distance < 0) {
                                distance = 0;
                            }

                            long durationMs = Math.max(0, (long) config.getDuration());
                            // duration>0：视为“强制位移”（对齐 C++ MoveEffect 的 n32Speed>0 分支），复用 GameUnit.startForceMove。
                            if (durationMs > 0 && distance > 0) {
                                double speed = distance / (durationMs / 1000.0);
                                if (speed <= 0) {
                                    speed = 0.01;
                                }

                                if (config.getTargetType() == EffectConfig.TargetType.SELF) {
                                    Vector3 d = caster.getDirection();
                                    if (d == null) {
                                        d = new Vector3(1, 0, 0);
                                    }
                                    d.normalize();
                                    caster.startForceMove(d, speed, durationMs);
                                } else {
                                    Position casterPos = caster.getPosition();
                                    boolean pushAway = rawDistance < 0;
                                    for (GameUnit target : targets) {
                                        if (target == null || target.isDead()) {
                                            continue;
                                        }

                                        Position tp = target.getPosition();
                                        double dx = pushAway ? (tp.getX() - casterPos.getX()) : (casterPos.getX() - tp.getX());
                                        double dz = pushAway ? (tp.getZ() - casterPos.getZ()) : (casterPos.getZ() - tp.getZ());
                                        Vector3 d = new Vector3((float) dx, 0f, (float) dz);
                                        if (d.getX() == 0 && d.getZ() == 0) {
                                            d = new Vector3(1, 0, 0);
                                        }
                                        d.normalize();
                                        target.startForceMove(d, speed, durationMs);
                                    }
                                }
                                return;
                            }

                            // duration<=0：瞬移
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

                        Position finalPos = adjustTeleportDestination(unit, dst);
                        unit.teleportTo(finalPos);
                    }

                    private Position adjustTeleportDestination(GameUnit unit, Position desired) {
                        // 优先使用 unit/battle 注入的 navMap；取不到则不做阻挡修正。
                        GridNavMap navMap = unit.getNavMap();
                        if (navMap == null) {
                            BattleSession s = BattleSession.getSessionByUnitId(unit.getObjectId());
                            if (s != null) {
                                navMap = s.getNavMap();
                            }
                        }
                        if (navMap == null) {
                            return desired;
                        }

                        // 若目标格可走，直接落点。
                        int tx = navMap.toCellX(desired.getX());
                        int ty = navMap.toCellY(desired.getZ());
                        if (!navMap.isStaticBlocked(tx, ty)) {
                            return desired;
                        }

                        // 否则：在附近做小半径螺旋查找（对齐 C++ ResetPos 的“找最近可落点”语义）。
                        int maxRadius = 8;
                        double bestD2 = Double.MAX_VALUE;
                        int bestX = -1;
                        int bestY = -1;

                        for (int r = 1; r <= maxRadius; r++) {
                            boolean foundInRing = false;
                            for (int dx = -r; dx <= r; dx++) {
                                for (int dy = -r; dy <= r; dy++) {
                                    if (Math.abs(dx) != r && Math.abs(dy) != r) {
                                        continue; // 只扫 ring 边缘
                                    }
                                    int cx = tx + dx;
                                    int cy = ty + dy;
                                    if (navMap.isStaticBlocked(cx, cy)) {
                                        continue;
                                    }
                                    foundInRing = true;
                                    double wx = navMap.cellCenterX(cx);
                                    double wz = navMap.cellCenterZ(cy);
                                    double ddx = wx - desired.getX();
                                    double ddz = wz - desired.getZ();
                                    double d2 = ddx * ddx + ddz * ddz;
                                    if (d2 < bestD2) {
                                        bestD2 = d2;
                                        bestX = cx;
                                        bestY = cy;
                                    }
                                }
                            }
                            if (foundInRing && bestX >= 0) {
                                break;
                            }
                        }

                        if (bestX >= 0) {
                            return new Position(navMap.cellCenterX(bestX), desired.getY(), navMap.cellCenterZ(bestY));
                        }
                        return desired;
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
                // 护盾：吸收伤害（对齐 C++ 吸收/护盾类语义的最小闭环：先扣护盾，再扣血）。
                return new SkillEffect(config, caster, targets, currentTime) {
                    @Override
                    protected void onBegin() {
                        long durationMs = Math.max(0L, (long) config.getDuration());
                        boolean stackable = config.isStackable();

                        for (GameUnit t : targets) {
                            if (t == null || t.isDead()) {
                                continue;
                            }
                            if (!isTargetAllowed(config, caster, t)) {
                                continue;
                            }

                            int shield = computeShieldAmount(config, caster, t);
                            if (shield <= 0) {
                                continue;
                            }

                            t.applyShield(shield, startTime, durationMs, stackable);

                            if (log.isDebugEnabled()) {
                                log.debug("SHIELD applied: caster={} target={} shield={} durationMs={} stackable={} effectId={} name={}",
                                        caster.getObjectId(), t.getObjectId(), shield, durationMs, stackable,
                                        config.getEffectId(), config.getEffectName());
                            }
                        }
                    }

                    @Override
                    protected boolean onUpdate(long currentTime, int tickSpan) {
                        // 护盾生命周期由 GameUnit 自己维护（到期/被打破）。
                        return true;
                    }

                    @Override
                    protected void onEnd() {
                        // no-op
                    }
                };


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

    private static int computeShieldAmount(EffectConfig cfg, GameUnit caster, GameUnit target) {
        if (cfg == null || target == null) {
            return 0;
        }

        float base = cfg.getBaseValue();

        // 百分比护盾：baseValue 既支持 [0,1] 比例，也支持 [0,100] 百分比。
        if (cfg.isPercentage()) {
            double pct = base;
            double ratio = (pct <= 1.0) ? pct : (pct / 100.0);
            return Math.max(0, (int) Math.round(target.getMaxHealth() * ratio));
        }

        // 非百分比：允许按 caster 属性做加法/乘法加成（复用 AttributeCalculator 的 modifier 语义）。
        GameUnit unitForAttr = caster != null ? caster : target;
        float v = AttributeCalculator.calculateFinalAttribute(
                base,
                toAttributeModifiers(cfg.getAdditiveModifiers()),
                toAttributeModifiers(cfg.getMultiplicativeModifiers()),
                unitForAttr
        );
        return Math.max(0, Math.round(v));
    }

    private static List<AttributeCalculator.AttributeModifier> toAttributeModifiers(List<EffectConfig.AttributeModifier> source) {
        if (source == null || source.isEmpty()) {
            return java.util.Collections.emptyList();
        }
        List<AttributeCalculator.AttributeModifier> list = new ArrayList<>(source.size());
        for (EffectConfig.AttributeModifier m : source) {
            if (m == null) {
                continue;
            }
            list.add(new AttributeCalculator.AttributeModifier(m.getAttributeType(), m.getCoefficient()));
        }
        return list;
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
                // 保持 uniqueId 一致（对齐 C++：一条效果链里的实例 ID 能被客户端/上层追踪）。
                inner.setUniqueId(getUniqueId());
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
