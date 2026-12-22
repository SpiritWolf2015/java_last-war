package com.gzc.just.play.last.war.sceneserver.battle.system;

import javax.inject.Inject;

import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.skill.SkillState;

/**
 * 技能状态的判定服务。
 *
 * <p>{@link SkillState} 是纯数据枚举，其谓词逻辑按贫血化判据落在服务层。
 * 注意 {@code Skill} / {@code BattleActorRuntime} 也有同名 {@code isRunning()}，
 * 那些是不同的状态判定，本服务只针对 {@link SkillState}。
 */
@BattleScope
public class SkillStateService implements InBattleService {
    @Inject
    public SkillStateService() {
    }

    /**
     * 判断技能状态是否处于运行态。
     *
     * @param state 技能状态
     * @return 非 FREE 且非 END 时返回 true
     */
    public static boolean isRunning(SkillState state) {
        return state != SkillState.FREE && state != SkillState.END;
    }

    /**
     * 判断技能状态是否可被中断。
     *
     * @param state 技能状态
     * @return PREPARING 或 RELEASING 时返回 true
     */
    public static boolean canBeInterrupted(SkillState state) {
        return state == SkillState.PREPARING || state == SkillState.RELEASING;
    }
}
