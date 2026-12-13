package com.gzc.just.play.last.war.sceneserver.skill;

import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.sceneserver.battle.system.GameObjectService;
import com.gzc.just.play.last.war.sceneserver.battle.system.GameUnitQueryService;
import com.gzc.just.play.last.war.sceneserver.battle.system.Vector3Service;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleNotifyGateway;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleUnitSpaceLookup;
import com.gzc.just.play.last.war.sceneserver.config.EffectConfig;
import com.gzc.just.play.last.war.sceneserver.config.TargetType;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Vector3;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.move.astar.GridNavMap;

/** TeleportSkillEffect：由 SkillEffectFactory 的匿名 SkillEffect 拆分出的顶层效果类。 */
public class TeleportSkillEffect extends SkillEffect {

    private final GameUnitQueryService gameUnitQueryService = new GameUnitQueryService();

    private final GameObjectService gameObjectService = new GameObjectService();

    private final Vector3Service vector3Service = new Vector3Service();

    private static final Logger LOGGER = LoggerFactory.getLogger(TeleportSkillEffect.class);

    private final SkillEffectFactory owner;

    private final EffectConfig config;

    private final GameUnit caster;

    private final List<GameUnit> targets;

    private final long currentTime;

    public TeleportSkillEffect(SkillEffectFactory owner, EffectConfig config, GameUnit caster,
        List<GameUnit> targets, long currentTime) {
        super(config, caster, targets, currentTime);
        this.owner = owner;
        this.config = config;
        this.caster = caster;
        this.targets = targets;
        this.currentTime = currentTime;
    }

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

                if (config.getTargetType() == TargetType.SELF) {
                    Vector3 d = gameObjectService.getDirection(caster);
                    if (d == null) {
                        d = new Vector3(1, 0, 0);
                    }
                    vector3Service.normalize(d);
                    BattleNotifyGateway s = gameUnitQueryService.getNotifyGateway(caster);
                    boolean started =
                        gameUnitQueryService.getMovementAccess(caster).tryStartForceMove(caster,
                            config.getEffectId(), d, speed,
                            durationMs, true, null);
                    if (started && s != null) {
                        s.notifySkillModelStartForceMove(caster.getObjectId(), config.getEffectId(),
                            gameObjectService.getPosition(caster), d, (int) Math.round(speed));
                    }

                } else {
                    Position casterPos = gameObjectService.getPosition(caster);
                    boolean pushAway = rawDistance < 0;
                    for (GameUnit target : targets) {
                        if (target == null || target.isDead()) {
                            continue;
                        }

                        Position tp = gameObjectService.getPosition(target);
                        double dx =
                            pushAway ? (tp.getX() - casterPos.getX()) : (casterPos.getX() - tp.getX());
                        double dz =
                            pushAway ? (tp.getZ() - casterPos.getZ()) : (casterPos.getZ() - tp.getZ());
                        Vector3 d = new Vector3((float) dx, 0f, (float) dz);
                        if (d.getX() == 0 && d.getZ() == 0) {
                            d = new Vector3(1, 0, 0);
                        }
                        vector3Service.normalize(d);
                        BattleNotifyGateway s = gameUnitQueryService.getNotifyGateway(target);
                        boolean started =
                            gameUnitQueryService.getMovementAccess(target).tryStartForceMove(target,
                                config.getEffectId(), d, speed,
                                durationMs, true, null);
                        if (started && s != null) {
                            s.notifySkillModelStartForceMove(target.getObjectId(), config.getEffectId(),
                                gameObjectService.getPosition(target), d, (int) Math.round(speed));
                        }

                    }
                }
                return;
            }

            // duration<=0：瞬移
            if (config.getTargetType() == TargetType.SELF) {
                Position dst = computeForwardDestination(caster, distance);
                teleportUnit(caster, dst);
            } else {
                Position casterPos = gameObjectService.getPosition(caster);
                Position dst = new Position(casterPos.getX(), casterPos.getY(), casterPos.getZ());
                for (GameUnit target : targets) {
                    if (target == null || target.isDead()) {
                        continue;
                    }
                    teleportUnit(target, dst);
                }
            }

        } catch (Exception e) {
            LOGGER.error("TELEPORT effect failed: effectId={}, effectName={}, caster={}",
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

        // 下行 Teleport 表现协议（对齐 C++ NotifyTeleportToGC）。
        BattleNotifyGateway s = gameUnitQueryService.getNotifyGateway(unit);
        if (s != null && config.getEffectId() > 0) {
            Position begin = gameObjectService.getPosition(unit);
            Position beginCopy =
                begin != null ? new Position(begin.getX(), begin.getY(), begin.getZ()) : null;
            Vector3 beginDir = gameObjectService.getDirection(unit);
            s.notifySkillModelStartForceMoveTeleport(unit.getObjectId(), config.getEffectId(),
                beginCopy, beginDir, finalPos);
        }

        gameUnitQueryService.getMovementAccess(unit).teleportTo(unit, finalPos);

    }

    private Position adjustTeleportDestination(GameUnit unit, Position desired) {
        // 优先使用 battle/session 的统一入口做落点修正（对齐 C++ GetAroundFreePos/ResetPos）。
        BattleUnitSpaceLookup s = gameUnitQueryService.getUnitSpace(unit);
        if (s != null) {
            // TELEPORT 不做动态阻挡修正（避免“瞬移到敌人身边”被推开），仅修正静态阻挡。
            return s.resetPos(desired, unit.getObjectId(), true, false, 8);
        }

        // 兜底：无 battle/session 时只做静态格子检查。
        GridNavMap navMap = gameUnitQueryService.getNavMap(unit);
        if (navMap == null) {
            return desired;
        }

        int tx = navMap.toCellX(desired.getX());
        int ty = navMap.toCellY(desired.getZ());
        if (!navMap.isStaticBlocked(tx, ty)) {
            return desired;
        }

        // 小半径 ring 搜索最近可落点
        int maxRadius = 8;
        double bestD2 = Double.MAX_VALUE;
        int bestX = -1;
        int bestY = -1;

        for (int r = 1; r <= maxRadius; r++) {
            boolean foundInRing = false;
            for (int dx = -r; dx <= r; dx++) {
                for (int dy = -r; dy <= r; dy++) {
                    if (Math.abs(dx) != r && Math.abs(dy) != r) {
                        continue;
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
        Position cur = gameObjectService.getPosition(unit);
        if (distance <= 0) {
            return cur;
        }

        Vector3 dir = gameObjectService.getDirection(unit);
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
}
