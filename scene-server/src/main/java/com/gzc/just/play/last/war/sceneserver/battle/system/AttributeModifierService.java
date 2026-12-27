package com.gzc.just.play.last.war.sceneserver.battle.system;

import com.gzc.just.play.last.war.sceneserver.attribute.AttributeModifier;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.world.AttributeModifierWriteDao;

/**
 * 属性修改器的状态判定服务。
 *
 * <p>{@link AttributeModifier} 是纯数据载体，其过期状态逻辑按贫血化判据落在服务层。
 * 无状态，故用静态纯判定方法，不改动 DI 装配图。
 */
public class AttributeModifierService implements InBattleService {
    /**
     * 更新修改器状态：到达结束时间则置为失活并返回 false。
     *
     * @param modifier 属性修改器
     * @param currentTime 当前时间（毫秒），由调用方传入，service 不触达系统时间源
     * @return 修改器仍然有效返回 true，否则返回 false
     */
    public static boolean update(AttributeModifier modifier, long currentTime) {
        if (!modifier.isActive()) {
            return false;
        }
        if (currentTime >= modifier.getEndTime()) {
            AttributeModifierWriteDao.setActive(modifier, false);
            return false;
        }
        return true;
    }

    /**
     * 手动停用修改器：直接置为失活，不考虑结束时间。
     *
     * @param modifier 属性修改器
     */
    public static void deactivate(AttributeModifier modifier) {
        AttributeModifierWriteDao.setActive(modifier, false);
    }
}
