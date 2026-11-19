package com.gzc.just.play.last.war.sceneserver.effect;

import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;

/**
 * 状态异常类型的判定服务。
 *
 * <p>{@link StatusType} 是纯数据载体，其控制类状态判定按贫血化判据落在服务层。
 */
public final class StatusTypeService implements InBattleService {

    private StatusTypeService() {
    }

    /**
     * 判断是否为控制类状态（会禁止行动）。
     *
     * @param type 状态类型
     * @return 是控制类状态返回 true
     */
    public static boolean isCrowdControl(StatusType type) {
        return type == StatusType.STUN || type == StatusType.SILENCE || type == StatusType.FREEZE
            || type == StatusType.KNOCK_BACK || type == StatusType.ROOT || type == StatusType.POLYMORPH;
    }
}
