package com.gzc.just.play.last.war.sceneserver.ai;

import lombok.Getter;
import lombok.Setter;

import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;

/**
 * 机器人英雄 AI 运行态：对齐 C++ {@code CSSAI_HeroRobot} 的行为树与按路径移动状态。
 *
 * <p>C++ 里 {@code class CSSAI_HeroRobot : public CSSAI_Hero}（{@code SSAI_HeroRobot.h:26}）
 * 在继承英雄 AI 的同时持有行为树根节点 {@code m_pBTreeRoot} 与按路径移动状态
 * （{@code m_bIfMoveByPath} / {@code m_un8ChoosedPath} / {@code m_un16PathIndex} /
 * {@code m_bIfPathForward}）。
 *
 * <p>继承 {@link HeroAiState} 的 {@code InBattlePojo} 契约，SHALL NOT 重复声明；
 * 状态变更与行为树驱动由 {@link HeroAiStateUtils} 承载（规则 4.1.1 / 4.1.2）。
 */
@Getter
@Setter
public class HeroRobotAiState extends HeroAiState {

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
     * 构造机器人英雄 AI 运行态。
     *
     * @param owner 所属英雄单位
     */
    public HeroRobotAiState(Hero owner) {
        super(owner);
    }
}
