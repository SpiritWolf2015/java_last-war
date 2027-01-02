package com.gzc.just.play.last.war.sceneserver.attribute;

import javax.inject.Inject;

import com.gzc.just.play.last.war.common.layer.process.ProcessService;

/**
 * 属性值的加成累加、百分比约束与最终值派生服务。
 *
 * <p>{@link AttributeValue} 是纯数据载体，其派生计算与不变量按贫血化判据落在服务层。
 * 百分比加成 SHALL 始终被截断在 [-1.0, 1.0]。
 */
public class AttributeValueService implements ProcessService {

    /** 属性值 pojo 的 dao 具名写入入口，由编译期图注入。 */
    private final AttributeValueWriteDao attributeValueWriteDao;

    /** 由编译期图构造，承接属性值派生计算。 */
    @Inject
    public AttributeValueService(AttributeValueWriteDao attributeValueWriteDao) {
        this.attributeValueWriteDao = attributeValueWriteDao;
    }

    /**
     * 累加固定值加成。
     *
     * @param value 属性值
     * @param delta 增量
     */
    public void addModificationValue(AttributeValue value, double delta) {
        attributeValueWriteDao.setModificationValue(value,
            attributeValueWriteDao.queryModificationValue(value) + delta);
    }

    /**
     * 设置百分比加成，截断在 [-1.0, 1.0]。
     *
     * @param value 属性值
     * @param percent 百分比加成
     */
    public void setPercentModification(AttributeValue value, double percent) {
        attributeValueWriteDao.setPercentModification(value, Math.max(-1.0, Math.min(1.0, percent)));
    }

    /**
     * 累加百分比加成，累加后仍按 [-1.0, 1.0] 截断。
     *
     * @param value 属性值
     * @param delta 增量
     */
    public void addPercentModification(AttributeValue value, double delta) {
        setPercentModification(value, attributeValueWriteDao.queryPercentModification(value) + delta);
    }

    /**
     * 最终属性值 = (基础值 + 固定加成) * (1 + 百分比加成)。
     *
     * @param value 属性值
     * @return 最终属性值
     */
    public double getFinalValue(AttributeValue value) {
        double temp =
            attributeValueWriteDao.queryBaseValue(value) + attributeValueWriteDao.queryModificationValue(value);
        return temp * (1.0 + attributeValueWriteDao.queryPercentModification(value));
    }

    /** setBaseValue 的具名入口。 */
    public void setBaseValue(AttributeValue pojo, double arg0) {
        attributeValueWriteDao.setBaseValue(pojo, arg0);
    }

    /** queryBaseValue 的具名入口。 */
    public double queryBaseValue(AttributeValue pojo) {
        return attributeValueWriteDao.queryBaseValue(pojo);
    }

    /** queryModificationValue 的具名入口。 */
    public double queryModificationValue(AttributeValue pojo) {
        return attributeValueWriteDao.queryModificationValue(pojo);
    }

    /** queryPercentModification 的具名入口。 */
    public double queryPercentModification(AttributeValue pojo) {
        return attributeValueWriteDao.queryPercentModification(pojo);
    }

    /** updateBaseValue 的具名入口。 */
    public void updateBaseValue(AttributeValue pojo, double arg0) {
        attributeValueWriteDao.updateBaseValue(pojo, arg0);
    }

    /** 构造 AttributeValue 值对象（经 dao 具名创建入口）。 */
    public AttributeValue createAttributeValue(AttributeType type, double baseValue) {
        return attributeValueWriteDao.create(type, baseValue);
    }
}
