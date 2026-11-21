package com.gzc.just.play.last.war.sceneserver.effect;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.util.BattleMathUtils;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleEffectChainAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleIdentityAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleNotifyGateway;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleUnitLookup;
import com.gzc.just.play.last.war.sceneserver.config.EffectConfig;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectUtils;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Vector3;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnitUtils;
import com.gzc.just.play.last.war.sceneserver.skill.SkillEffect;

/**
 * 范围/场域效果（对齐 C++ `CSSSkillEffect_Range` 的最小闭环）。
 * <p>
 * 当前实现：
 * - Begin：锁定中心点（默认使用施法者当下位置）
 * - Update：按 intervalTime 跳频扫描 battle 内单位（圆形范围），命中目标后触发 intervalNextEffectIds
 * - End：可触发 endNextEffectIds（由基类 SkillEffect 统一处理）
 */
public class RangeEffect extends SkillEffect implements InBattleService {

    private static final Logger LOGGER = LoggerFactory.getLogger(RangeEffect.class);

    private transient BattleNotifyGateway notifyGateway;

    private transient BattleUnitLookup unitLookup;

    private transient BattleIdentityAccess identity;

    private transient BattleEffectChainAccess effectChain;

    private double centerX;

    private double centerZ;

    /** 扇形/矩形用的朝向（对齐 C++ m_cDir）。 */
    private transient Vector3 shapeDir;

    private long nextIntervalAt;

    /** 已触发的次数（对齐 C++ `m_RangeTimes`）。 */
    private int triggeredTimes;

    /** RangeEffect 下行用的 uniqueId（必须在 Begin/End 保持一致）。 */
    private int rangeUniqueId;

    public RangeEffect(EffectConfig config, GameUnit caster, List<GameUnit> targets, long startTime) {
        super(config, caster, targets, startTime);
        this.nextIntervalAt = startTime;
    }

    @Override
    protected void onStartTimeChanged(long newStartTime) {
        if (!active) {
            this.nextIntervalAt = newStartTime;
        }
    }

    @Override
    protected void onBegin() {
        if (caster == null) {
            return;
        }
        this.notifyGateway = GameUnitUtils.getSession(caster);
        this.unitLookup = GameUnitUtils.getSession(caster);
        this.identity = GameUnitUtils.getSession(caster);
        this.effectChain = GameUnitUtils.getSession(caster);
        this.triggeredTimes = 0;

        // 对齐 C++ AddEffectsFromCfg：RangeEffect 的起点/方向应使用链路层传入的快照（delay 也不漂移）。
        Position casterPos = (getChainPos() != null) ? getChainPos() : GameObjectUtils.getPosition(caster);

        // 扇形/矩形需要方向；圆形也可复用。
        Vector3 baseDir = (getChainDir() != null) ? getChainDir() : GameObjectUtils.getDirection(caster);
        this.shapeDir = BattleMathUtils.normalizeXZ(baseDir);
        if (this.shapeDir == null) {
            this.shapeDir = new Vector3(1, 0, 0);
        }

        EffectConfig.SkillAOECate cate = (config != null) ? config.getSkillAoeCate() : null;
        if (cate == null) {
            cate = EffectConfig.SkillAOECate.SELF_CENTER;
        }

        switch (cate) {
            case FIX_DIST_EX: {
                if (casterPos != null) {
                    double dist = (config != null) ? (double) config.getReleaseDist() : 0.0;
                    this.centerX = casterPos.getX() + shapeDir.getX() * dist;
                    this.centerZ = casterPos.getZ() + shapeDir.getZ() * dist;
                }
                break;
            }
            case TARGET_CENTER: {
                GameUnit tar = null;
                if (targets != null) {
                    for (GameUnit u : targets) {
                        if (u != null && !u.isDead()) {
                            tar = u;
                            break;
                        }
                    }
                }
                Position tp = (tar != null) ? GameObjectUtils.getPosition(tar) : null;
                if (tp != null) {
                    this.centerX = tp.getX();
                    this.centerZ = tp.getZ();
                } else if (casterPos != null) {
                    this.centerX = casterPos.getX();
                    this.centerZ = casterPos.getZ();
                }
                break;
            }
            case SELF_CENTER:
            default: {
                if (casterPos != null) {
                    this.centerX = casterPos.getX();
                    this.centerZ = casterPos.getZ();
                }
                break;
            }
        }

        // 下行：范围效果模型（对齐 C++：仅当 `bIfHasEffect` 时才作为"有表现的场域"对外同步）
        if (notifyGateway != null && config != null && config.isRangeHasEffect()) {
            this.rangeUniqueId = (int) (getUniqueId() & 0x7fffffffL);
            if (this.rangeUniqueId <= 0) {
                this.rangeUniqueId = (int) (System.nanoTime() & 0x7fffffffL);
            }
            Position cp = new Position(centerX, 0, centerZ);
            notifyGateway.notifySkillModelRange(caster.getObjectId(), config.getEffectId(),
                this.rangeUniqueId, shapeDir, cp);
        }

        long intervalMs = Math.max(0L, (long) config.getIntervalTime());
        boolean delayedByReleaseTime = config.getReleaseTimeDelay() > 0;

        // 对齐 C++ Begin -> Update：
        // - 无 releaseTimeDelay：Begin 同拍会立即走一次 Update，因此可立刻触发一次 interval；
        // - 有 releaseTimeDelay：Begin 只完成建模/入视野，真正的首次命中扫描要等 delay 结束后的首个 Update。
        if (!delayedByReleaseTime) {
            tryTriggerInterval(startTime);
        }

        // 对齐 C++ m_tNextUTCMilsec：
        // - 已在 Begin 同拍触发过一次时，下一次是 now + interval；
        // - 若被 releaseTimeDelay 挡住，则保持 startTime，让 delay 结束后的首个 Update 立即触发。
        this.nextIntervalAt = delayedByReleaseTime ? startTime : (startTime + intervalMs);

    }

    @Override
    protected boolean onUpdate(long currentTime, int tickSpan) {
        if (config == null) {
            return true;
        }

        // 对齐 C++ n32ReleaseTimeDelay：Begin 后在延迟期内不执行任何命中扫描，仅静默等待。
        int releaseDelay = config.getReleaseTimeDelay();
        if (releaseDelay > 0 && (currentTime - startTime) < releaseDelay) {
            return false;
        }

        long durationMs = Math.max(0L, (long) config.getDuration());
        // 对齐 C++ 三段式检查：
        // 1) lifeTime 超时 → eEC_TimeOut（无条件结束）
        // 2) 次数用完 + lifeTime 超时 → eEC_EffectEnd（次数用完但 lifeTime 未到时 Range 继续存活作为视野对象）
        // 注意：C++ 两个分支都检查 lifeTime，因此统一合并为 "lifeTime 到期即结束"。
        if ((durationMs > 0 && (currentTime - startTime) > durationMs)
            || (durationMs <= 0 && currentTime > startTime)) {
            return true;
        }

        // 对齐 C++：次数用完后不再执行命中扫描，但 Range 仍保持存活（作为视野对象），直到 lifeTime 到期。
        int maxTimes = config.getRangeTimes();
        if (maxTimes > 0 && triggeredTimes >= maxTimes) {
            return false;
        }

        if (currentTime < nextIntervalAt) {
            return false;
        }

        long intervalMs = Math.max(0L, (long) config.getIntervalTime());
        nextIntervalAt = currentTime + intervalMs;
        tryTriggerInterval(currentTime);
        return false;
    }

    @Override
    protected void onEnd() {
        // end 链由 SkillEffect 基类统一触发
        if (notifyGateway != null && caster != null && config != null && config.isRangeHasEffect()) {
            int uid = this.rangeUniqueId;
            if (uid <= 0) {
                uid = (int) (getUniqueId() & 0x7fffffffL);
                if (uid <= 0) {
                    uid = (int) (System.nanoTime() & 0x7fffffffL);
                }
            }
            Position cp = new Position(centerX, 0, centerZ);
            notifyGateway.notifySkillModelRangeEnd(caster.getObjectId(), uid, cp);
        }

    }

    private void tryTriggerInterval(long nowMillis) {
        if (identity == null || caster == null || config == null) {
            return;
        }

        int maxTimes = config.getRangeTimes();
        // 对齐 C++：n32RangeTimes<=0 表示本 Range 不触发命中链（不是无限次）。
        if (maxTimes <= 0 || triggeredTimes >= maxTimes) {
            return;
        }
        // 对齐 C++：次数计数按"interval 触发次数"递增（与是否命中目标无关）。
        triggeredTimes++;

        List<EffectConfig.NextEffectCfg> nextCfgs = config.getIntervalNextEffects();
        List<Integer> nextIds = config.getIntervalNextEffectIds();
        boolean useStructured = nextCfgs != null && !nextCfgs.isEmpty();
        boolean hasNext = useStructured || (nextIds != null && !nextIds.isEmpty());

        EffectConfig.RangeShapeType shape = config.getRangeShapeType();
        if (shape == null) {
            shape = EffectConfig.RangeShapeType.CIRCLE;
        }

        float radius = Math.max(0f, config.getRange());
        float par1 = config.getRangePar1();
        float par2 = config.getRangePar2();

        // Circle：优先用 rangePar1（对齐 C++ n32RangePar1），否则回退到 range。
        if (shape == EffectConfig.RangeShapeType.CIRCLE && par1 > 0f) {
            radius = par1;
        }

        int maxTargets = Math.max(0, config.getMaxTargets());

        List<GameUnit> selected = new ArrayList<>();
        for (GameUnit u : unitLookup.getAllUnits()) {
            if (u == null || u.isDead()) {
                continue;
            }
            if (!isTargetAllowed(u)) {
                continue;
            }

            Position up = GameObjectUtils.getPosition(u);
            if (up == null) {
                continue;
            }

            boolean in;
            switch (shape) {
                case RECTANGLE: {
                    double length = Math.max(0.0, (double) par1);
                    double width = Math.max(0.0, (double) par2);
                    in = BattleMathUtils.isInRect(up.getX(), up.getZ(), centerX, centerZ, length, width, shapeDir);
                    break;
                }
                case SECTOR: {
                    // 对齐 C++：目标与 AOE 中心重合时直接判定命中（避免零向量导致 isInCircularSector 失败）。
                    double dx = up.getX() - centerX;
                    double dz = up.getZ() - centerZ;
                    if (dx * dx + dz * dz < 1e-12) {
                        in = true;
                    } else {
                        double r = Math.max(0.0, (par1 > 0f) ? (double) par1 : (double) radius);
                        double fullAngle = Math.max(0.0, (double) par2);
                        if (fullAngle > (Math.PI * 2.0 + 1e-6)) {
                            // 兼容：若配置给的是"度"，自动转弧度
                            fullAngle = Math.toRadians(fullAngle);
                        }
                        double halfTheta = fullAngle * 0.5;
                        in = BattleMathUtils.isInCircularSector(up.getX(), up.getZ(), centerX, centerZ, halfTheta, r,
                            shapeDir);
                    }
                    break;
                }
                case CIRCLE:
                default: {
                    in = BattleMathUtils.isInCircle(up.getX(), up.getZ(), centerX, centerZ,
                        Math.max(0.0, (double) radius));
                    break;
                }
            }

            if (!in) {
                continue;
            }

            selected.add(u);

            // 对齐 C++：maxTargets==1 时从完整候选里随机取；因此此处不能提前 break。
            if (maxTargets > 1 && selected.size() >= maxTargets) {
                break;
            }
        }

        if (selected.isEmpty()) {
            return;
        }

        // 对齐 C++：maxTargets==1 时随机取一个。
        if (maxTargets == 1 && selected.size() > 1) {
            int idx = identity.nextRandomInt(selected.size());
            GameUnit picked = selected.get(Math.max(0, Math.min(selected.size() - 1, idx)));
            selected = Collections.singletonList(picked);
        } else if (maxTargets > 1 && selected.size() > maxTargets) {
            selected = selected.subList(0, maxTargets);
        }

        for (GameUnit t : selected) {
            try {
                // 非伤害命中也应触发"命中类被动"（例如 SkillAttack/Attacked）。
                triggerHitPassive(t, nowMillis);

                // 对齐 C++ Range->AddEffectsFromCfg：pos=命中目标位置，dir=从中心指向目标（用于扇形/矩形/飞行起点等）。
                Position tp = t != null ? GameObjectUtils.getPosition(t) : null;
                Vector3 tarDir = null;
                if (tp != null) {
                    tarDir = new Vector3(tp.getX() - centerX, 0.0, tp.getZ() - centerZ);
                    tarDir = BattleMathUtils.normalizeXZ(tarDir);
                }
                if (hasNext) {
                    Position chainPos = tp != null ? new Position(tp.getX(), tp.getY(), tp.getZ()) : null;
                    if (useStructured) {
                        effectChain.addEffectsFromNextCfgs(nextCfgs, caster, Collections.singletonList(t), nowMillis, t,
                            sourceSkill, chainPos, tarDir);
                    } else {
                        effectChain.addEffectsFromCfg(nextIds, caster, Collections.singletonList(t), nowMillis, t,
                            sourceSkill, chainPos, tarDir);
                    }
                }

            } catch (Exception e) {
                LOGGER.debug("RANGE trigger next failed: battleId={} caster={} target={} effectId={}",
                    identity.getBattleId(),
                    caster.getObjectId(),
                    t != null ? t.getObjectId() : 0,
                    config.getEffectId(),
                    e);
            }
        }

    }

    private boolean isTargetAllowed(GameUnit target) {
        return config != null && config.isTargetAllowed(caster, target);
    }

}
