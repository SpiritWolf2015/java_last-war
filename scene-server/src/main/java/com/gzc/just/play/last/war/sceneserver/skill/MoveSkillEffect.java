package com.gzc.just.play.last.war.sceneserver.skill;

import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.sceneserver.battle.system.GameObjectService;
import com.gzc.just.play.last.war.sceneserver.battle.system.GameUnitQueryService;
import com.gzc.just.play.last.war.sceneserver.battle.system.Vector3Service;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleNotifyGateway;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattlePlayerIntentLookup;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleUnitSpaceLookup;
import com.gzc.just.play.last.war.sceneserver.config.EffectConfig;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Vector3;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/** MoveSkillEffect：由 SkillEffectFactory 的匿名 SkillEffect 拆分出的顶层效果类。 */
public class MoveSkillEffect extends SkillEffect {

    private final GameUnitQueryService gameUnitQueryService = new GameUnitQueryService();

    private final GameObjectService gameObjectService = new GameObjectService();

    private final Vector3Service vector3Service = new Vector3Service();

    private static final Logger LOGGER = LoggerFactory.getLogger(MoveSkillEffect.class);

    private final SkillEffectFactory owner;

    private final EffectConfig config;

    private final GameUnit caster;

    private final List<GameUnit> targets;

    private final long currentTime;

    public MoveSkillEffect(SkillEffectFactory owner, EffectConfig config, GameUnit caster,
        List<GameUnit> targets, long currentTime) {
        super(config, caster, targets, currentTime);
        this.owner = owner;
        this.config = config;
        this.caster = caster;
        this.targets = targets;
        this.currentTime = currentTime;
    }

    private GameUnit movedUnit;

    /** Absolute：移动到的目标点。 */
    private Position absoluteTargetPos;

    /** FORCE 位移方向（单位向量）。 */
    private Vector3 forceDir;

    /** FORCE 位移速度（单位/秒）。 */
    private double forceSpeed;

    private boolean interrupted;

    @Override
    protected void onBegin() {
        try {
            int effectId = config.getEffectId();
            int moveType = config.getMoveType();

            // 选择被移动者：Self / Target
            movedUnit = caster;
            if (config.getMovedTargetType() == SkillConsts.MOVED_TARGET_TARGET) {
                GameUnit t = (targets != null && !targets.isEmpty()) ? targets.get(0) : null;
                if (t != null && !t.isDead() && owner.isTargetAllowed(config, caster, t)) {
                    movedUnit = t;
                }
            }

            if (movedUnit == null || movedUnit.isDead()) {
                suppressEndNextEffects = true;
                return;
            }
            BattlePlayerIntentLookup intent = gameUnitQueryService.getPlayerIntent(movedUnit);
            BattleUnitSpaceLookup space = gameUnitQueryService.getUnitSpace(movedUnit);
            BattleNotifyGateway notifyGateway = gameUnitQueryService.getNotifyGateway(movedUnit);
            Position begin = gameObjectService.getPosition(movedUnit);
            Position beginCopy =
                begin != null ? new Position(begin.getX(), begin.getY(), begin.getZ()) : null;
            Vector3 beginDir = gameObjectService.getDirection(movedUnit);

            int speed = config.getMoveSpeed();
            int distanceCfg = config.getMoveDistance();

            // HOME：回城到出生点
            if (moveType == SkillConsts.MOVE_TYPE_HOME) {
                if (space != null) {
                    com.gzc.just.play.last.war.sceneserver.battle.world.HeroRuntime rt =
                        intent.getHeroRuntime(movedUnit.getObjectId());
                    if (rt != null) {

                        Position desired =
                            new Position(rt.getBornX(), movedUnit.getPosY(), rt.getBornZ());
                        Position finalPos = desired;
                        if (space != null) {
                            finalPos =
                                space.resetPos(desired, movedUnit.getObjectId(), true, true, 8);
                        }

                        if (notifyGateway != null && effectId > 0 && beginCopy != null) {
                            notifyGateway.notifySkillModelStartForceMoveTeleport(
                                movedUnit.getObjectId(), effectId, beginCopy, beginDir, finalPos);
                        }
                        gameUnitQueryService.getMovementAccess(movedUnit).teleportTo(movedUnit, finalPos);

                        // HOME 为立即结束：对齐 C++，在 Begin 内触发“结束链”并抑制 end() 二次触发。
                        triggerMoveEndChainInBegin(startTime);
                        suppressEndNextEffects = true;
                        return;
                    }
                }
                // 没有出生点信息则直接结束（不触发后续）。
                suppressEndNextEffects = true;
                return;
            }

            // 计算 dir/targetPos
            Vector3 dir = null;
            Position targetPos = null;

            if (moveType == SkillConsts.MOVE_TYPE_ABSOLUTE) {
                targetPos = computeAbsoluteTargetPos();
                if (targetPos == null) {
                    suppressEndNextEffects = true;
                    return;
                }

                // 如果配置了最大距离限制，超出则不生效（对齐 C++ 的保护性判定）。
                if (distanceCfg > 0 && beginCopy != null) {
                    double dx = targetPos.getX() - beginCopy.getX();
                    double dz = targetPos.getZ() - beginCopy.getZ();
                    double d = Math.sqrt(dx * dx + dz * dz);
                    if (d > distanceCfg) {
                        suppressEndNextEffects = true;
                        return;
                    }
                }

                dir = computeDirTo(targetPos);
                absoluteTargetPos = targetPos;

            } else if (moveType == SkillConsts.MOVE_TYPE_OPPOSITE) {
                dir = computeOppositeDir();
                if (dir == null) {
                    suppressEndNextEffects = true;
                    return;
                }
                // 目标点=当前位置+dir*distance
                Position cur = gameObjectService.getPosition(movedUnit);
                double cx = cur != null ? cur.getX() : movedUnit.getPosX();
                double cy = cur != null ? cur.getY() : movedUnit.getPosY();
                double cz = cur != null ? cur.getZ() : movedUnit.getPosZ();
                double dist = Math.max(0, distanceCfg);
                targetPos = new Position(cx + dir.getX() * dist, cy, cz + dir.getZ() * dist);
            } else {
                // 未知 moveType：直接结束
                suppressEndNextEffects = true;
                return;
            }

            if (dir == null) {
                suppressEndNextEffects = true;
                return;
            }

            // speed<=0：瞬移
            if (speed <= 0) {
                Position finalPos = targetPos;

                if (space != null) {
                    finalPos = resolveInstantMoveLanding(space, targetPos);
                    if (effectId > 0 && beginCopy != null) {
                        notifyGateway.notifySkillModelStartForceMoveTeleport(movedUnit.getObjectId(),
                            effectId, beginCopy, beginDir, finalPos);
                    }
                }

                gameUnitQueryService.getMovementAccess(movedUnit).teleportTo(movedUnit, finalPos);

                triggerMoveEndChainInBegin(startTime);
                suppressEndNextEffects = true;
                return;
            }

            // speed>0：强制位移
            forceSpeed = Math.max(0.0, speed);
            forceDir = vector3Service.normalized(dir);

            long durationMs;
            if (moveType == SkillConsts.MOVE_TYPE_OPPOSITE) {
                // Opposite：按 distance/speed 算持续时间
                durationMs = (long) Math.max(1, (Math.max(0, distanceCfg) * 1000.0) / forceSpeed);
            } else {
                // Absolute：按当前到目标点距离估算持续时间
                double d = 0.0;
                if (absoluteTargetPos != null) {
                    double dx = absoluteTargetPos.getX() - movedUnit.getPosX();
                    double dz = absoluteTargetPos.getZ() - movedUnit.getPosZ();
                    d = Math.sqrt(dx * dx + dz * dz);
                }
                durationMs = (long) Math.max(1, (d * 1000.0) / forceSpeed);
            }

            boolean ifImpact = (moveType == SkillConsts.MOVE_TYPE_OPPOSITE);

            boolean started =
                gameUnitQueryService.getMovementAccess(movedUnit)
                    .tryStartForceMove(movedUnit, effectId, forceDir,
                        forceSpeed, durationMs, ifImpact, this);
            if (!started) {
                // 起步即遇阻：视为中断，不触发结束链。
                interrupted = true;
                suppressEndNextEffects = true;
                return;
            }

            if (notifyGateway != null && effectId > 0 && beginCopy != null) {
                notifyGateway.notifySkillModelStartForceMove(movedUnit.getObjectId(),
                    effectId, beginCopy, forceDir, speed);
            }

        } catch (Exception e) {
            LOGGER.error("MOVE effect begin failed: effectId={}, effectName={}, caster={} moved={}",
                config.getEffectId(), config.getEffectName(), caster.getObjectId(),
                movedUnit != null ? movedUnit.getObjectId() : 0, e);
            suppressEndNextEffects = true;
        }
    }

    @Override
    protected boolean onUpdate(long currentTime, int tickSpan) {
        if (movedUnit == null || movedUnit.isDead()) {
            suppressEndNextEffects = true;
            return true;
        }

        // 中断：不触发结束链
        if (interrupted) {
            suppressEndNextEffects = true;
            return true;
        }

        // Absolute：到达/过冲即结束，并强行对齐到目标点
        if (config.getMoveType() == SkillConsts.MOVE_TYPE_ABSOLUTE && absoluteTargetPos != null) {
            if (gameUnitQueryService.isMoving(movedUnit)) {
                double dx = absoluteTargetPos.getX() - movedUnit.getPosX();
                double dz = absoluteTargetPos.getZ() - movedUnit.getPosZ();

                double dist = Math.sqrt(dx * dx + dz * dz);
                double canMoveDist = Math.max(0.0, forceSpeed) * (tickSpan / 1000.0);

                double dot = 0.0;
                if (forceDir != null) {
                    dot = dx * forceDir.getX() + dz * forceDir.getZ();
                }

                // 对齐 C++：dist <= canMoveDist/2 或发生过冲（dot<=0）则认为到达
                if ((canMoveDist > 0 && dist <= canMoveDist * 0.5) || dot <= 0.0) {
                    BattleUnitSpaceLookup space = gameUnitQueryService.getUnitSpace(movedUnit);
                    Position finalPos = absoluteTargetPos;
                    if (space != null) {
                        finalPos =
                            space.resetPos(absoluteTargetPos, movedUnit.getObjectId(), true, true, 8);
                    }

                    movedUnit.setPosX(finalPos.getX());
                    movedUnit.setPosY(finalPos.getY());
                    movedUnit.setPosZ(finalPos.getZ());

                    gameUnitQueryService.getMovementAccess(movedUnit).stopMove(movedUnit, true);
                    return true;
                }
            }
        }

        // 对齐 C++：若 FORCE 位移已停止（时间到/外部停止），则结束效果。
        if (!gameUnitQueryService.isMoving(movedUnit)) {
            // 如果不是我们主动 stop(true) 导致的停止，则视为中断
            if (config.getMoveType() == SkillConsts.MOVE_TYPE_ABSOLUTE
                || config.getMoveType() == SkillConsts.MOVE_TYPE_OPPOSITE) {
                // MoveHolder 回调会标记 interrupted；这里兜底一次。
                //（例如某些路径上 stopMove 先清理了 holder，再触发本 effect update）
                // 不做额外处理。
            }
            return true;
        }

        return false;
    }

    @Override
    protected void onEnd() {
        // 若效果生命周期结束但目标仍在 FORCE 位移中，视为被打断。
        if (movedUnit != null && gameUnitQueryService.isMoving(movedUnit)) {
            gameUnitQueryService.getMovementAccess(movedUnit).stopMove(movedUnit, false);
        }
    }

    @Override
    public void onForceMoveStopped(GameUnit unit, int effectId, boolean finished) {
        if (unit == null || movedUnit == null) {
            return;
        }
        if (unit.getObjectId() != movedUnit.getObjectId()) {
            return;
        }
        if (!finished) {
            interrupted = true;
        }
    }

    private Position resolveInstantMoveLanding(BattleUnitSpaceLookup space, Position targetPos) {
        if (space == null || targetPos == null) {
            return targetPos;
        }
        Position currentPos = gameObjectService.getPosition(movedUnit);
        if (currentPos == null) {
            currentPos = new Position(movedUnit.getPosX(), movedUnit.getPosY(), movedUnit.getPosZ());
        }
        if (config.getMoveType() == SkillConsts.MOVE_TYPE_ABSOLUTE
            || config.getMoveType() == SkillConsts.MOVE_TYPE_OPPOSITE) {
            Position byPath = space.getFirstFreePosByPath(targetPos,
                currentPos,
                movedUnit.getObjectId(),
                true,
                true);
            if (byPath != null) {
                return byPath;
            }
        }
        return space.resetPos(targetPos, movedUnit.getObjectId(), true, true, 8);
    }

    private Vector3 computeDirTo(Position pos) {
        if (pos == null) {
            return null;
        }
        double dx = pos.getX() - movedUnit.getPosX();
        double dz = pos.getZ() - movedUnit.getPosZ();
        double d2 = dx * dx + dz * dz;
        if (d2 <= 1e-12) {
            return new Vector3(1, 0, 0);
        }
        double d = Math.sqrt(d2);
        return new Vector3(dx / d, 0, dz / d);
    }

    private Position computeAbsoluteTargetPos() {
        int t = config.getMoveToTargetType();
        if (t == SkillConsts.MOVE_TO_SELF) {
            return gameObjectService.getPosition(caster);
        }
        if (t == SkillConsts.MOVE_TO_TARGET) {
            GameUnit tar = (targets != null && !targets.isEmpty()) ? targets.get(0) : null;
            return tar != null ? gameObjectService.getPosition(tar) : null;
        }
        if (t == SkillConsts.MOVE_TO_SKILL_TARGET) {
            // Java 当前没有显式的“技能点选坐标”，先用 startSkillUnit/targets 兜底。
            if (startSkillUnit != null) {
                return gameObjectService.getPosition(startSkillUnit);
            }
            GameUnit tar = (targets != null && !targets.isEmpty()) ? targets.get(0) : null;
            return tar != null ? gameObjectService.getPosition(tar) : null;
        }
        // 兜底：用目标点
        GameUnit tar = (targets != null && !targets.isEmpty()) ? targets.get(0) : null;
        return tar != null ? gameObjectService.getPosition(tar) : null;
    }

    private Vector3 computeOppositeDir() {
        int t = config.getMoveToTargetType();
        Vector3 base;

        if (t == SkillConsts.MOVE_TO_TARGET_ANGER) {
            base = gameObjectService.getDirection(movedUnit);
        } else if (t == SkillConsts.MOVE_TO_MASTER_ANGER) {
            base = gameObjectService.getDirection(caster);
        } else if (t == SkillConsts.MOVE_TO_HIT_ANGER) {
            // 对齐 C++ Hit_Anger：尽量用“施法者->受击者”方向作为击退方向。
            Position cp = gameObjectService.getPosition(caster);
            Position mp = gameObjectService.getPosition(movedUnit);
            if (cp != null && mp != null) {
                double dx = mp.getX() - cp.getX();
                double dz = mp.getZ() - cp.getZ();
                double d2 = dx * dx + dz * dz;
                if (d2 > 1e-12) {
                    double d = Math.sqrt(d2);
                    base = new Vector3(dx / d, 0, dz / d);
                } else {
                    base = gameObjectService.getDirection(movedUnit);
                }
            } else {
                base = gameObjectService.getDirection(movedUnit);
            }
        } else if (t == SkillConsts.MOVE_TO_SELF) {
            base = gameObjectService.getDirection(movedUnit);
        } else {
            base = gameObjectService.getDirection(movedUnit);
        }

        if (base == null) {
            base = new Vector3(1, 0, 0);
        }
        Vector3 b = new Vector3(base.getX(), 0, base.getZ());
        vector3Service.normalize(b);

        int ang = config.getMoveAngleDeg();
        double rad = Math.toRadians(ang);
        double cos = Math.cos(rad);
        double sin = Math.sin(rad);
        double x = b.getX() * cos - b.getZ() * sin;
        double z = b.getX() * sin + b.getZ() * cos;
        Vector3 out = new Vector3(x, 0, z);
        vector3Service.normalize(out);
        return out;
    }

    private void triggerMoveEndChainInBegin(long nowMillis) {
        // MoveCfg 的 asSkillModelList 语义对应“结束链”，这里在 Begin 内显式触发并抑制 end() 重复触发。
        if (config != null && config.getEndNextEffects() != null
            && !config.getEndNextEffects().isEmpty()) {
            triggerNextEffectCfgs(config.getEndNextEffects(), targets, nowMillis, startSkillUnit);
        } else {
            triggerNextEffects(config != null ? config.getEndNextEffectIds() : null, targets, nowMillis,
                startSkillUnit);
        }
    }
}
