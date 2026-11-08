package com.gzc.just.play.last.war.sceneserver.ai;

import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;

/**
 * 机器人英雄 AI 组件：对齐 C++ {@code CSSAI_HeroRobot}。
 *
 * <p>C++ 里 {@code class CSSAI_HeroRobot : public CSSAI_Hero}（{@code SSAI_HeroRobot.h:26}）
 * 在继承英雄 AI 的同时持有两类成员：
 * <ul>
 *   <li>行为树根节点 {@code m_pBTreeRoot}（{@code SSAI_HeroRobot.h:30}）</li>
 *   <li>按路径移动状态 {@code m_bIfMoveByPath} / {@code m_un8ChoosedPath} /
 *       {@code m_un16PathIndex} / {@code m_bIfPathForward}（同文件 :31/:33/:34/:35）</li>
 * </ul>
 * 因此本类承接这两组状态，随英雄单位生命周期创建与销毁。
 */
public class HeroRobotAiController extends HeroAiController implements InBattleService {

    /** 对齐 C++ battle actor 100ms 心跳：机器人行为树总驱动不应比基线更粗。 */
    private static final long AI_TICK_INTERVAL_MS = 100L;

    /** 行为树根节点：对齐 C++ {@code CSSAI_HeroRobot::m_pBTreeRoot}。 */
    private BehaviorTree behaviorTree;

    // ---- 按路径移动：对齐 C++ m_bIfMoveByPath / m_un8ChoosedPath / m_un16PathIndex / m_bIfPathForward ----

    /** 是否正在按路径移动：对齐 C++ {@code m_bIfMoveByPath}。 */
    private boolean movingByPath;

    /** 已选路径编号：对齐 C++ {@code m_un8ChoosedPath}。 */
    private int pathIndex;

    /** 当前路径节点：对齐 C++ {@code m_un16PathIndex}。 */
    private int nodeIndex;

    /** 路径方向是否为向前：对齐 C++ {@code m_bIfPathForward}。 */
    private boolean pathForward;

    /** 最近一次发起路径移动的时刻（毫秒）。 */
    private long pathMoveIssueMillis;

    /** 上次行为树 tick 时间：对齐 C++ {@code CSSAI_HeroRobot::m_tActionTime}。 */
    private long lastTickMillis;

    /**
     * 构造机器人英雄 AI 组件。
     *
     * @param owner 所属英雄单位
     */
    public HeroRobotAiController(Hero owner) {
        super(owner);
    }

    /**
     * 返回行为树根节点。
     *
     * @return 行为树；尚未创建时返回 null
     */
    public BehaviorTree getBehaviorTree() {
        return behaviorTree;
    }

    /**
     * 设置行为树根节点。
     *
     * @param behaviorTree 行为树
     */
    public void setBehaviorTree(BehaviorTree behaviorTree) {
        this.behaviorTree = behaviorTree;
    }

    /**
     * 停掉行为树（玩家离场时对齐原有的“移除行为树即停止驱动”行为）。
     */
    public void clearBehaviorTree() {
        this.behaviorTree = null;
    }

    /**
     * 返回是否正在按路径移动。
     *
     * @return 正在按路径移动时返回 true
     */
    public boolean isMovingByPath() {
        return movingByPath;
    }

    /**
     * 返回已选路径编号。
     *
     * @return 路径编号
     */
    public int getPathIndex() {
        return pathIndex;
    }

    /**
     * 返回当前路径节点。
     *
     * @return 节点下标
     */
    public int getNodeIndex() {
        return nodeIndex;
    }

    /**
     * 返回路径方向是否为向前。
     *
     * @return 向前时返回 true
     */
    public boolean isPathForward() {
        return pathForward;
    }

    /**
     * 返回最近一次发起路径移动的时刻。
     *
     * @return 毫秒时间戳
     */
    public long getPathMoveIssueMillis() {
        return pathMoveIssueMillis;
    }

    /**
     * 进入按路径移动（对齐 C++ {@code CSSAI_HeroRobot::MoveByPath}）。
     *
     * @param pathIndex 已选路径编号
     * @param nodeIndex 当前路径节点
     * @param forward   路径方向是否为向前
     * @param nowMillis 本次发起移动的时刻（毫秒）
     */
    public void startMoveByPath(int pathIndex, int nodeIndex, boolean forward, long nowMillis) {
        if (pathIndex < 0 || nodeIndex < 0) {
            stopMoveByPath();
            return;
        }
        this.movingByPath = true;
        this.pathIndex = pathIndex;
        this.nodeIndex = nodeIndex;
        this.pathForward = forward;
        this.pathMoveIssueMillis = Math.max(0L, nowMillis);
    }

    /** 退出按路径移动（对齐 C++ {@code m_bIfMoveByPath = FALSE}）。 */
    public void stopMoveByPath() {
        this.movingByPath = false;
        this.pathIndex = 0;
        this.nodeIndex = 0;
        this.pathForward = false;
        this.pathMoveIssueMillis = 0L;
    }

    /**
     * 返回上次行为树 tick 时间。
     *
     * @return 上次 tick 的毫秒时间戳
     */
    public long getLastTickMillis() {
        return lastTickMillis;
    }

    /**
     * 驱动一次行为树心跳（对齐 C++ {@code CSSAI_HeroRobot::HeartBeat}）。
     *
     * <p>内含 100ms 节流与 owner 存活校验：单位已死亡 / 销毁 / 未激活时不驱动。
     *
     * @param nowMillis 当前毫秒时间戳
     */
    public void tickBehaviorTree(long nowMillis) {
        BehaviorTree tree = this.behaviorTree;
        if (tree == null) {
            return;
        }
        if (nowMillis - lastTickMillis < AI_TICK_INTERVAL_MS) {
            return;
        }
        GameUnit owner = tree.getOwner();
        if (owner == null || owner.isDead() || owner.isDestroyed() || !owner.isActive()) {
            return;
        }
        tree.tick(nowMillis);
        lastTickMillis = nowMillis;
    }
}
