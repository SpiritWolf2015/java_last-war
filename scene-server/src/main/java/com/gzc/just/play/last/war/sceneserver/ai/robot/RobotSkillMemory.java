package com.gzc.just.play.last.war.sceneserver.ai.robot;

import java.util.concurrent.ConcurrentHashMap;
import javax.inject.Inject;

import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;

/**
 * 机器人行为树运行时小内存：用于跨节点传递“准备技能/过滤结果/选择结果”。
 *
 * <p>按战斗对象图持有（BattleSession 构造时创建），节点经所属战斗的窄接口访问，
 * 不同战斗的状态互不共享；SHALL NOT 使用进程级静态表。
 */
@BattleScope
public final class RobotSkillMemory implements InBattleService {
    @Inject
    public RobotSkillMemory() {
    }

    private final ConcurrentHashMap<Long, Memory> mem = new ConcurrentHashMap<>();

    public Memory of(long heroObjGuid) {
        if (heroObjGuid <= 0) {
            return null;
        }
        Memory m = mem.get(heroObjGuid);
        if (m == null) {
            m = new Memory();
            mem.put(heroObjGuid, m);
        }
        return m;
    }

    public void clear(long heroObjGuid) {
        if (heroObjGuid <= 0) {
            return;
        }
        mem.remove(heroObjGuid);
    }

}
