package com.gzc.just.play.last.war.sceneserver.process;

import java.util.ArrayList;
import java.util.List;
import javax.inject.Inject;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.common.layer.process.ProcessService;
import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleModelConsts;
import com.gzc.just.play.last.war.sceneserver.battle.model.UnitMovementState;
import com.gzc.just.play.last.war.sceneserver.battle.move.BattleMoveConsts;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleUnitImpactService;
import com.gzc.just.play.last.war.sceneserver.battle.system.GameUnitQueryAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleEffectChainAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleNotifyGateway;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattlePojoAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleUnitLookup;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleUnitSpaceLookup;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleValueFactoryAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameObjectAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameUnitNotifyAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameUnitWriteAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.Vector3Access;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Vector3;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.ImpactType;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.MoveHolder;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.MoveMode;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.UnitConsts;
import com.gzc.just.play.last.war.sceneserver.move.astar.AStarConsts;
import com.gzc.just.play.last.war.sceneserver.move.astar.AStarPathFinder;
import com.gzc.just.play.last.war.sceneserver.move.astar.AStarPathResult;
import com.gzc.just.play.last.war.sceneserver.move.astar.Cell;
import com.gzc.just.play.last.war.sceneserver.move.astar.CircleDynamicBlockProvider;
import com.gzc.just.play.last.war.sceneserver.move.astar.CircleObstacle;
import com.gzc.just.play.last.war.sceneserver.move.astar.DynamicBlockProvider;
import com.gzc.just.play.last.war.sceneserver.move.astar.GridNavMap;
import com.gzc.just.play.last.war.sceneserver.move.astar.Options;
import com.gzc.just.play.last.war.sceneserver.move.astar.WorldPoint;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillManager;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillTriggerType;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessAStarPathResultQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameUnitQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessPositionQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessWorldPointWriteDao;

/**
 * 战斗单位移动逻辑服务：承接从 GameUnit 贫血化迁出的移动状态变更逻辑。
 *
 * <p>批次 5a 只承接 4 个独立入口（stopMove×2 / teleportTo / markPathFindFailed）；
 * 起步链、updateMove tick 与 7 个寻路 / 碰撞 helper 属于强耦合的移动状态机，留 5b
 * 连同 UnitMovementState 值对象一起整体迁移。无状态，由本场 BattleSession 持有，
 * 调用方经 BattleMovementAccess 窄接口访问，不提供跨战斗的全局反查入口。
 */
@BattleScope
public class BattleUnitMovementService implements ProcessService, ProcessUnitMovementAccess {

    /** 战斗内值对象构造能力，由编译期图注入。 */
    private final BattleValueFactoryAccess battleValueFactoryAccess;

    /** 纯函数服务 / dao，由编译期图注入。 */
    private final BattleUnitImpactService battleUnitImpactService;

    /** 纯函数服务 / dao，由编译期图注入。 */
    private final ProcessPositionQueryDao processPositionQueryDao;

    /** 场景对象读写窄接口，由编译期图注入。 */
    private final GameObjectAccess gameObjectAccess;

    /** 单位运行态具名写入窄接口，由编译期图注入。 */
    private final GameUnitWriteAccess gameUnitWriteAccess;

    /** 单位运行态查询窄接口，由编译期图注入。 */
    private final GameUnitQueryAccess gameUnitQueryAccess;

    /** GameUnit 运行态查询 dao，由编译期图注入。 */
    private final ProcessGameUnitQueryDao processGameUnitQueryDao;

    /** 战斗内 pojo 只读查询窄接口，由编译期图注入。 */
    private final BattlePojoAccess battlePojoAccess;

    /** 向量运算窄接口，由编译期图注入本场实现。 */
    private final Vector3Access vector3Access;

    /** 单位事件通知窄接口，由编译期图注入本场实现。 */
    private final GameUnitNotifyAccess gameUnitNotifyAccess;

    private static final Logger LOGGER = LoggerFactory.getLogger(BattleUnitMovementService.class);

    private final Options aStarOptions = createAStarOptions();

    private final UnitCapabilityProviderAccess capabilityProvider;

    private final ProcessAStarPathResultQueryDao pathResultQueryDao;

    private final ProcessWorldPointWriteDao processWorldPointWriteDao;

    /** A* 寻路算法实例，由编译期图注入，替代原有静态调用入口。 */
    private final AStarPathFinder pathFinder;

    @Inject
    public BattleUnitMovementService(UnitCapabilityProviderAccess capabilityProvider,
        ProcessAStarPathResultQueryDao pathResultQueryDao,
        ProcessWorldPointWriteDao processWorldPointWriteDao,
        AStarPathFinder pathFinder,
        GameUnitNotifyAccess gameUnitNotifyAccess,
        Vector3Access vector3Access,
        BattlePojoAccess battlePojoAccess,
        ProcessGameUnitQueryDao processGameUnitQueryDao,
        GameUnitQueryAccess gameUnitQueryAccess, GameUnitWriteAccess gameUnitWriteAccess,
        GameObjectAccess gameObjectAccess, ProcessPositionQueryDao processPositionQueryDao,
        BattleUnitImpactService battleUnitImpactService,
        BattleValueFactoryAccess battleValueFactoryAccess) {
        this.battleValueFactoryAccess = battleValueFactoryAccess;

        this.battleUnitImpactService = battleUnitImpactService;
        this.processPositionQueryDao = processPositionQueryDao;
        this.gameObjectAccess = gameObjectAccess;
        this.gameUnitWriteAccess = gameUnitWriteAccess;
        this.gameUnitQueryAccess = gameUnitQueryAccess;
        this.processGameUnitQueryDao = processGameUnitQueryDao;
        this.battlePojoAccess = battlePojoAccess;
        this.vector3Access = vector3Access;
        this.gameUnitNotifyAccess = gameUnitNotifyAccess;
        this.capabilityProvider = java.util.Objects.requireNonNull(capabilityProvider,
            "capabilityProvider");
        this.pathResultQueryDao = pathResultQueryDao;
        this.processWorldPointWriteDao = processWorldPointWriteDao;
        this.pathFinder = pathFinder;
    }

    private Options createAStarOptions() {
        Options opt = new Options();
        opt.maxExpandedNodes = 3000;
        opt.maxOpenSize = 200;
        opt.maxPathLength = 120;
        opt.nearTargetManhattanDist = 2;
        return opt;
    }

    /** 停止移动，对齐迁移前 GameUnit.stopMove()。 */
    @Override
    public void stopMove(GameUnit unit) {
        boolean finished = gameUnitQueryAccess.getMoveMode(unit) != MoveMode.FORCE;
        stopMove(unit, finished);
    }

    /** 停止移动并指明是否正常结束，对齐迁移前 GameUnit.stopMove(boolean)。 */
    @Override
    public void stopMove(GameUnit unit, boolean finished) {
        boolean wasMoving = gameUnitQueryAccess.isMoving(unit);
        MoveMode prevMode = gameUnitQueryAccess.getMoveMode(unit);
        int effectId = gameUnitQueryAccess.getForceMoveEffectId(unit);
        MoveHolder holder = capabilityProvider.getMoveHolder(unit);

        gameUnitWriteAccess.setMoving(unit, false);
        gameUnitWriteAccess.setMoveMode(unit, MoveMode.NONE);
        gameUnitWriteAccess.setHasMoveTarget(unit, false);
        boolean prevForceImpact = gameUnitQueryAccess.isForceMoveImpact(unit);

        gameUnitWriteAccess.setForceMoveEndTimeMillis(unit, 0);
        gameUnitWriteAccess.setForceMoveSpeed(unit, 0);
        gameUnitWriteAccess.setForceMoveImpact(unit, true);
        gameUnitWriteAccess.setMovePath(unit, null);
        gameUnitWriteAccess.setMovePathIndex(unit, 0);

        // 对齐 C++：FORCE 位移结束（包含遇阻/被打断）时，最终落点需要做 ResetPos。
        if (prevMode == MoveMode.FORCE) {
            BattleUnitSpaceLookup session = processGameUnitQueryDao.queryBattleSession(unit);
            if (session != null) {
                Position desired = battleValueFactoryAccess.position(processGameUnitQueryDao.queryPosX(unit),
                    processGameUnitQueryDao.queryPosY(unit), processGameUnitQueryDao.queryPosZ(unit));
                boolean checkDynamic = prevForceImpact;
                Position fixed =
                    session.resetPos(desired, processGameUnitQueryDao.queryObjectId(unit), true, checkDynamic, 8);
                if (fixed != null) {
                    processGameUnitQueryDao.updatePosX(unit, processPositionQueryDao.queryX(fixed));
                    processGameUnitQueryDao.updatePosY(unit, processPositionQueryDao.queryY(fixed));
                    processGameUnitQueryDao.updatePosZ(unit, processPositionQueryDao.queryZ(fixed));
                }
            }
        }

        // 对齐 C++ EndAction_Controled：FORCE 位移结束后回收 Controlled 状态。
        if (prevMode == MoveMode.FORCE && gameUnitQueryAccess.isForceMoveAppliedControl(unit)) {
            gameUnitWriteAccess.setUnderControl(unit, false);
            gameUnitWriteAccess.setForceMoveAppliedControl(unit, false);
        }

        // 对齐 C++ NotifyStopMoveToGC：StopForceMove 只在“正常结束”时下发。
        if (wasMoving && prevMode == MoveMode.FORCE && effectId > 0 && finished) {
            BattleNotifyGateway session = processGameUnitQueryDao.queryBattleSession(unit);
            if (session != null) {
                session.notifySkillModelStartForceMoveStop(processGameUnitQueryDao.queryObjectId(unit), effectId,
                    battleValueFactoryAccess.position(processGameUnitQueryDao.queryPosX(unit),
                        processGameUnitQueryDao.queryPosY(unit), processGameUnitQueryDao.queryPosZ(unit)));
            }
        }

        // MoveHolder 回调。
        if (wasMoving && prevMode == MoveMode.FORCE && holder != null) {
            try {
                holder.onForceMoveStopped(unit, effectId, finished);
            } catch (Exception e) {
                LOGGER.warn("MoveHolder onForceMoveStopped failed: unit={} effectId={} finished={}",
                    processGameUnitQueryDao.queryObjectId(unit), effectId, finished, e);
            }
        }

        gameUnitWriteAccess.setForceMoveEffectId(unit, 0);
        capabilityProvider.setMoveHolder(unit, null);

        LOGGER.debug("Unit {} stopped moving (prevMode={}, finished={})", processGameUnitQueryDao.queryObjectId(unit),
            prevMode, finished);
    }

    /** 瞬移到指定位置，对齐迁移前 GameUnit.teleportTo(Position)。 */
    @Override
    public void teleportTo(GameUnit unit, Position dst) {
        if (dst == null) {
            return;
        }
        // 对齐 C++：Teleport/安放落点统一走 ResetPos，避免落在阻挡格/与站立单位重叠导致穿模。
        Position finalPos = dst;
        BattleUnitSpaceLookup session = processGameUnitQueryDao.queryBattleSession(unit);
        if (session != null) {
            finalPos = session.resetPos(dst, processGameUnitQueryDao.queryObjectId(unit), true, true, 8);
        }
        gameObjectAccess.setPosition(unit, finalPos);
        // Teleport 会打断已有移动（尤其是技能 FORCE 位移），对齐 C++：不应视为“正常结束”。
        stopMove(unit, false);
        gameUnitNotifyAccess.notifyMoved(unit);
    }

    /** 标记寻路失败时间，对齐迁移前 GameUnit.markPathFindFailed(long)。 */
    @Override
    public void markPathFindFailed(GameUnit unit, long nowMillis) {
        gameUnitWriteAccess.setLastPathFailStartTimeMillis(unit, nowMillis);
    }

    public void startMove(GameUnit unit, Vector3 direction, double speed) {
        UnitMovementState state = battlePojoAccess.getMovement(unit);
        if (!processGameUnitQueryDao.queryAlive(unit) || processGameUnitQueryDao.queryDead(unit)) {
            return;
        }
        if (direction == null) {
            return;
        }

        // 对齐 C++：被控/眩晕/定身时，不允许自主移动（MoveDir）。
        if (gameUnitQueryAccess.isUnderControl(unit) || processGameUnitQueryDao.queryStunned(unit)
            || processGameUnitQueryDao.queryRooted(unit)) {
            return;
        }

        // DIR 移动会覆盖目标点移动意图，清理路径。

        state.movePath = null;
        state.movePathIndex = 0;

        state.moving = true;
        state.moveMode = MoveMode.DIR;
        state.hasMoveTarget = false;
        state.forceMoveEndTimeMillis = 0;
        state.forceMoveSpeed = 0;

        state.moveSpeed = Math.min(speed, state.speed);
        vector3Access.normalize(direction);
        Vector3 normalized = battleValueFactoryAccess.vector3(direction.x, direction.y, direction.z);
        gameObjectAccess.setDirection(unit, normalized);

        LOGGER.debug("Unit {} started moving (DIR), dir: {}, speed: {}", processGameUnitQueryDao.queryObjectId(unit),
            normalized,
            state.moveSpeed);

        // 对齐 C++ AskStartMoveDir：起步时立刻做一次 now+100ms 预检（避免刚起步就卡住）。
        BattleUnitLookup lookup = processGameUnitQueryDao.queryBattleSession(unit);
        BattleEffectChainAccess effectChain = processGameUnitQueryDao.queryBattleSession(unit);
        boolean checkStatic = state.navMap != null;
        boolean checkDynamic = lookup != null;

        if (checkStatic || checkDynamic) {
            if (predictStepBlocked(unit, gameObjectAccess.getDirection(unit), state.moveSpeed,
                lookup, checkStatic, checkDynamic)) {
                if (!tryTurnDirForBlocked(unit, state.moveSpeed, lookup, checkStatic, checkDynamic)) {
                    stopMove(unit);
                }
            }
        }

        gameUnitNotifyAccess.notifyMoved(unit);

        // 对齐 C++：OnStartMove -> 触发 Move 类被动
        if (state.moving) {
            PassiveSkillManager pm = effectChain != null ? effectChain.getPassiveSkillManager() : null;
            if (pm != null) {
                pm.trigger(unit, PassiveSkillTriggerType.MOVE, null, 0, 0, 0, System.currentTimeMillis());
            }
        }

    }

    public void moveToPosition(GameUnit unit, double targetX, double targetZ, double speed) {
        UnitMovementState state = battlePojoAccess.getMovement(unit);
        if (!processGameUnitQueryDao.queryAlive(unit) || processGameUnitQueryDao.queryDead(unit)) {
            return;
        }

        // 对齐 C++：被控/眩晕/定身时，不允许自主移动（MoveTar）。
        if (gameUnitQueryAccess.isUnderControl(unit) || processGameUnitQueryDao.queryStunned(unit)
            || processGameUnitQueryDao.queryRooted(unit)) {
            return;
        }

        // 默认 MoveTar：直线追目标（无寻路），清理历史路径。

        state.movePath = null;
        state.movePathIndex = 0;

        state.moving = true;
        state.moveMode = MoveMode.TARGET;
        state.hasMoveTarget = true;
        state.moveTargetX = targetX;
        state.moveTargetZ = targetZ;
        state.forceMoveEndTimeMillis = 0;
        state.forceMoveSpeed = 0;

        state.moveSpeed = Math.min(speed, state.speed);

        LOGGER.debug("Unit {} started moving (TARGET), target=({},{}), speed={}",
            processGameUnitQueryDao.queryObjectId(unit), targetX, targetZ,
            state.moveSpeed);

        // 对齐 C++ AskStartMoveToTar：起步时立刻做一次 now+100ms 预检。
        BattleUnitLookup lookup = processGameUnitQueryDao.queryBattleSession(unit);
        BattleEffectChainAccess effectChain = processGameUnitQueryDao.queryBattleSession(unit);
        boolean checkStatic = state.navMap != null;
        boolean checkDynamic = lookup != null;

        if (checkStatic || checkDynamic) {
            if (predictStepBlocked(unit, gameObjectAccess.getDirection(unit), state.moveSpeed,
                lookup, checkStatic, checkDynamic)) {
                // Tar：优先重寻路（防止直线追目标一开步就撞单位/墙）。
                boolean repathOk = repathToMoveTarget(unit, lookup, System.currentTimeMillis());
                if (!repathOk) {
                    stopMove(unit);
                }
            }
        }

        gameUnitNotifyAccess.notifyMoved(unit);

        // 对齐 C++：OnStartMove -> 触发 Move 类被动
        if (state.moving) {
            PassiveSkillManager pm = effectChain != null ? effectChain.getPassiveSkillManager() : null;
            if (pm != null) {
                pm.trigger(unit, PassiveSkillTriggerType.MOVE, null, 0, 0, 0, System.currentTimeMillis());
            }
        }

    }

    public void moveToPositionWithPath(GameUnit unit, List<WorldPoint> path,

        double targetX,
        double targetZ,
        double speed) {
        UnitMovementState state = battlePojoAccess.getMovement(unit);
        if (!processGameUnitQueryDao.queryAlive(unit) || processGameUnitQueryDao.queryDead(unit)) {
            return;
        }

        // 对齐 C++：被控/眩晕/定身时，不允许自主移动（MoveTar）。
        if (gameUnitQueryAccess.isUnderControl(unit) || processGameUnitQueryDao.queryStunned(unit)
            || processGameUnitQueryDao.queryRooted(unit)) {
            return;
        }

        state.movePath = (path != null && !path.isEmpty()) ? path : null;

        state.movePathIndex = 0;

        state.moving = true;
        state.moveMode = MoveMode.TARGET;
        state.hasMoveTarget = true;
        state.moveTargetX = targetX;
        state.moveTargetZ = targetZ;
        state.forceMoveEndTimeMillis = 0;
        state.forceMoveSpeed = 0;

        state.moveSpeed = Math.min(speed, state.speed);

        if (LOGGER.isDebugEnabled()) {
            LOGGER.debug("Unit {} started moving (TARGET+PATH), target=({},{}), speed={}, pathPoints={}",
                processGameUnitQueryDao.queryObjectId(unit), targetX, targetZ, state.moveSpeed,
                state.movePath != null ? state.movePath.size() : 0);
        }

        // 起步时做一次 now+100ms 预检：若路径第一段就会撞到墙/单位，则尝试重寻路。
        BattleUnitLookup lookup = processGameUnitQueryDao.queryBattleSession(unit);
        BattleEffectChainAccess effectChain = processGameUnitQueryDao.queryBattleSession(unit);
        boolean checkStatic = state.navMap != null;
        boolean checkDynamic = lookup != null;

        if (checkStatic || checkDynamic) {
            if (predictStepBlocked(unit, gameObjectAccess.getDirection(unit), state.moveSpeed,
                lookup, checkStatic, checkDynamic)) {
                boolean repathOk = repathToMoveTarget(unit, lookup, System.currentTimeMillis());
                if (!repathOk) {
                    stopMove(unit);
                }
            }
        }

        gameUnitNotifyAccess.notifyMoved(unit);

        // 对齐 C++：OnStartMove -> 触发 Move 类被动
        if (state.moving) {
            PassiveSkillManager pm = effectChain != null ? effectChain.getPassiveSkillManager() : null;
            if (pm != null) {
                pm.trigger(unit, PassiveSkillTriggerType.MOVE, null, 0, 0, 0, System.currentTimeMillis());
            }
        }

    }

    public void startForceMove(GameUnit unit, Vector3 direction, double speed, long durationMillis) {
        startForceMove(unit, 0, direction, speed, durationMillis, true, null);
    }

    public void startForceMove(GameUnit unit, Vector3 direction, double speed, long durationMillis, boolean ifImpact) {
        startForceMove(unit, 0, direction, speed, durationMillis, ifImpact, null);
    }

    public void startForceMove(GameUnit unit, int effectId,
        Vector3 direction,
        double speed,
        long durationMillis,
        boolean ifImpact,
        MoveHolder holder) {
        // 兼容旧调用点：忽略返回值。
        tryStartForceMove(unit, effectId, direction, speed, durationMillis, ifImpact, holder);
    }

    public boolean tryStartForceMove(GameUnit unit, int effectId,
        Vector3 direction,
        double speed,
        long durationMillis,
        boolean ifImpact,
        MoveHolder holder) {
        UnitMovementState state = battlePojoAccess.getMovement(unit);
        if (!processGameUnitQueryDao.queryAlive(unit) || processGameUnitQueryDao.queryDead(unit)) {
            return false;
        }
        if (direction == null) {
            return false;
        }
        if (durationMillis <= 0) {
            return false;
        }

        // FORCE 打断目标点移动，清理路径。
        state.movePath = null;
        state.movePathIndex = 0;

        state.moving = true;
        state.moveMode = MoveMode.FORCE;
        state.hasMoveTarget = false;

        // 对齐 C++ BeginAction_Controled：强制位移期间不可施法。
        state.underControl = true;
        state.forceMoveAppliedControl = true;

        capabilityProvider.setMoveHolder(unit, holder);
        state.forceMoveEffectId = effectId;

        Vector3 dir = battleValueFactoryAccess.vector3(direction.x, direction.y, direction.z);
        vector3Access.normalize(dir);
        state.forceMoveDirection = dir;
        state.forceMoveSpeed = Math.max(0, speed);
        state.forceMoveEndTimeMillis = System.currentTimeMillis() + durationMillis;
        state.forceMoveImpact = ifImpact;

        gameObjectAccess.setDirection(unit, dir);

        // 立即做一次 100ms 预测预检（对齐 C++ AskStartMoveForced 前的可移动性判定）。
        if (ifImpact && state.navMap != null) {
            BattleUnitLookup session = processGameUnitQueryDao.queryBattleSession(unit);
            if (predictStepBlocked(unit, dir, state.forceMoveSpeed, session, true, true)) {

                // 起步即遇阻：视为未启动成功（不发送 Start，也不发送 Stop）。
                stopMove(unit, false);
                return false;
            }
        }

        gameUnitNotifyAccess.notifyMoved(unit);

        LOGGER.debug(
            "Unit {} started forced displacement (FORCE), effectId={}, dir={}, speed={}, durationMs={}, ifImpact={}",
            processGameUnitQueryDao.queryObjectId(unit), effectId, dir, state.forceMoveSpeed, durationMillis, ifImpact);
        return true;
    }

    @Override
    public void updateMove(GameUnit unit, long currentTime, long deltaTime) {
        UnitMovementState state = battlePojoAccess.getMovement(unit);
        if (!state.moving) {
            return;
        }

        // 本 tick 到当前目标点（waypoint 或终点）的剩余距离；<0 表示当前不是 TARGET 模式。
        double targetRemainDistance = -1.0;

        // 对齐 C++：单次步进最大 clamp 到 500ms，避免网络抖动/线程卡顿导致大跨步穿墙。
        if (deltaTime < 0) {
            deltaTime = 0;
        } else if (deltaTime > 500) {
            deltaTime = 500;
        }

        if (state.moveMode == MoveMode.FORCE) {
            if (state.forceMoveEndTimeMillis > 0 && currentTime >= state.forceMoveEndTimeMillis) {
                // 对齐 C++：FORCE 位移时间到属于“正常结束”，允许下发 StopForceMove 协议。
                stopMove(unit, true);
                gameUnitNotifyAccess.notifyMoved(unit);
                return;
            }

            // FORCE：按强制方向推进
            if (state.forceMoveDirection != null) {
                gameObjectAccess.setDirection(unit, state.forceMoveDirection);
            }
        } else if (state.moveMode == MoveMode.TARGET && state.hasMoveTarget) {
            // 目标点移动：如果存在 A* 计算出的路径点，则优先走当前 waypoint；否则直线追终点。
            double tx = state.moveTargetX;
            double tz = state.moveTargetZ;

            if (state.movePath != null && state.movePathIndex < state.movePath.size()) {
                while (state.movePathIndex < state.movePath.size()) {
                    var wp = state.movePath.get(state.movePathIndex);
                    double wdx = wp.x() - processGameUnitQueryDao.queryPosX(unit);
                    double wdz = wp.z() - processGameUnitQueryDao.queryPosZ(unit);
                    double wd2 = wdx * wdx + wdz * wdz;
                    if (wd2 <= BattleModelConsts.PATH_WAYPOINT_REACH_DIST2) {
                        state.movePathIndex++;
                        continue;
                    }
                    tx = wp.x();
                    tz = wp.z();
                    break;
                }

                if (state.movePathIndex >= state.movePath.size()) {
                    // waypoint 全部走完，切回直线追终点。
                    state.movePath = null;
                    state.movePathIndex = 0;
                    tx = state.moveTargetX;
                    tz = state.moveTargetZ;
                }
            }

            double dx = tx - processGameUnitQueryDao.queryPosX(unit);
            double dz = tz - processGameUnitQueryDao.queryPosZ(unit);
            double d2 = dx * dx + dz * dz;

            // 只有在“终点直追模式”才判断到达终点。
            if (state.movePath == null && d2 <= 0.04) { // 0.2m 以内视为到达
                stopMove(unit);
                gameUnitNotifyAccess.notifyMoved(unit);
                return;
            }

            if (d2 > 1e-12) {
                double d = Math.sqrt(d2);
                // 记录到当前目标点的剩余距离：后面用于把本 tick 的步长截断在目标点上（见下方 clamp）。
                targetRemainDistance = d;
                Vector3 dir = battleValueFactoryAccess.vector3((float) (dx / d), 0f, (float) (dz / d));
                gameObjectAccess.setDirection(unit, dir);
            }
        }

        Vector3 dir = gameObjectAccess.getDirection(unit);
        if (dir == null) {
            return;
        }
        if (dir.x == 0.0 && dir.y == 0.0 && dir.z == 0.0) {
            return;
        }

        double spd;
        if (state.moveMode == MoveMode.FORCE) {
            spd = state.forceMoveSpeed;
        } else {
            spd = state.moveSpeed;
        }
        if (spd <= 0) {
            return;
        }

        // 100ms 预测步进预检：避免网络抖动/大步长导致穿墙/穿模（对齐 C++ SSMoveMgr 的 TestNextStepMove 思路）。
        BattleUnitSpaceLookup session = processGameUnitQueryDao.queryBattleSession(unit);
        boolean allowImpact = (state.moveMode != MoveMode.FORCE) || state.forceMoveImpact;

        boolean checkStatic = allowImpact && state.navMap != null;
        boolean checkDynamic = allowImpact && session != null;

        if (checkStatic || checkDynamic) {
            if (predictStepBlocked(unit, dir, spd, session, checkStatic, checkDynamic)) {
                if (state.moveMode == MoveMode.DIR) {
                    if (!tryTurnDirForBlocked(unit, spd, session, checkStatic, checkDynamic)) {
                        stopMove(unit);
                        gameUnitNotifyAccess.notifyMoved(unit);
                        return;
                    }
                    // 方向可能已被转向，刷新一下。
                    dir = gameObjectAccess.getDirection(unit);
                } else if (state.moveMode == MoveMode.TARGET && state.hasMoveTarget) {
                    // Tar：遇阻优先重寻路（而不是直接 stop）。
                    if (repathToMoveTarget(unit, session, currentTime)) {
                        // 本 tick 不再继续推进，让下一个 tick 重新计算 waypoint 与方向。
                        return;
                    }
                    stopMove(unit);
                    gameUnitNotifyAccess.notifyMoved(unit);
                    return;
                } else {
                    // FORCE：若做碰撞检测则遇阻直接停止。
                    stopMove(unit);
                    gameUnitNotifyAccess.notifyMoved(unit);
                    return;
                }
            }
        }

        double moveDistance = spd * deltaTime / 1000.0;

        // 对齐 C++ CSSMoveMgr::CheckTargetMoveStatus（SSMoveMgr.cpp:502-534）：
        // C++ 用「到目标点的方向向量发生符号翻转」判定已经越过目标点，然后推进到下一目标/停止。
        // Java 原先直接推进整步，一旦步长大于剩余距离就会越过目标点，下一 tick 方向翻转再整步退回去，
        // 单位在两个点之间无限过冲震荡，永远到不了「0.2m 内视为到达」的判定——表现为小兵原地踏步。
        // 这里把最后一步截断到目标点上，等价于 C++ 的越过即抵达。
        if (targetRemainDistance >= 0.0 && moveDistance > targetRemainDistance) {
            moveDistance = targetRemainDistance;
        }

        if (moveDistance <= 0) {
            return;
        }

        // 保存本次推进的起点，用于做“移动轨迹静态碰撞修正”。
        double startX = processGameUnitQueryDao.queryPosX(unit);
        double startY = processGameUnitQueryDao.queryPosY(unit);
        double startZ = processGameUnitQueryDao.queryPosZ(unit);

        Vector3 movement = vector3Access.scale(dir, (float) moveDistance);

        double rawX = startX + movement.getX();
        double rawY = startY + movement.getY();
        double rawZ = startZ + movement.getZ();

        double newX = Math.max(mapMinX(unit), Math.min(mapMaxX(unit), rawX));
        double newZ = Math.max(mapMinZ(unit), Math.min(mapMaxZ(unit), rawZ));

        // 如果被边界截断，直接停下（基础阻挡）
        if (Math.abs(newX - rawX) > 1e-6 || Math.abs(newZ - rawZ) > 1e-6) {
            processGameUnitQueryDao.updatePosX(unit, newX);
            processGameUnitQueryDao.updatePosY(unit, rawY);
            processGameUnitQueryDao.updatePosZ(unit, newZ);
            stopMove(unit);
            gameUnitNotifyAccess.notifyMoved(unit);
            return;
        }

        // 静态阻挡：如果移动轨迹穿过不可走格，回退到“最后可落点”。
        if (allowImpact && state.navMap != null) {
            double[] adjusted = (session != null)
                ? session.resetPosByPath(processGameUnitQueryDao.queryObjectId(unit), startX, startZ, newX, newZ, true,
                    false)
                : adjustMoveByStaticCollision(unit, startX, startZ, newX, newZ);
            double ax = adjusted[0];
            double az = adjusted[1];

            if (Math.abs(ax - newX) > 1e-6 || Math.abs(az - newZ) > 1e-6) {
                processGameUnitQueryDao.updatePosX(unit, ax);
                processGameUnitQueryDao.updatePosY(unit, rawY);
                processGameUnitQueryDao.updatePosZ(unit, az);

                boolean repathOk = false;
                if (state.moveMode == MoveMode.TARGET && state.hasMoveTarget) {
                    repathOk = repathToMoveTarget(unit, session, currentTime);
                }
                if (!repathOk) {
                    stopMove(unit);
                }
                gameUnitNotifyAccess.notifyMoved(unit);
                return;
            }
        }

        // 动态阻挡：站立单位作为圆形阻挡，避免穿模/互卡（对齐 C++ FindDynamicBlock + Move 阶段碰撞）。
        if (allowImpact && session != null) {
            double[] adjusted =
                session.resetPosByPath(processGameUnitQueryDao.queryObjectId(unit), startX, startZ, newX,
                    newZ, false, true);
            double ax = adjusted[0];
            double az = adjusted[1];

            if (Math.abs(ax - newX) > 1e-6 || Math.abs(az - newZ) > 1e-6) {
                processGameUnitQueryDao.updatePosX(unit, ax);
                processGameUnitQueryDao.updatePosY(unit, rawY);
                processGameUnitQueryDao.updatePosZ(unit, az);

                boolean repathOk = false;
                if (state.moveMode == MoveMode.TARGET && state.hasMoveTarget) {
                    repathOk = repathToMoveTarget(unit, session, currentTime);
                }
                if (!repathOk) {
                    stopMove(unit);
                }
                gameUnitNotifyAccess.notifyMoved(unit);
                return;
            }
        }

        processGameUnitQueryDao.updatePosX(unit, newX);
        processGameUnitQueryDao.updatePosY(unit, rawY);
        processGameUnitQueryDao.updatePosZ(unit, newZ);

        gameUnitNotifyAccess.notifyMoved(unit);
    }

    private boolean predictStepBlocked(GameUnit unit, Vector3 dir,
        double speed,
        BattleUnitLookup session,
        boolean checkStatic,
        boolean checkDynamic) {
        UnitMovementState state = battlePojoAccess.getMovement(unit);
        if (dir == null) {
            return false;
        }
        // 对齐 C++：固定用 100ms 做预测预检。
        double predictDistance = speed * 0.1;
        double px = processGameUnitQueryDao.queryPosX(unit) + dir.getX() * predictDistance;
        double pz = processGameUnitQueryDao.queryPosZ(unit) + dir.getZ() * predictDistance;

        if (checkStatic && state.navMap != null && isStaticBlockedAt(unit, px, pz)) {
            return true;
        }
        if (checkDynamic && session != null && isDynamicBlockedAt(unit, px, pz, session)) {
            return true;
        }
        return false;
    }

    private boolean tryTurnDirForBlocked(GameUnit unit, double speed, BattleUnitLookup session, boolean checkStatic,
        boolean checkDynamic) {
        Vector3 cur = gameObjectAccess.getDirection(unit);
        if (cur == null) {
            return false;
        }

        double angle = Math.atan2(cur.getZ(), cur.getX());
        if (angle < 0) {
            angle += Math.PI * 2;
        }
        // floor(angle / (pi/4))
        int angleIndex = (int) Math.floor(angle / Math.PI * 4.0);
        double base = angleIndex * (Math.PI / 4.0);

        double[] candidates =
            new double[]{base, base + (Math.PI / 4.0), base - (Math.PI / 4.0), base + (Math.PI / 2.0)};
        for (double a : candidates) {
            double nx = Math.cos(a);
            double nz = Math.sin(a);
            Vector3 ndir = battleValueFactoryAccess.vector3((float) nx, 0f, (float) nz);
            // 复用预测规则：100ms 后不撞墙/不撞动态阻挡即可认为可用。
            if (!predictStepBlocked(unit, ndir, speed, session, checkStatic, checkDynamic)) {
                gameObjectAccess.setDirection(unit, ndir);
                return true;
            }
        }
        return false;
    }

    private double[] adjustMoveByStaticCollision(GameUnit unit, double startX, double startZ, double endX,
        double endZ) {
        UnitMovementState state = battlePojoAccess.getMovement(unit);
        if (state.navMap == null) {
            return new double[]{endX, endZ};
        }
        if (isStaticBlockedAt(unit, startX, startZ)) {
            return new double[]{startX, startZ};
        }

        double dx = endX - startX;
        double dz = endZ - startZ;
        double dist2 = dx * dx + dz * dz;
        if (dist2 <= 1e-12) {
            return new double[]{endX, endZ};
        }

        double dist = Math.sqrt(dist2);
        double cell = Math.max(1e-6, state.navMap.getCellSize());
        double step = Math.max(0.1, cell * 0.5);
        int steps = (int) Math.ceil(dist / step);
        if (steps < 1) {
            steps = 1;
        }

        double lastFreeX = startX;
        double lastFreeZ = startZ;

        for (int i = 1; i <= steps; i++) {
            double t = (double) i / (double) steps;
            double x = startX + dx * t;
            double z = startZ + dz * t;

            if (isStaticBlockedAt(unit, x, z)) {
                // 二分逼近最后一个可落点（lastFree 是 free，(x,z) 是 blocked）
                double lo = 0.0;
                double hi = 1.0;
                for (int k = 0; k < 18; k++) {
                    double mid = (lo + hi) * 0.5;
                    double mx = lastFreeX + (x - lastFreeX) * mid;
                    double mz = lastFreeZ + (z - lastFreeZ) * mid;
                    if (isStaticBlockedAt(unit, mx, mz)) {
                        hi = mid;
                    } else {
                        lo = mid;
                    }
                }
                double fx = lastFreeX + (x - lastFreeX) * lo;
                double fz = lastFreeZ + (z - lastFreeZ) * lo;
                return new double[]{fx, fz};
            }

            lastFreeX = x;
            lastFreeZ = z;
        }

        return new double[]{endX, endZ};
    }

    private boolean isDynamicBlockedAt(GameUnit unit, double worldX, double worldZ, BattleUnitLookup session) {
        if (session == null) {
            return false;
        }
        if (battleUnitImpactService.getImpactType(unit) == ImpactType.NO_IMPACT) {
            return false;
        }

        var units = session.getAllUnits();
        if (units == null || units.isEmpty()) {
            return false;
        }

        double moverRadius = gameUnitQueryAccess.getCollisionRadius(unit);
        if (moverRadius <= 0) {
            moverRadius = UnitConsts.DEFAULT_UNIT_RADIUS;
        }

        for (GameUnit u : units) {
            if (u == null) {
                continue;
            }
            long id = processGameUnitQueryDao.queryObjectId(u);
            if (id <= 0 || id == processGameUnitQueryDao.queryObjectId(unit)) {
                continue;
            }
            if (!battleUnitImpactService.ifCanImpact(u)) {
                continue;
            }
            // 对齐 C++：只把 Stand 的对象当阻挡，moving 的不当阻挡避免互卡。
            if (gameUnitQueryAccess.isMoving(u)) {
                continue;
            }
            // 对齐 C++：Group/All/NoImpact 碰撞规则
            if (!battleUnitImpactService.canCollideWith(unit, u)) {
                continue;
            }

            double dx = processGameUnitQueryDao.queryPosX(u) - worldX;
            double dz = processGameUnitQueryDao.queryPosZ(u) - worldZ;
            if (Math.abs(dx) > BattleMoveConsts.DYNAMIC_BLOCK_NEAR_RANGE
                || Math.abs(dz) > BattleMoveConsts.DYNAMIC_BLOCK_NEAR_RANGE) {
                continue;
            }

            double rr = moverRadius + Math.max(0.0, gameUnitQueryAccess.getCollisionRadius(u));
            if (rr <= 0) {
                rr = moverRadius + UnitConsts.DEFAULT_UNIT_RADIUS;
            }
            double rr2 = rr * rr;

            if ((dx * dx + dz * dz) <= rr2) {
                return true;
            }
        }
        return false;

    }

    private boolean repathToMoveTarget(GameUnit unit, BattleUnitLookup session, long nowMillis) {
        UnitMovementState state = battlePojoAccess.getMovement(unit);
        if (session == null || !state.hasMoveTarget) {
            return false;
        }
        if (state.navMap == null) {
            return false;
        }
        if (nowMillis - state.lastRepathAttemptTimeMillis < BattleMoveConsts.REPATH_THROTTLE_MS) {
            return false;
        }
        state.lastRepathAttemptTimeMillis = nowMillis;

        GridNavMap map = state.navMap;

        int sx = map.toCellX(processGameUnitQueryDao.queryPosX(unit));
        int sy = map.toCellY(processGameUnitQueryDao.queryPosZ(unit));
        int tx = map.toCellX(state.moveTargetX);
        int ty = map.toCellY(state.moveTargetZ);

        // 动态阻挡：站立单位 -> 圆形障碍（半径叠加）。
        // 注意：这里必须与本类私有 isDynamicBlockedAt(...) 的碰撞规则一致（Group/All/NoImpact），否则寻路与移动阶段会分叉。
        ArrayList<CircleObstacle> obstacles = new ArrayList<>();
        var units = session.getAllUnits();
        if (units != null && !units.isEmpty()
            && battleUnitImpactService.getImpactType(unit) != ImpactType.NO_IMPACT) {
            double moverRadius = gameUnitQueryAccess.getCollisionRadius(unit);
            if (moverRadius <= 0) {
                moverRadius = UnitConsts.DEFAULT_UNIT_RADIUS;
            }

            for (GameUnit u : units) {
                if (u == null) {
                    continue;
                }
                long id = processGameUnitQueryDao.queryObjectId(u);
                if (id <= 0 || id == processGameUnitQueryDao.queryObjectId(unit)) {
                    continue;
                }
                if (!battleUnitImpactService.ifCanImpact(u) || gameUnitQueryAccess.isMoving(u)) {
                    continue;
                }
                if (!battleUnitImpactService.canCollideWith(unit, u)) {
                    continue;
                }

                double dx = processGameUnitQueryDao.queryPosX(u) - processGameUnitQueryDao.queryPosX(unit);
                double dz = processGameUnitQueryDao.queryPosZ(u) - processGameUnitQueryDao.queryPosZ(unit);
                if (Math.abs(dx) > BattleMoveConsts.DYNAMIC_BLOCK_NEAR_RANGE
                    || Math.abs(dz) > BattleMoveConsts.DYNAMIC_BLOCK_NEAR_RANGE) {
                    continue;
                }

                double r = moverRadius + Math.max(0.0, gameUnitQueryAccess.getCollisionRadius(u));
                if (r <= 0) {
                    r = UnitConsts.DEFAULT_UNIT_RADIUS + UnitConsts.DEFAULT_UNIT_RADIUS;
                }
                obstacles
                    .add(new CircleObstacle(processGameUnitQueryDao.queryPosX(u), processGameUnitQueryDao.queryPosZ(u),
                        r));

            }
        }

        DynamicBlockProvider dynamic = new CircleDynamicBlockProvider(map, obstacles);

        // 若终点格不可走，尝试找附近可落点（对齐 C++ ResetPos/找邻近可落点的思路）。
        int[] fixedTarget = findNearestFreeCell(unit, map, dynamic, tx, ty, 3);
        if (fixedTarget == null) {
            return false;
        }
        tx = fixedTarget[0];
        ty = fixedTarget[1];

        AStarPathResult result = pathFinder.findPath(map, sx, sy, tx, ty, true, dynamic, aStarOptions);
        if (!result.isSuccess()) {
            return false;
        }
        List<Cell> cells = pathResultQueryDao.queryPath(result);
        if (cells == null || cells.size() <= 1) {
            return false;
        }

        ArrayList<WorldPoint> wps = new ArrayList<>(Math.max(0, cells.size() - 1));
        for (int i = 1; i < cells.size(); i++) {
            Cell c = cells.get(i);
            wps.add(processWorldPointWriteDao.create(map.cellCenterX(c.x()), map.cellCenterZ(c.y())));
        }

        state.movePath = wps.isEmpty() ? null : wps;
        state.movePathIndex = 0;
        return state.movePath != null;
    }

    private int[] findNearestFreeCell(GameUnit unit, GridNavMap map,
        DynamicBlockProvider dynamic,
        int tx,
        int ty,
        int maxRadius) {
        if (map == null || dynamic == null) {
            return null;
        }
        if (maxRadius < 0) {
            maxRadius = 0;
        }
        if (map.isInside(tx, ty) && !map.isStaticBlocked(tx, ty) && !dynamic.isBlocked(tx, ty)) {
            return new int[]{tx, ty};
        }

        for (int r = 1; r <= maxRadius; r++) {
            for (int dx = -r; dx <= r; dx++) {
                for (int dy = -r; dy <= r; dy++) {
                    if (Math.abs(dx) != r && Math.abs(dy) != r) {
                        continue;
                    }
                    int cx = tx + dx;
                    int cy = ty + dy;
                    if (!map.isInside(cx, cy)) {
                        continue;
                    }
                    if (map.isStaticBlocked(cx, cy) || dynamic.isBlocked(cx, cy)) {
                        continue;
                    }
                    return new int[]{cx, cy};
                }
            }
        }
        return null;
    }

    private boolean isStaticBlockedAt(GameUnit unit, double worldX, double worldZ) {
        UnitMovementState state = battlePojoAccess.getMovement(unit);
        if (state.navMap == null) {
            return false;
        }
        return state.navMap.isStaticBlockedAt(worldX, worldZ);
    }

    private double mapMinX(GameUnit unit) {
        UnitMovementState state = battlePojoAccess.getMovement(unit);
        return state.navMap != null ? state.navMap.getOriginX() : AStarConsts.FALLBACK_ORIGIN_X;
    }

    private double mapMaxX(GameUnit unit) {
        UnitMovementState state = battlePojoAccess.getMovement(unit);
        return state.navMap != null ? state.navMap.getMaxWorldX() : AStarConsts.FALLBACK_WORLD_MAX_X;
    }

    private double mapMinZ(GameUnit unit) {
        UnitMovementState state = battlePojoAccess.getMovement(unit);
        return state.navMap != null ? state.navMap.getOriginZ() : AStarConsts.FALLBACK_ORIGIN_Z;
    }

    private double mapMaxZ(GameUnit unit) {
        UnitMovementState state = battlePojoAccess.getMovement(unit);
        return state.navMap != null ? state.navMap.getMaxWorldZ() : AStarConsts.FALLBACK_WORLD_MAX_Z;
    }
}
