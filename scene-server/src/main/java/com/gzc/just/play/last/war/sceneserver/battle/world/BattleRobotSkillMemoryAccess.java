package com.gzc.just.play.last.war.sceneserver.battle.world;

import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotSkillMemory;

/**
 * 机器人行为树运行时状态访问（战斗级窄接口）。
 *
 * <p>状态容器由本场战斗的对象图持有，节点经单位反查所属战斗后访问，
 * SHALL NOT 由进程级静态表按对象标识反查。
 */
public interface BattleRobotSkillMemoryAccess {

    /**
     * 返回本场战斗的机器人行为树状态容器。
     *
     * @return 战斗级状态容器，非 null
     */
    RobotSkillMemory robotSkillMemoryStore();
}
