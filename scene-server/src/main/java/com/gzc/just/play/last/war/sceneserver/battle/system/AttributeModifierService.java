package com.gzc.just.play.last.war.sceneserver.battle.system;

import javax.inject.Inject;

import com.gzc.just.play.last.war.sceneserver.attribute.AttributeModifier;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.world.AttributeModifierWriteDao;

/**
 * 属性修改器的状态判定服务。
 *
 * <p>{@link AttributeModifier} 是纯数据载体，其过期状态逻辑按贫血化判据落在服务层。
 * 无状态，实例由编译期 DI 图构造并注入，判定方法为实例方法。
 */
public class AttributeModifierService implements InBattleService {

    /** 属性修改器 pojo 的 dao 具名写入入口，由编译期图注入。 */
    private final AttributeModifierWriteDao attributeModifierWriteDao;

    /** 由编译期图构造，承接属性修改器状态判定。 */
    @Inject
    public AttributeModifierService(AttributeModifierWriteDao attributeModifierWriteDao) {
        this.attributeModifierWriteDao = attributeModifierWriteDao;
    }
    /**
     * 更新修改器状态：到达结束时间则置为失活并返回 false。
     *
     * @param modifier 属性修改器
     * @param currentTime 当前时间（毫秒），由调用方传入，service 不触达系统时间源
     * @return 修改器仍然有效返回 true，否则返回 false
     */
    public boolean update(AttributeModifier modifier, long currentTime) {
        if (!modifier.isActive()) {
            return false;
        }
        if (currentTime >= modifier.getEndTime()) {
            attributeModifierWriteDao.setActive(modifier, false);
            return false;
        }
        return true;
    }

    /**
     * 手动停用修改器：直接置为失活，不考虑结束时间。
     *
     * @param modifier 属性修改器
     */
    public void deactivate(AttributeModifier modifier) {
        attributeModifierWriteDao.setActive(modifier, false);
    }
}
