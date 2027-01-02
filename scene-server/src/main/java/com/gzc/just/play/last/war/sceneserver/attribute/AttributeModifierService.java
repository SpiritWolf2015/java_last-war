package com.gzc.just.play.last.war.sceneserver.attribute;

import javax.inject.Inject;

import com.gzc.just.play.last.war.common.layer.process.ProcessService;

/**
 * 属性修改器的状态判定服务。
 *
 * <p>{@link AttributeModifier} 是纯数据载体，其过期状态逻辑按贫血化判据落在服务层。
 * 无状态，实例由编译期 DI 图构造并注入，判定方法为实例方法。
 */
public class AttributeModifierService implements ProcessService {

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
        if (!attributeModifierWriteDao.queryActive(modifier)) {
            return false;
        }
        if (currentTime >= attributeModifierWriteDao.queryEndTime(modifier)) {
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

    /** queryAttributeType 的具名入口。 */
    public AttributeType queryAttributeType(AttributeModifier pojo) {
        return attributeModifierWriteDao.queryAttributeType(pojo);
    }

    /** queryEndTime 的具名入口。 */
    public long queryEndTime(AttributeModifier pojo) {
        return attributeModifierWriteDao.queryEndTime(pojo);
    }

    /** queryId 的具名入口。 */
    public String queryId(AttributeModifier pojo) {
        return attributeModifierWriteDao.queryId(pojo);
    }

    /** queryModifierType 的具名入口。 */
    public ModifierType queryModifierType(AttributeModifier pojo) {
        return attributeModifierWriteDao.queryModifierType(pojo);
    }

    /** queryName 的具名入口。 */
    public String queryName(AttributeModifier pojo) {
        return attributeModifierWriteDao.queryName(pojo);
    }

    /** queryPercentValue 的具名入口。 */
    public double queryPercentValue(AttributeModifier pojo) {
        return attributeModifierWriteDao.queryPercentValue(pojo);
    }

    /** queryValue 的具名入口。 */
    public double queryValue(AttributeModifier pojo) {
        return attributeModifierWriteDao.queryValue(pojo);
    }

    /** queryActive 的具名入口。 */
    public boolean queryActive(AttributeModifier pojo) {
        return attributeModifierWriteDao.queryActive(pojo);
    }
}
