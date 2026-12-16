package com.gzc.just.play.last.war.sceneserver.battle.world;

import javax.inject.Inject;

import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotSkillMemory;
import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;

/**
 * 机器人技能态能力的 L0 承载者：把 {@link BattleRobotSkillMemoryAccess} 的唯一方法委托到
 * per-battle 的状态容器。
 *
 * <p>阶段 A 第六批：{@code RobotSkillMemory} 由 {@code @BattleScope} 图提供，根对象与本
 * 承载者持有同一实例，机器人行为树跨节点的技能态 SHALL NOT 出现两份状态。本类只依赖
 * L0 叶子对象，SHALL NOT 反向依赖战斗根对象或任何战斗级 service。
 *
 * <p>阶段 A 不动 {@code BattleSession} 的 {@code robotSkillMemoryStore()} 方法体：根对象
 * 仍返回同一份由图注入的容器，两条实现路径行为逐字等价。
 */
@BattleScope
public class BattleRobotSkillMemoryAccessImpl implements BattleRobotSkillMemoryAccess, InBattleService {

    private final RobotSkillMemory robotSkillMemory;

    /**
     * 由图注入本场战斗唯一的机器人技能态容器。
     *
     * @param robotSkillMemory 本场战斗的状态容器
     */
    @Inject
    public BattleRobotSkillMemoryAccessImpl(RobotSkillMemory robotSkillMemory) {
        this.robotSkillMemory = robotSkillMemory;
    }

    @Override
    public RobotSkillMemory robotSkillMemoryStore() {
        return robotSkillMemory;
    }
}
