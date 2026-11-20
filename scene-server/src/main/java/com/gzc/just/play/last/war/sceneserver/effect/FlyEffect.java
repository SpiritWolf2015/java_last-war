package com.gzc.just.play.last.war.sceneserver.effect;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleIdentityAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleNotifyGateway;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleOutboundGateway;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleUnitLookup;
import com.gzc.just.play.last.war.sceneserver.config.EffectConfig;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectService;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Vector3;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnitService;
import com.gzc.just.play.last.war.sceneserver.skill.SkillEffect;

/**
 * 投射物/飞行效果（对齐 C++ `CSSSkillEffect_Fly` 的行为语义）。
 *
 * <p>对齐重点：
 * - Follow / Direct / Boomerang / Bounce / Area / AutoFind 分支
 * - 多投射物（数量 + 角度间隔）
 * - 穿透 / 重复命中控制（与 C++ 同步：非重复时同一目标只命中一次）
 * - Boomerang 到期转向（下行 `NotifySkillModelEmitTurn`）
 *
 * <p>注意：C++ 侧 `CheckSimpleSkillEntityImpact` 本质是"按当前点做圆形碰撞"，
 * 并未真正做 segment 交点；因此本实现也按"每 tick 在当前位置做半径判定"的方式对齐。
 */
public class FlyEffect extends SkillEffect implements InBattleService {

    /**
     * 对齐 C++：飞行道具发射后 50ms 内不推进（`OnHeartBeat_CheckSimpleSkillEntityImpact` 的保护）。
     */
    private static final long PROJECTILE_WARMUP_MS = 50L;

    private static final class Projectile {
        int projectileId;

        double x;

        double z;

        double dirX;

        double dirZ;

        long launchTimeMillis;

        /** Area：下一次触发 AoE 的时刻（对齐 C++ tLastEffectTime 的用法）。 */
        long nextAreaEffectTimeMillis;

        boolean ended;

        boolean destroyNotified;

        // Follow/Bounce/AutoFind
        GameUnit target;

        // Boomerang
        boolean turningBack;

        /**
         * Bounce 命中历史数量（对齐 C++ `lHitTargetsArr.GetCurSize()` 的计数语义）。
         * <p>
         * 说明：即使允许重复命中，C++ 也会把命中目标追加到 `lHitTargetsArr`，
         * 并用其 size 做"弹跳次数"判断。
         */
        int hitHistoryCount;

        /** 已命中目标集合：仅用于 BOUNCE_NO_REPEAT（以及 Direct/Boomerang 的"同目标不重复命中"）。 */
        final Set<Long> hitTargets = new HashSet<>();
    }

    private static final class PendingHit {
        final GameUnit target;

        PendingHit(GameUnit target) {
            this.target = target;
        }
    }

    private transient BattleIdentityAccess identity;

    private transient BattleOutboundGateway outbound;

    private transient BattleUnitLookup unitLookup;

    private transient BattleNotifyGateway notifyGateway;

    private final List<Projectile> projectiles = new ArrayList<>();

    private final List<PendingHit> pendingHits = new ArrayList<>();

    public FlyEffect(EffectConfig config, GameUnit caster, List<GameUnit> targets, long startTime) {
        super(config, caster, targets, startTime);
    }

    @Override
    protected void onStartTimeChanged(long newStartTime) {
        // 延迟触发：若还未 begin，则只更新 startTime 基准。
        // 投射物会在 begin 时重新初始化。
    }

    @Override
    protected void onBegin() {
        if (caster == null || config == null || caster.isDestroyed()) {
            return;
        }

        this.identity = resolveBattleSession();
        this.outbound = resolveBattleSession();
        this.unitLookup = resolveBattleSession();
        this.notifyGateway = resolveBattleSession();

        this.projectiles.clear();
        this.pendingHits.clear();

        EffectConfig.FlyEmitType emitType = config.getFlyEmitType() != null
            ? config.getFlyEmitType()
            : EffectConfig.FlyEmitType.FOLLOW;

        int num = Math.max(1, config.getProjectileNum());
        int angleDeg = config.getProjectileAngleDeg();
        int leftAngle = -angleDeg * (num - 1) / 2;

        Vector3 baseDir = selectBaseDirection();

        List<GameUnit> autoFindCandidates = null;
        if (emitType == EffectConfig.FlyEmitType.AUTO_FIND) {
            autoFindCandidates = collectAutoFindCandidates();
        }

        // 追踪/弹跳类：主目标（对齐 C++ Begin 时 m_pcTarGU / AutoFind 的随机目标）。
        GameUnit primaryTarget = selectPrimaryTarget();

        // 起点：默认使用链路层传入的 pos 快照；否则回退到 caster 的 `GetEmitPos`。
        // Direct/Boomerang 可被 startSkillUnit 覆盖（对齐 C++ m_pcStartSkillGU 的常见用法）。
        GameUnit startUnit = caster;
        Position startPos = getChainPos() != null ? getChainPos() : resolveEmitPosition(caster);
        if (startPos == null) {
            return;
        }

        if ((emitType == EffectConfig.FlyEmitType.DIRECT || emitType == EffectConfig.FlyEmitType.BOOMERANG)
            && startSkillUnit != null
            && resolveEmitPosition(startSkillUnit) != null) {
            startUnit = startSkillUnit;
            startPos = resolveEmitPosition(startSkillUnit);
        }

        boolean bounceStartFromTarget = (emitType == EffectConfig.FlyEmitType.BOUNCE
            || emitType == EffectConfig.FlyEmitType.BOUNCE_NO_REPEAT)
            && config.getFlyPar3() == 2;

        // 对齐 C++：Bounce 系列当 flyPar3==2 时，"从目标身上开始弹跳"（先结算一次，再寻找下一跳）。
        if (bounceStartFromTarget) {
            if (primaryTarget == null || primaryTarget.isDead() || primaryTarget.isDestroyed()
                || !isTargetAllowed(primaryTarget)) {
                return;
            }
            Position hitPos = resolveOnHitPosition(primaryTarget);
            Position emitPos = resolveEmitPosition(primaryTarget);
            if (hitPos == null || emitPos == null) {
                return;
            }

            // 先结算一次（对齐 C++ Begin 内直接 AddEffectsFromCfg）。
            triggerHit(primaryTarget, startTime);

            boolean canRepeat = emitType == EffectConfig.FlyEmitType.BOUNCE;

            Projectile p = new Projectile();
            p.projectileId = allocProjectileId();
            p.x = emitPos.getX();
            p.z = emitPos.getZ();
            p.launchTimeMillis = startTime;
            p.nextAreaEffectTimeMillis = startTime;
            p.ended = false;
            p.turningBack = false;

            // 对齐 C++：已命中历史先包含"起点目标"。
            p.hitHistoryCount = 1;
            if (!canRepeat) {
                p.hitTargets.add(primaryTarget.getObjectId());
            }

            GameUnit next = findNextBounceTarget(emitPos, primaryTarget, p.hitTargets, canRepeat);
            Position nextOnHitPos = resolveOnHitPosition(next);
            if (next == null || next.isDead() || next.isDestroyed() || nextOnHitPos == null) {
                return;
            }

            Vector3 nd = directionTo(p.x, p.z, nextOnHitPos);

            p.dirX = nd.getX();
            p.dirZ = nd.getZ();
            p.target = next;

            // 对齐 C++：创建弹跳投射物时，startUnit 是"当前被命中的目标"。
            notifyNewEmitObject(primaryTarget, p, nd, next);
            projectiles.add(p);
            return;
        }

        // 常规：按数量/角度生成投射物。
        for (int i = 0; i < num; i++) {
            Vector3 dir = rotateXZ(baseDir, leftAngle + angleDeg * i);

            Projectile p = new Projectile();
            p.projectileId = allocProjectileId();
            p.x = startPos.getX();
            p.z = startPos.getZ();
            p.dirX = dir.getX();
            p.dirZ = dir.getZ();
            p.launchTimeMillis = startTime;
            p.nextAreaEffectTimeMillis = startTime;
            p.ended = false;
            p.turningBack = false;
            p.hitHistoryCount = 0;

            switch (emitType) {
                case FOLLOW:
                    // 对齐 C++：Follow 依赖 m_pcTarGU
                    p.target = primaryTarget;
                    break;
                case BOUNCE:
                case BOUNCE_NO_REPEAT:
                    p.target = primaryTarget;
                    break;
                case AUTO_FIND:
                    // 对齐 C++：AutoFind 需要发射前从范围候选中随机选一个。
                    if (autoFindCandidates == null || autoFindCandidates.isEmpty()) {
                        // C++：候选空则 break（不再生成后续投射物）
                        return;
                    }
                    int pick = identity != null ? identity.nextRandomInt(autoFindCandidates.size()) : 0;
                    if (pick < 0 || pick >= autoFindCandidates.size()) {
                        pick = 0;
                    }
                    p.target = autoFindCandidates.remove(pick);
                    Position targetOnHitPos = resolveOnHitPosition(p.target);
                    if (p.target != null && targetOnHitPos != null) {
                        Vector3 nd = directionTo(p.x, p.z, targetOnHitPos);
                        p.dirX = nd.getX();
                        p.dirZ = nd.getZ();
                        dir = nd;
                    }

                    break;
                case DIRECT:
                case BOOMERANG:
                case AREA:
                default:
                    // C++：Direct/Boomerang 的 pcTargetGU 仅用于表现协议；逻辑碰撞不依赖。
                    p.target = primaryTarget;
                    break;
            }

            // 无目标的跟踪/弹跳/AutoFind：不生成该投射物。
            if ((emitType == EffectConfig.FlyEmitType.FOLLOW
                || emitType == EffectConfig.FlyEmitType.BOUNCE
                || emitType == EffectConfig.FlyEmitType.BOUNCE_NO_REPEAT
                || emitType == EffectConfig.FlyEmitType.AUTO_FIND)
                && (p.target == null || p.target.isDead() || p.target.isDestroyed())) {
                continue;
            }

            notifyNewEmitObject(startUnit, p, dir, p.target);
            projectiles.add(p);
        }

    }

    @Override
    protected boolean onUpdate(long currentTime, int tickSpan) {
        if (caster == null || config == null || caster.isDestroyed()) {
            return true;
        }
        if (identity == null) {
            identity = resolveBattleSession();
            outbound = resolveBattleSession();
            unitLookup = resolveBattleSession();
            notifyGateway = resolveBattleSession();
        }

        if (identity == null) {
            return true;
        }
        processPendingHits(currentTime);

        if (projectiles.isEmpty() && pendingHits.isEmpty()) {
            return true;
        }

        EffectConfig.FlyEmitType emitType = config.getFlyEmitType() != null

            ? config.getFlyEmitType()
            : EffectConfig.FlyEmitType.FOLLOW;

        final float speed = Math.max(0f, config.getProjectileSpeed());
        final double moveDist = (speed <= 0f) ? 0.0 : (speed * Math.max(0, tickSpan) / 1000.0);

        final int lifeMs = Math.max(0, config.getDuration());

        // 本 tick 内可能生成新的投射物（Bounce）。为了对齐 C++：新投射物下一帧才推进，
        // 这里只处理进入 tick 前已存在的部分。
        int limit = projectiles.size();

        for (int idx = 0; idx < limit; idx++) {
            Projectile p = projectiles.get(idx);
            if (p == null || p.ended) {
                continue;
            }

            // 对齐 C++：发射后 50ms 内不推进。
            if ((currentTime - p.launchTimeMillis) < PROJECTILE_WARMUP_MS) {
                continue;
            }

            switch (emitType) {
                case FOLLOW:
                    updateFollow(p, currentTime, moveDist);
                    break;

                case AUTO_FIND:
                    updateFollow(p, currentTime, moveDist);
                    notifyDestroyIfNeeded(p, emitType);
                    break;

                case BOUNCE:
                case BOUNCE_NO_REPEAT:
                    updateBounce(p, emitType, currentTime, moveDist);
                    break;

                case DIRECT:
                    // 对齐 C++：Direct 只受 ProjectileLifeTime 控制；不额外用 range 限制。
                    if (lifeMs > 0 && (p.launchTimeMillis + (long) lifeMs) < currentTime) {
                        p.ended = true;
                        notifyDestroyIfNeeded(p, emitType);
                        break;
                    }
                    updateDirect(p, currentTime, moveDist, config.isProjectilePenetrate(), false);
                    notifyDestroyIfNeeded(p, emitType);
                    break;

                case BOOMERANG:
                    updateBoomerang(p, currentTime, moveDist, lifeMs);
                    notifyDestroyIfNeeded(p, emitType);
                    break;

                case AREA:
                    if (lifeMs > 0 && (p.launchTimeMillis + (long) lifeMs) < currentTime) {
                        p.ended = true;
                        notifyDestroyIfNeeded(p, emitType);
                        break;
                    }
                    updateArea(p, currentTime, moveDist);
                    notifyDestroyIfNeeded(p, emitType);
                    break;

                default:
                    break;
            }
        }

        for (Projectile p : projectiles) {
            if (p != null && !p.ended) {
                return false;
            }
        }
        return pendingHits.isEmpty();

    }

    @Override
    protected void onEnd() {
        // 对齐 C++：Emit 的销毁由每枚投射物结束时独立下行；这里不做统一 Destroy。
        projectiles.clear();
        pendingHits.clear();
    }

    private void updateFollow(Projectile p, long nowMillis, double moveDist) {
        GameUnit target = p.target;
        if (target == null || target.isDead() || target.isDestroyed() || !isTargetAllowed(target)) {
            p.ended = true;
            return;
        }

        Position tp = resolveOnHitPosition(target);
        if (tp == null) {
            p.ended = true;
            return;
        }

        double dx = tp.getX() - p.x;
        double dz = tp.getZ() - p.z;
        double dist = Math.sqrt(dx * dx + dz * dz);

        // 对齐 C++：命中判定使用"目标半径"。
        double targetRadius = safeCollisionRadius(target);
        double distToHit = dist - targetRadius;
        if (distToHit < 0) {
            distToHit = 0;
        }

        // 瞬时命中
        if (moveDist <= 0.0) {
            queueHit(target);
            p.ended = true;
            return;
        }

        if (moveDist >= distToHit) {
            queueHit(target);
            p.ended = true;
            return;
        }

        // 继续追踪
        if (dist <= 1e-9) {
            // 距离极小，给个默认方向避免 NaN
            p.dirX = 1;
            p.dirZ = 0;
        } else {
            double inv = 1.0 / dist;
            p.dirX = dx * inv;
            p.dirZ = dz * inv;
        }

        p.x += p.dirX * moveDist;
        p.z += p.dirZ * moveDist;
    }

    private void updateBounce(Projectile p, EffectConfig.FlyEmitType emitType, long nowMillis, double moveDist) {
        GameUnit target = p.target;
        if (target == null || target.isDead() || target.isDestroyed() || !isTargetAllowed(target)) {
            p.ended = true;
            return;
        }
        Position tp = resolveOnHitPosition(target);
        if (tp == null) {
            p.ended = true;
            return;
        }

        double dx = tp.getX() - p.x;
        double dz = tp.getZ() - p.z;
        double dist = Math.sqrt(dx * dx + dz * dz);

        double targetRadius = safeCollisionRadius(target);
        double distToHit = dist - targetRadius;
        if (distToHit < 0) {
            distToHit = 0;
        }

        if (moveDist <= 0.0) {
            // 瞬时命中
            onBounceHit(p, target, tp, emitType, nowMillis);
            p.ended = true;
            return;
        }

        if (moveDist >= distToHit) {
            onBounceHit(p, target, tp, emitType, nowMillis);
            p.ended = true;
            return;
        }

        // 继续追踪
        if (dist <= 1e-9) {
            p.dirX = 1;
            p.dirZ = 0;
        } else {
            double inv = 1.0 / dist;
            p.dirX = dx * inv;
            p.dirZ = dz * inv;
        }

        p.x += p.dirX * moveDist;
        p.z += p.dirZ * moveDist;
    }

    private void onBounceHit(Projectile p,
        GameUnit hitTarget,
        Position hitPos,
        EffectConfig.FlyEmitType emitType,
        long nowMillis) {
        if (p == null || hitTarget == null || hitPos == null) {
            return;
        }

        // 1) 命中结算（对齐 C++：先入命中队列，下一帧统一展开）
        queueHit(hitTarget);

        // 2) 判断是否需要继续弹跳（对齐 C++：判断发生在"把本次命中写入历史"之前）
        int maxBounce = Math.max(0, config.getBounceMaxCount());
        boolean canRepeat = emitType == EffectConfig.FlyEmitType.BOUNCE;

        if (p.hitHistoryCount < maxBounce) {
            // 对齐 C++：命中目标追加到历史（repeat 也追加）
            int nextHistoryCount = p.hitHistoryCount + 1;

            Set<Long> nextHitSet = null;
            if (!canRepeat) {
                // no-repeat：把本次命中加入去重集合，下一跳继承
                p.hitTargets.add(hitTarget.getObjectId());
                nextHitSet = new HashSet<>(p.hitTargets);
            }

            GameUnit next =
                findNextBounceTarget(hitPos, hitTarget, nextHitSet != null ? nextHitSet : p.hitTargets, canRepeat);
            Position nextOnHitPos = resolveOnHitPosition(next);
            if (next != null && !next.isDead() && !next.isDestroyed() && nextOnHitPos != null) {
                Projectile np = new Projectile();
                np.projectileId = allocProjectileId();
                np.x = hitPos.getX();
                np.z = hitPos.getZ();

                Vector3 nd = directionTo(np.x, np.z, nextOnHitPos);
                np.dirX = nd.getX();
                np.dirZ = nd.getZ();

                np.launchTimeMillis = nowMillis;
                np.nextAreaEffectTimeMillis = nowMillis;
                np.ended = false;
                np.turningBack = false;
                np.hitHistoryCount = nextHistoryCount;

                if (!canRepeat && nextHitSet != null) {
                    np.hitTargets.addAll(nextHitSet);
                } else {
                    // repeat：不需要去重，但仍可用于 Direct/Boomerang 风格的"同目标不重复命中"兜底
                    np.hitTargets.addAll(p.hitTargets);
                }

                np.target = next;

                // 对齐 C++：新投射物从"本次命中目标"作为起点进行表现同步。
                notifyNewEmitObject(hitTarget, np, nd, next);
                projectiles.add(np);
            }
        }
    }

    private void updateDirect(Projectile p,
        long nowMillis,
        double moveDist,
        boolean penetrate,
        boolean canRepeatHit) {
        if (p == null || p.ended) {
            return;
        }

        // 1) 碰撞检测（对齐 C++：先检测，再移动）
        List<GameUnit> hit = collectHitTargetsAtPoint(p.x, p.z, penetrate, canRepeatHit, p);
        if (!hit.isEmpty()) {
            for (GameUnit t : hit) {
                if (t == null || t.isDead() || t.isDestroyed()) {
                    continue;
                }
                queueHit(t);
            }

            if (!penetrate) {

                p.ended = true;
                return;
            }
        }

        // 2) 推进
        if (moveDist > 0.0) {
            p.x += p.dirX * moveDist;
            p.z += p.dirZ * moveDist;
        }
    }

    private void updateBoomerang(Projectile p, long nowMillis, double moveDist, int lifeMs) {
        if (p == null || p.ended) {
            return;
        }

        if (!p.turningBack) {
            // 前飞阶段：lifeTime 到期则转向回旋
            if (lifeMs > 0 && (p.launchTimeMillis + (long) lifeMs) < nowMillis) {
                p.turningBack = true;
                p.hitTargets.clear();

                // 对齐 C++：转向事件下行（直接调用 sendMsgToAllWatcher）
                if (identity != null && caster != null && config != null) {
                    long guid = caster.getObjectId();
                    com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.NotifySkillModelEmitTurn msg =
                        com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.NotifySkillModelEmitTurn.newBuilder()
                            .setMsgid(
                                GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelEmitTurn)
                            .setGuid(guid)
                            .setEffectid(config.getEffectId())
                            .setProgectid(p.projectileId)
                            .build();

                    outbound.sendMsgToAllWatcher(guid, msg,
                        GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelEmitTurn_VALUE);
                }
                return;
            }

            updateDirect(p, nowMillis, moveDist, config.isProjectilePenetrate(), false);
            return;
        }

        // 回旋返回阶段：追踪 caster，并沿途做碰撞检测（对齐 C++ 回旋分支）。
        Position cp = resolveOnHitPosition(caster);
        if (caster == null || caster.isDead() || caster.isDestroyed() || cp == null) {
            p.ended = true;
            return;
        }

        double dx = cp.getX() - p.x;
        double dz = cp.getZ() - p.z;
        double dist = Math.sqrt(dx * dx + dz * dz);

        double casterRadius = safeCollisionRadius(caster);
        double distToReturn = dist - casterRadius;
        if (distToReturn < 0) {
            distToReturn = 0;
        }

        if (moveDist <= 0.0) {
            p.ended = true;
            return;
        }

        // 更新方向朝向 caster
        if (dist <= 1e-9) {
            p.dirX = 1;
            p.dirZ = 0;
        } else {
            double inv = 1.0 / dist;
            p.dirX = dx * inv;
            p.dirZ = dz * inv;
        }

        // 1) 先检测碰撞
        List<GameUnit> hit = collectHitTargetsAtPoint(p.x, p.z, config.isProjectilePenetrate(), false, p);
        if (!hit.isEmpty()) {
            for (GameUnit t : hit) {
                if (t == null || t.isDead()) {
                    continue;
                }
                queueHit(t);
            }
            if (!config.isProjectilePenetrate()) {

                p.ended = true;
                return;
            }
        }

        // 2) 回到手上：结束（不触发命中链）
        if (moveDist >= distToReturn) {
            p.ended = true;
            return;
        }

        // 3) 推进
        p.x += p.dirX * moveDist;
        p.z += p.dirZ * moveDist;
    }

    private void updateArea(Projectile p, long nowMillis, double moveDist) {
        if (p == null || p.ended) {
            return;
        }

        int interval = Math.max(1, config.getIntervalTime());

        // 对齐 C++：按固定步长推进 nextEffectTime（不是每次都 set=nowMillis）
        if (nowMillis >= p.nextAreaEffectTimeMillis) {
            p.nextAreaEffectTimeMillis += interval;

            // Area：默认穿透 + 可重复命中
            List<GameUnit> hit = collectHitTargetsAtPoint(p.x, p.z, true, true, p);
            for (GameUnit t : hit) {
                if (t == null || t.isDead() || t.isDestroyed()) {
                    continue;
                }
                queueHit(t);
            }

        }

        // 推进
        if (moveDist > 0.0) {
            p.x += p.dirX * moveDist;
            p.z += p.dirZ * moveDist;
        }
    }

    private List<GameUnit> collectHitTargetsAtPoint(double x,
        double z,
        boolean penetrate,
        boolean canRepeatHit,
        Projectile p) {
        if (identity == null || caster == null || config == null || p == null) {
            return Collections.emptyList();
        }

        double projR = Math.max(0.0, config.getProjectileCollideRadius());

        List<GameUnit> out = new ArrayList<>();

        for (GameUnit u : unitLookup.getAllUnits()) {
            if (u == null || u == caster) {
                continue;
            }
            if (u.isDead() || u.isDestroyed()) {
                continue;
            }
            if (!isTargetAllowed(u)) {
                continue;
            }
            Position up = GameObjectService.getPosition(u);
            if (up == null) {
                continue;
            }

            double ur = safeCollisionRadius(u);
            double rr = projR + ur;

            double dx = up.getX() - x;
            double dz = up.getZ() - z;
            if ((dx * dx + dz * dz) > rr * rr) {
                continue;
            }

            // 不允许重复命中：同目标只处理一次
            if (!canRepeatHit) {
                if (p.hitTargets.contains(u.getObjectId())) {
                    continue;
                }
                p.hitTargets.add(u.getObjectId());
            }

            out.add(u);

            if (!penetrate) {
                break;
            }
        }

        return out;
    }

    private void queueHit(GameUnit hitTarget) {
        if (hitTarget == null) {
            return;
        }
        pendingHits.add(new PendingHit(hitTarget));
    }

    private void processPendingHits(long nowMillis) {
        if (pendingHits.isEmpty()) {
            return;
        }

        List<PendingHit> copy = new ArrayList<>(pendingHits);
        pendingHits.clear();

        for (PendingHit h : copy) {
            if (h == null || h.target == null || h.target.isDead() || h.target.isDestroyed()) {
                continue;
            }
            triggerHit(h.target, nowMillis);
        }
    }

    private void triggerHit(GameUnit hitTarget, long nowMillis) {
        if (caster == null || hitTarget == null || config == null) {
            return;
        }

        BattleNotifyGateway notifier = notifyGateway != null ? notifyGateway : resolveBattleSession();

        if (notifier != null) {
            notifier.notifySkillModelHitTarget(caster.getObjectId(), config.getEffectId(),
                hitTarget.getObjectId());
        }

        // 统一走基类封装：命中被动触发 + hitNextEffects 展开
        triggerHitNextEffects(hitTarget, nowMillis);
    }

    private void notifyNewEmitObject(GameUnit startUnit, Projectile p, Vector3 dir, GameUnit target) {
        if (identity == null || startUnit == null || p == null || dir == null || config == null) {
            return;
        }
        long guid = startUnit.getObjectId();
        long targGuid = (target != null) ? target.getObjectId() : 0L;
        Position tarPos = resolveOnHitPosition(target);

        // 对齐 C++：构建 EmitSkill 协议并调用 SendMsgToAllWatcher
        int angle = com.gzc.just.play.last.war.sceneserver.battle.util.BattleMath.calcAngleRadTimes10000(dir);
        com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.EmitSkill.Builder b =
            com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.EmitSkill.newBuilder()
                .setMsgid(
                    com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelEmit)
                .setGuid(guid)
                .setEffectid(config.getEffectId())
                .setUniqueid(p.projectileId)
                .setDir(com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.Dir.newBuilder().setAngle(angle).build())
                .setIfAbsorbSkill(false);

        if (targGuid > 0) {
            b.setTarguid(targGuid);
        }
        if (tarPos != null) {
            b.setTarpos(com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.Pos.newBuilder()
                .setX((int) Math.round(tarPos.getX()))
                .setZ((int) Math.round(tarPos.getZ()))
                .build());
        }

        outbound.sendMsgToAllWatcher(guid, b.build(),
            com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelEmit_VALUE);
    }

    private void notifyDestroyIfNeeded(Projectile p, EffectConfig.FlyEmitType emitType) {
        if (p == null || !p.ended || p.destroyNotified || identity == null || caster == null) {
            return;
        }

        // 对齐 C++：只有 Direct/Boomerang/Area/AutoFind 才会下行 Destroy。
        boolean should = (emitType == EffectConfig.FlyEmitType.DIRECT
            || emitType == EffectConfig.FlyEmitType.BOOMERANG
            || emitType == EffectConfig.FlyEmitType.AREA
            || emitType == EffectConfig.FlyEmitType.AUTO_FIND);

        if (!should) {
            return;
        }

        // 对齐 C++：构建 DestroyEmitEffect 协议并调用 SendMsgToAllWatcher
        long anchorGuid = caster.getObjectId();
        com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.DestroyEmitEffect msg =
            com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.DestroyEmitEffect.newBuilder()
                .setMsgid(
                    GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelEmitDestroy)
                .setUniqueid(p.projectileId)
                .build();

        outbound.sendMsgToAllWatcher(anchorGuid, msg,
            GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelEmitDestroy_VALUE);
        p.destroyNotified = true;
    }

    private int allocProjectileId() {
        return identity != null ? identity.nextUniqueEffectId() : 0;
    }

    private GameUnit selectPrimaryTarget() {
        if (targets == null || targets.isEmpty()) {
            return null;
        }
        for (GameUnit t : targets) {
            if (t == null || t.isDead() || t.isDestroyed()) {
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
        if (identity == null || caster == null || config == null) {
            return Collections.emptyList();
        }

        // 对齐 C++：AutoFind 使用 FlyPar2；这里复用 bounceSearchRange 字段。
        float sr = Math.max(0f, config.getBounceSearchRange());
        if (sr <= 0f) {
            sr = Math.max(0f, config.getRange());
        }
        double sr2 = (double) sr * (double) sr;

        Position cp = GameObjectService.getPosition(caster);
        if (cp == null) {
            return Collections.emptyList();
        }

        List<GameUnit> out = new ArrayList<>();
        for (GameUnit u : unitLookup.getAllUnits()) {
            if (u == null || u == caster || u.isDead() || u.isDestroyed()) {
                continue;
            }
            if (!isTargetAllowed(u)) {
                continue;
            }
            if (sr > 0f) {
                Position up = GameObjectService.getPosition(u);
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
        if (identity == null || caster == null || config == null || from == null) {
            return null;
        }

        float r = Math.max(0f, config.getBounceSearchRange());
        double r2 = (double) r * (double) r;

        List<GameUnit> candidates = new ArrayList<>();
        for (GameUnit u : unitLookup.getAllUnits()) {
            if (u == null || u == caster || u == except || u.isDead() || u.isDestroyed()) {
                continue;
            }
            if (!isTargetAllowed(u)) {
                continue;
            }
            if (!canRepeat && hitSet != null && hitSet.contains(u.getObjectId())) {
                continue;
            }
            Position up = GameObjectService.getPosition(u);
            if (up == null) {
                continue;
            }
            double dx = up.getX() - from.getX();
            double dz = up.getZ() - from.getZ();
            double d2 = dx * dx + dz * dz;
            if (r > 0f && d2 > r2) {
                continue;
            }
            candidates.add(u);
        }

        if (candidates.isEmpty()) {
            return null;
        }

        int pick = identity.nextRandomInt(candidates.size());
        if (pick < 0 || pick >= candidates.size()) {
            pick = 0;
        }
        return candidates.get(pick);
    }

    private Vector3 selectBaseDirection() {
        // 0) 先用链路层传入的 dir 快照（对齐 C++ AddEffectsFromCfg 的 m_cDir）。
        Vector3 d = getChainDir();
        if (d != null) {
            Vector3 nd = normalizeXZ(d);
            if (nd != null) {
                return nd;
            }
        }

        // 1) 再用 caster 朝向
        d = caster != null ? GameObjectService.getDirection(caster) : null;
        if (d != null) {
            Vector3 nd = normalizeXZ(d);
            if (nd != null) {
                return nd;
            }
        }

        // 2) 再用 caster.emitPos -> primaryTarget.onHitPos
        GameUnit t = selectPrimaryTarget();
        if (t != null) {
            Position cp = resolveEmitPosition(caster);
            Position tp = resolveOnHitPosition(t);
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
        return config != null && config.isTargetAllowed(caster, target);
    }

    private static Position resolveEmitPosition(GameUnit unit) {
        if (unit == null) {
            return null;
        }
        Position emitPos = GameUnitService.getEmitPosition(unit);
        return emitPos != null ? emitPos : GameObjectService.getPosition(unit);
    }

    private static Position resolveOnHitPosition(GameUnit unit) {
        if (unit == null) {
            return null;
        }
        Position onHitPos = GameUnitService.getOnHitPosition(unit);
        return onHitPos != null ? onHitPos : GameObjectService.getPosition(unit);
    }

    private static double safeCollisionRadius(GameUnit u) {
        if (u == null) {
            return 0.0;
        }
        try {
            double r = GameUnitService.getCollisionRadius(u);
            return r > 0 ? r : 0.0;
        } catch (Exception e) {
            return 0.0;
        }
    }
}
