package com.gzc.just.play.last.war.sceneserver.battle.model;

import java.util.List;

import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattlePojo;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Vector3;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.MoveHolder;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.MoveMode;
import com.gzc.just.play.last.war.sceneserver.move.astar.GridNavMap;
import com.gzc.just.play.last.war.sceneserver.move.astar.WorldPoint;

/**
 * 战斗单位移动运行态：从 GameUnit 贫血化抽出的纯数据载体（批次 5b）。
 *
 * <p>集中托管移动状态机的 20 个字段，由 GameUnit 持有、BattleUnitMovementService 读写。
 * 字段为 public 且无行为，便于 service 逐句对齐迁移前的字段读写语义；本类 SHALL NOT
 * 承载任何计算、分支或跨对象协作。
 */
public class UnitMovementState implements InBattlePojo {

    /** 寻路失败节流窗口（毫秒）。 */
    public static final long PATHFIND_FAIL_THROTTLE_MS = 150;

    /** waypoint 认为到达的距离阈值（平方），用于推进到下一个路径点。 */
    public static final double PATH_WAYPOINT_REACH_DIST2 = 0.25;

    /** 基础速度。 */
    public double speed;

    /** 是否被控制。 */
    public boolean underControl;

    /** 是否正在移动。 */
    public boolean moving;

    /** 当前移动速度。 */
    public double moveSpeed;

    /** 导航地图（战斗内注入）。 */
    public transient GridNavMap navMap;

    /** 最近一次寻路失败时间。 */
    public long lastPathFailStartTimeMillis = 0;

    /** 最近一次重寻路尝试时间（Tar 模式遇阻节流）。 */
    public long lastRepathAttemptTimeMillis = 0;

    /** 当前移动模式。 */
    public transient MoveMode moveMode = MoveMode.NONE;

    /** 是否存在目标点移动意图。 */
    public boolean hasMoveTarget = false;

    /** 目标点 X。 */
    public double moveTargetX;

    /** 目标点 Z。 */
    public double moveTargetZ;

    /** A* 路径点（世界坐标 x/z），寻路失败时回退为直线追目标。 */
    public transient List<WorldPoint> movePath;

    /** 当前路径点索引。 */
    public transient int movePathIndex = 0;

    /** FORCE 位移到期时间。 */
    public long forceMoveEndTimeMillis = 0;

    /** FORCE 位移方向。 */
    public transient Vector3 forceMoveDirection = Vector3.ZERO;

    /** FORCE 位移速度。 */
    public double forceMoveSpeed = 0;

    /** FORCE 位移是否检测碰撞（对齐 C++ AskStartMoveForced 的 ifImpact）。 */
    public boolean forceMoveImpact = true;

    /** FORCE 位移持有者回调（MoveEffect 结束/打断时清理状态）。 */
    public transient MoveHolder moveHolder;

    /** FORCE 位移对应的 effectId。 */
    public int forceMoveEffectId = 0;

    /** FORCE 位移是否已施加控制态。 */
    public boolean forceMoveAppliedControl = false;
}
