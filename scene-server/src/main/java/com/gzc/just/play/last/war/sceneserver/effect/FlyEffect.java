package com.gzc.just.play.last.war.sceneserver.effect;

import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.config.EffectConfig;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Vector3;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.skill.SkillEffect;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 投射物/飞行效果（对齐 C++ `CSSSkillEffect_Fly` 的可运行闭环）。
 *
 * <p>对齐重点：
 * - Follow / Direct / Boomerang / Bounce / Area / AutoFind 的分支骨架
 * - 多投射物（数量 + 角度间隔）
 * - 穿透 / 重复命中控制（最小语义）
 *
 * <p>说明：当前 Java 侧没有 C++ 那套“空间索引 + 段相交”，因此碰撞以
 * "每 tick 在当前位置做半径判定" 的简化方式实现；后续可接入 AOI/格子索引优化。
 */
public class FlyEffect extends SkillEffect {

    private static final class Projectile {
        double x;
        double z;
        double dirX;
        double dirZ;
        long launchTimeMillis;
        long lastAreaEffectTimeMillis;
        boolean ended;

        // Follow/Bounce/AutoFind/Boomerang-return
        GameUnit target;

        // Boomerang
        boolean turningBack;

        /** Bounce 命中次数计数（对齐 C++ lHitTargetsArr.GetCurSize() 的用法）。 */
        int bounceHitCount;

        /**
         * 已命中目标集合：仅用于 BOUNCE_NO_REPEAT 的去重。
         * <p>
         * 注意：Bounce 次数不要用该集合 size 计算（repeat 模式下会失真）。
         */
        final Set<Long> hitTargets = new HashSet<>();

    }

    private transient BattleSession session;

    /** 一次 FlyEffect 可能同时维护多枚投射物（对齐 C++ m_lEmitEntityArr）。 */
    private final List<Projectile> projectiles = new ArrayList<>();

    public FlyEffect(EffectConfig config, GameUnit caster, List<GameUnit> targets, long startTime) {
        super(config, caster, targets, startTime);
    }

    @Override
    protected void onStartTimeChanged(long newStartTime) {
        // 延迟触发：若还未 begin，则只更新 startTime 基准。投射物会在 begin 时重新初始化。
    }

    @Override
    protected void onBegin() {
        if (caster == null || config == null) {
            return;
        }

        this.session = BattleSession.getSessionByUnitId(caster.getObjectId());
        this.projectiles.clear();

        EffectConfig.FlyEmitType emitType = config.getFlyEmitType() != null
                ? config.getFlyEmitType()
                : EffectConfig.FlyEmitType.FOLLOW;

        int num = Math.max(1, config.getProjectileNum());
        int angleDeg = config.getProjectileAngleDeg();
        int leftAngle = -angleDeg * (num - 1) / 2;

        Vector3 baseDir = selectBaseDirection();

        // AutoFind：发射前先准备可用目标池（最小：从 session.getAllUnits() 中筛一次）
        List<GameUnit> autoFindCandidates = null;
        if (emitType == EffectConfig.FlyEmitType.AUTO_FIND) {
            autoFindCandidates = collectAutoFindCandidates();
        }

        Position startPos = caster.getPosition();
        if (startPos == null) {
            return;
        }

        // 对齐 C++：Direct/Boomerang 若上一层传入 startSkillUnit，则从该对象位置作为起点。
        if ((emitType == EffectConfig.FlyEmitType.DIRECT || emitType == EffectConfig.FlyEmitType.BOOMERANG)
                && startSkillUnit != null) {
            Position sp = startSkillUnit.getPosition();
            if (sp != null) {
                startPos = sp;
            }
        }

        GameUnit primaryTarget = null;
        if (emitType == EffectConfig.FlyEmitType.FOLLOW
                || emitType == EffectConfig.FlyEmitType.BOUNCE
                || emitType == EffectConfig.FlyEmitType.BOUNCE_NO_REPEAT) {
            primaryTarget = selectPrimaryTarget();
        }

        boolean bounceStartFromTarget = (emitType == EffectConfig.FlyEmitType.BOUNCE
                || emitType == EffectConfig.FlyEmitType.BOUNCE_NO_REPEAT)
                && config.getFlyPar3() == 2;

        // 下行：投射物发射模型（对齐 `GSToGC.EmitSkill` 的最小闭环）
        if (session != null) {
            int emitUniqueId = (int) (getUniqueId() & 0x7fffffffL);
            if (emitUniqueId <= 0) {
                emitUniqueId = (int) (System.nanoTime() & 0x7fffffffL);
            }

            long targGuid = primaryTarget != null ? primaryTarget.getObjectId() : 0L;
            Position tarPos = primaryTarget != null ? primaryTarget.getPosition() : startPos;

            session.notifySkillModelEmit(
                    caster.getObjectId(),
                    config.getEffectId(),
                    emitUniqueId,
                    baseDir,
                    targGuid,
                    tarPos,
                    false
            );
        }

        for (int i = 0; i < num; i++) {
            // 对齐 C++：Bounce 系列当 flyPar3==2 时，“从目标身上开始弹跳”（先结算一次，再寻找下一跳）。
            if (bounceStartFromTarget) {
                if (i > 0) {
                    break;
                }
                if (primaryTarget == null || primaryTarget.isDead() || !isTargetAllowed(primaryTarget)) {
                    break;
                }
                Position tp = primaryTarget.getPosition();
                if (tp == null) {
                    break;
                }

                // 先结算一次（对齐 C++ Begin 内直接 AddEffectsFromCfg）
                triggerHit(primaryTarget, startTime);

                boolean canRepeat = emitType == EffectConfig.FlyEmitType.BOUNCE;

                Projectile p = new Projectile();
                p.x = tp.getX();
                p.z = tp.getZ();
                p.launchTimeMillis = startTime;
                p.lastAreaEffectTimeMillis = startTime;
                p.ended = false;
                p.bounceHitCount = 1;
                if (!canRepeat) {
                    p.hitTargets.add(primaryTarget.getObjectId());
                }

                GameUnit next = findNextBounceTarget(tp, primaryTarget, p.hitTargets, canRepeat);
                if (next == null || next.isDead()) {
                    break;
                }
                Vector3 nd = directionTo(p.x, p.z, next.getPosition());
                p.dirX = nd.getX();
                p.dirZ = nd.getZ();
                p.target = next;
                projectiles.add(p);
                break;
            }

            Vector3 dir = rotateXZ(baseDir, leftAngle + angleDeg * i);

            Projectile p = new Projectile();
            p.x = startPos.getX();
            p.z = startPos.getZ();
            p.dirX = dir.getX();
            p.dirZ = dir.getZ();
            p.launchTimeMillis = startTime;
            p.lastAreaEffectTimeMillis = startTime;
            p.ended = false;
            p.bounceHitCount = 0;

            switch (emitType) {
                case FOLLOW:
                case BOUNCE:
                case BOUNCE_NO_REPEAT:
                    p.target = primaryTarget;
                    break;
                case AUTO_FIND:
                    if (autoFindCandidates == null || autoFindCandidates.isEmpty()) {
                        p.target = null;
                    } else {
                        int pick = session != null ? session.nextRandomInt(autoFindCandidates.size()) : 0;
                        if (pick < 0 || pick >= autoFindCandidates.size()) {
                            pick = 0;
                        }
                        p.target = autoFindCandidates.remove(pick);
                    }
                    // AutoFind：方向朝向目标（对齐 C++ 发射时锁定目标后重新计算 dir）
                    if (p.target != null && p.target.getPosition() != null) {
                        Vector3 nd = directionTo(p.x, p.z, p.target.getPosition());
                        p.dirX = nd.getX();
                        p.dirZ = nd.getZ();
                    }
                    break;
                case BOOMERANG:
                case DIRECT:
                case AREA:
                default:
                    p.target = null;
                    break;
            }

            // 无目标的跟踪/弹跳类：不生成该投射物
            if ((emitType == EffectConfig.FlyEmitType.FOLLOW
                    || emitType == EffectConfig.FlyEmitType.BOUNCE
                    || emitType == EffectConfig.FlyEmitType.BOUNCE_NO_REPEAT
                    || emitType == EffectConfig.FlyEmitType.AUTO_FIND)
                    && (p.target == null || p.target.isDead())) {
                continue;
            }

            projectiles.add(p);
        }

    }

    @Override
    protected boolean onUpdate(long currentTime, int tickSpan) {
        if (caster == null || config == null) {
            return true;
        }
        if (session == null) {
            session = BattleSession.getSessionByUnitId(caster.getObjectId());
        }
        if (session == null) {
            return true;
        }
        if (projectiles.isEmpty()) {
            return true;
        }

        final float speed = Math.max(0f, config.getProjectileSpeed());
        final double moveDist = (speed <= 0f) ? 0.0 : (speed * Math.max(0, tickSpan) / 1000.0);

        EffectConfig.FlyEmitType emitType = config.getFlyEmitType() != null
                ? config.getFlyEmitType()
                : EffectConfig.FlyEmitType.FOLLOW;

        int lifeMs = Math.max(0, config.getDuration());

        boolean anyAlive = false;


        // 注意：本 tick 内可能生成新的投射物（弹跳）。为避免“同一帧连跳多次”，
        // 这里只处理进入 tick 前已经存在的投射物（对齐 C++ 下一帧才推进新投射物）。
        int limit = projectiles.size();
        for (int idx = 0; idx < limit; idx++) {
            Projectile p = projectiles.get(idx);

            if (p == null || p.ended) {
                continue;
            }

            // 生命周期检查（对齐 C++ n32ProjectileLifeTime）
            // - Direct/Area 等：超时结束
            // - Boomerang：只用 lifeTime 控制“向前飞阶段”，进入回旋阶段后不再用 lifeTime 截断
            if (lifeMs > 0 && (currentTime - p.launchTimeMillis) > lifeMs) {
                if (emitType == EffectConfig.FlyEmitType.BOOMERANG) {
                    if (!p.turningBack) {
                        // 转向回旋：目标设为 caster，并清空已命中列表（对齐 C++ Clear）
                        p.turningBack = true;
                        p.target = caster;
                        p.hitTargets.clear();

                        // 进入回旋阶段后，重置 launchTime，避免下一帧被重复判定超时
                        p.launchTimeMillis = currentTime;

                        Vector3 nd = directionTo(p.x, p.z, caster.getPosition());
                        p.dirX = nd.getX();
                        p.dirZ = nd.getZ();
                    }
                } else {
                    p.ended = true;
                }
            }


            if (p.ended) {
                continue;
            }

            anyAlive = true;

            switch (emitType) {
                case FOLLOW:
                case AUTO_FIND:
                case BOUNCE:
                case BOUNCE_NO_REPEAT:
                    updateFollowLike(p, emitType, currentTime, moveDist);
                    break;

                case AREA:
                    updateDirectLike(p, currentTime, moveDist, true);
                    break;

                case BOOMERANG:
                case DIRECT:
                default:
                    updateDirectLike(p, currentTime, moveDist, false);
                    break;
            }
        }


        // 若这一帧把所有投射物都结束了，则 FlyEffect 生命周期结束
        if (!anyAlive) {
            return true;
        }
        boolean hasActiveProjectile = false;
        for (Projectile p : projectiles) {
            if (p != null && !p.ended) {
                hasActiveProjectile = true;
                break;
            }
        }
        return !hasActiveProjectile;
    }

    @Override
    protected void onEnd() {
        if (caster == null || config == null) {
            return;
        }

        BattleSession s = session != null ? session : BattleSession.getSessionByUnitId(caster.getObjectId());
        if (s != null) {
            int emitUniqueId = (int) (getUniqueId() & 0x7fffffffL);
            if (emitUniqueId <= 0) {
                emitUniqueId = (int) (System.nanoTime() & 0x7fffffffL);
            }
            s.notifySkillModelEmitDestroy(caster.getObjectId(), emitUniqueId);
        }
    }


    private void updateFollowLike(Projectile p,
                                 EffectConfig.FlyEmitType emitType,
                                 long nowMillis,
                                 double moveDist) {

        GameUnit target = p.target;
        if (target == null || target.isDead() || !isTargetAllowed(target)) {
            p.ended = true;
            return;
        }

        Position tp = target.getPosition();
        if (tp == null) {
            p.ended = true;
            return;
        }

        double dx = tp.getX() - p.x;
        double dz = tp.getZ() - p.z;
        double dist = Math.sqrt(dx * dx + dz * dz);

        // 瞬时命中
        if (moveDist <= 0.0) {
            triggerHit(target, nowMillis);
            p.ended = true;
            return;
        }

        if (moveDist >= dist) {
            triggerHit(target, nowMillis);

            // 弹跳：命中后寻找下一个目标并生成新的投射物（对齐 C++ FindNextBounceTarget）
            if (emitType == EffectConfig.FlyEmitType.BOUNCE || emitType == EffectConfig.FlyEmitType.BOUNCE_NO_REPEAT) {
                int maxBounce = Math.max(0, config.getBounceMaxCount());
                boolean canRepeat = emitType == EffectConfig.FlyEmitType.BOUNCE;

                // 对齐 C++：先看“当前已命中次数”是否还能继续弹跳（判断发生在把本次命中加入历史之前）。
                if (p.bounceHitCount < maxBounce) {
                    // BOUNCE_NO_REPEAT 才需要把当前命中写入去重集合
                    if (!canRepeat) {
                        p.hitTargets.add(target.getObjectId());
                    }

                    GameUnit next = findNextBounceTarget(tp, target, p.hitTargets, canRepeat);
                    if (next != null) {
                        Projectile np = new Projectile();
                        np.x = tp.getX();
                        np.z = tp.getZ();
                        Vector3 nd = directionTo(np.x, np.z, next.getPosition());
                        np.dirX = nd.getX();
                        np.dirZ = nd.getZ();
                        np.launchTimeMillis = nowMillis;
                        np.lastAreaEffectTimeMillis = nowMillis;
                        np.target = next;
                        np.turningBack = false;
                        np.bounceHitCount = p.bounceHitCount + 1;
                        if (!canRepeat) {
                            np.hitTargets.addAll(p.hitTargets);
                        }
                        projectiles.add(np);
                    }
                }

            }

            p.ended = true;
            return;
        }

        // 继续追踪
        double inv = 1.0 / dist;
        p.dirX = dx * inv;
        p.dirZ = dz * inv;
        p.x += p.dirX * moveDist;
        p.z += p.dirZ * moveDist;

        // 回旋返回阶段：抵达 caster 视为结束（不触发命中链）
        if (emitType == EffectConfig.FlyEmitType.BOOMERANG && p.turningBack) {
            // 已由 updateDirectLike 处理，这里不走该分支
        }
    }

    private void updateDirectLike(Projectile p,
                                 long nowMillis,
                                 double moveDist,
                                 boolean isArea) {
        // boomerang 回旋阶段：用 follow-like 到 caster
        if (config.getFlyEmitType() == EffectConfig.FlyEmitType.BOOMERANG && p.turningBack) {
            // 作为跟踪回到施法者（对齐 C++ 进入回旋阶段）
            GameUnit tar = caster;
            if (tar == null || tar.isDead()) {
                p.ended = true;
                return;
            }
            Position tp = tar.getPosition();
            if (tp == null) {
                p.ended = true;
                return;
            }

            double dx = tp.getX() - p.x;
            double dz = tp.getZ() - p.z;
            double dist = Math.sqrt(dx * dx + dz * dz);
            if (moveDist <= 0.0) {
                p.ended = true;
                return;
            }
            if (moveDist >= dist) {
                p.ended = true;
                return;
            }

            double inv = 1.0 / dist;
            p.dirX = dx * inv;
            p.dirZ = dz * inv;
            p.x += p.dirX * moveDist;
            p.z += p.dirZ * moveDist;
            return;
        }

        // 直线移动（记录 segment，用于做“穿透步长”的碰撞检测）
        final double segStartX = p.x;
        final double segStartZ = p.z;
        if (moveDist > 0.0) {
            p.x += p.dirX * moveDist;
            p.z += p.dirZ * moveDist;
        }
        final double segEndX = p.x;
        final double segEndZ = p.z;


        // range：作为最大飞行距离限制（最小对齐）。若超过则结束。
        float maxRange = Math.max(0f, config.getRange());
        if (maxRange > 0f) {
            Position sp = caster.getPosition();
            if (sp != null) {
                double dx = p.x - sp.getX();
                double dz = p.z - sp.getZ();
                if ((dx * dx + dz * dz) > (double) maxRange * (double) maxRange) {
                    p.ended = true;
                    return;
                }
            }
        }

        // Area：按 intervalTime 周期性触发；Direct/Boomerang：每 tick 检测
        if (isArea) {
            int interval = Math.max(0, config.getIntervalTime());
            if (interval <= 0) {
                interval = 200; // 避免 0 导致每 tick 爆发
            }
            if (nowMillis < p.lastAreaEffectTimeMillis) {
                p.lastAreaEffectTimeMillis = nowMillis;
            }
            if ((nowMillis - p.lastAreaEffectTimeMillis) < interval) {
                return;
            }
            p.lastAreaEffectTimeMillis = nowMillis;
        }

        List<GameUnit> hit = collectHitTargetsAlongSegment(segStartX, segStartZ, segEndX, segEndZ, p);

        if (hit.isEmpty()) {
            return;
        }

        boolean allowRepeat = isArea; // 对齐 C++ Area: bIfCanRepeat=TRUE
        for (GameUnit t : hit) {
            if (t == null || t.isDead()) {
                continue;
            }
            if (!allowRepeat && p.hitTargets.contains(t.getObjectId())) {
                continue;
            }
            p.hitTargets.add(t.getObjectId());
            triggerHit(t, nowMillis);
        }

        // 非穿透：命中一次就结束（对齐 C++ Direct/Boomerang）
        if (!isArea && !config.isProjectilePenetrate()) {
            p.ended = true;
        }
    }

    /**
     * 对齐 C++ Direct 的“路径碰撞检测”语义：用 segment 距离避免大步长穿透。
     * <p>
     * - 非穿透：返回沿 segment 最近的第一个命中目标
     * - 穿透：返回 segment 上所有命中目标（按命中距离从近到远排序）
     */
    private List<GameUnit> collectHitTargetsAlongSegment(double segStartX,
                                                        double segStartZ,
                                                        double segEndX,
                                                        double segEndZ,
                                                        Projectile p) {
        if (session == null || config == null || caster == null || p == null) {
            return Collections.emptyList();
        }

        float r = Math.max(0f, config.getProjectileCollideRadius());
        double r2 = (double) r * (double) r;

        boolean penetrate = config.isProjectilePenetrate();

        // 非穿透：找最近命中
        GameUnit best = null;
        double bestT = Double.MAX_VALUE;

        // 穿透：收集并排序
        ArrayList<long[]> hits = new ArrayList<>();


        double vx = segEndX - segStartX;
        double vz = segEndZ - segStartZ;
        double vv = vx * vx + vz * vz;

        for (GameUnit u : session.getAllUnits()) {
            if (u == null || u == caster || u.isDead()) {
                continue;
            }
            if (!isTargetAllowed(u)) {
                continue;
            }
            Position up = u.getPosition();
            if (up == null) {
                continue;
            }

            double px = up.getX();
            double pz = up.getZ();

            double t;
            if (vv <= 1e-12) {
                t = 0.0;
            } else {
                t = ((px - segStartX) * vx + (pz - segStartZ) * vz) / vv;
                if (t < 0.0) {
                    t = 0.0;
                } else if (t > 1.0) {
                    t = 1.0;
                }
            }

            double cx = segStartX + vx * t;
            double cz = segStartZ + vz * t;
            double dx = px - cx;
            double dz = pz - cz;
            double d2 = dx * dx + dz * dz;

            if (d2 > r2) {
                continue;
            }

            if (!penetrate) {
                if (t < bestT) {
                    bestT = t;
                    best = u;
                }
            } else {
                // 用 long[] 避免额外对象：{tScaled, objGuid}
                long tScaled = (long) Math.round(t * 1_000_000.0);
                hits.add(new long[] {tScaled, u.getObjectId()});
            }
        }

        if (!penetrate) {
            return best != null ? Collections.singletonList(best) : Collections.emptyList();
        }

        if (hits.isEmpty()) {
            return Collections.emptyList();
        }


        hits.sort((a, b) -> {
            int c = Long.compare(a[0], b[0]);
            if (c != 0) {
                return c;
            }
            return Long.compare(a[1], b[1]);
        });

        ArrayList<GameUnit> out = new ArrayList<>();
        for (long[] h : hits) {
            if (h == null || h.length < 2) {
                continue;
            }
            long id = h[1];
            GameUnit u = session.getUnitRegistry() != null ? session.getUnitRegistry().getUnit(id) : null;
            if (u != null) {
                out.add(u);
            }
        }
        return out;
    }


    private void triggerHit(GameUnit hitTarget, long nowMillis) {
        if (caster == null || hitTarget == null || config == null) {
            return;
        }

        BattleSession s = session != null ? session : BattleSession.getSessionByUnitId(caster.getObjectId());
        if (s != null) {
            s.notifySkillModelHitTarget(caster.getObjectId(), config.getEffectId(), hitTarget.getObjectId());
        }

        // 统一走基类封装：命中被动触发 + hitNextEffects 展开（即使非伤害也算命中）。
        triggerHitNextEffects(hitTarget, nowMillis);
    }



    private GameUnit selectPrimaryTarget() {
        if (targets == null || targets.isEmpty()) {
            return null;
        }
        for (GameUnit t : targets) {
            if (t == null || t.isDead()) {
                continue;
            }
            if (!isTargetAllowed(t)) {
                continue;
            }
            return t;
        }
        return null;
    }

    private List<GameUnit> collectAutoFindCandidates() {
        if (session == null || caster == null || config == null) {
            return Collections.emptyList();
        }
        // 对齐 C++ AutoFind：优先使用 FlyPar2（这里复用 bounceSearchRange 字段）。
        float sr = Math.max(0f, config.getBounceSearchRange());
        if (sr <= 0f) {
            sr = Math.max(0f, config.getRange());
        }

        double sr2 = (double) sr * (double) sr;

        Position cp = caster.getPosition();
        if (cp == null) {
            return Collections.emptyList();
        }

        List<GameUnit> out = new ArrayList<>();
        for (GameUnit u : session.getAllUnits()) {
            if (u == null || u == caster || u.isDead()) {
                continue;
            }
            if (!isTargetAllowed(u)) {
                continue;
            }
            if (sr > 0f) {
                Position up = u.getPosition();
                if (up == null) {
                    continue;
                }
                double dx = up.getX() - cp.getX();
                double dz = up.getZ() - cp.getZ();
                if ((dx * dx + dz * dz) > sr2) {
                    continue;
                }
            }
            out.add(u);
        }
        return out;

    }

    private GameUnit findNextBounceTarget(Position from,
                                         GameUnit except,
                                         Set<Long> hitSet,
                                         boolean canRepeat) {
        if (session == null || caster == null || config == null || from == null) {
            return null;
        }

        float r = Math.max(0f, config.getBounceSearchRange());
        double r2 = (double) r * (double) r;

        GameUnit best = null;
        double bestD2 = Double.MAX_VALUE;

        for (GameUnit u : session.getAllUnits()) {
            if (u == null || u == caster || u == except || u.isDead()) {
                continue;
            }
            if (!isTargetAllowed(u)) {
                continue;
            }
            if (!canRepeat && hitSet != null && hitSet.contains(u.getObjectId())) {
                continue;
            }
            Position up = u.getPosition();
            if (up == null) {
                continue;
            }
            double dx = up.getX() - from.getX();
            double dz = up.getZ() - from.getZ();
            double d2 = dx * dx + dz * dz;
            if (r > 0f && d2 > r2) {
                continue;
            }
            if (d2 < bestD2 || (d2 == bestD2 && best != null && u.getObjectId() < best.getObjectId())) {
                best = u;
                bestD2 = d2;
            }
        }
        return best;
    }

    private Vector3 selectBaseDirection() {
        // 1) 先用 caster 朝向
        Vector3 d = caster != null ? caster.getDirection() : null;
        if (d != null) {
            Vector3 nd = normalizeXZ(d);
            if (nd != null) {
                return nd;
            }
        }

        // 2) 再用 caster -> primaryTarget
        GameUnit t = selectPrimaryTarget();
        if (t != null) {
            Position cp = caster.getPosition();
            Position tp = t.getPosition();
            Vector3 nd = directionTo(cp, tp);
            if (nd != null) {
                return nd;
            }
        }

        // 3) 默认向 +X
        return new Vector3(1, 0, 0);
    }

    private static Vector3 rotateXZ(Vector3 dir, int degree) {
        if (dir == null) {
            return new Vector3(1, 0, 0);
        }
        double rad = Math.toRadians(degree);
        double cos = Math.cos(rad);
        double sin = Math.sin(rad);
        double x = dir.getX();
        double z = dir.getZ();
        double nx = x * cos - z * sin;
        double nz = x * sin + z * cos;
        Vector3 out = new Vector3(nx, 0, nz);
        Vector3 nd = normalizeXZ(out);
        return nd != null ? nd : new Vector3(1, 0, 0);
    }

    private static Vector3 normalizeXZ(Vector3 v) {
        if (v == null) {
            return null;
        }
        double x = v.getX();
        double z = v.getZ();
        double len = Math.sqrt(x * x + z * z);
        if (len <= 1e-6) {
            return null;
        }
        return new Vector3(x / len, 0, z / len);
    }

    private static Vector3 directionTo(Position from, Position to) {
        if (from == null || to == null) {
            return null;
        }
        return directionTo(from.getX(), from.getZ(), to);
    }

    private static Vector3 directionTo(double fromX, double fromZ, Position to) {
        if (to == null) {
            return new Vector3(1, 0, 0);
        }
        double dx = to.getX() - fromX;
        double dz = to.getZ() - fromZ;
        double len = Math.sqrt(dx * dx + dz * dz);
        if (len <= 1e-6) {
            return new Vector3(1, 0, 0);
        }
        return new Vector3(dx / len, 0, dz / len);
    }

    private boolean isTargetAllowed(GameUnit target) {
        if (caster == null || target == null || config == null) {
            return false;
        }
        switch (config.getTargetType()) {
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
}
