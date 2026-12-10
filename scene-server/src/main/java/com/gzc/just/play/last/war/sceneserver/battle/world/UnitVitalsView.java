package com.gzc.just.play.last.war.sceneserver.battle.world;

/**
 * 单位生命态只读视图：按能力域暴露一组内聚字段的读取能力。
 *
 * <p>本接口是角色子接口，SHALL NOT 声明四层层次契约；实现类由 Lombok 生成的 getter
 * 满足接口方法，源码 SHALL NOT 因此新增手写方法。视图是接口视图而非快照拷贝：
 * 业务侧持有时 SHALL NOT 可见状态写入能力，状态变更 SHALL 经以主键定位的具名更新入口。
 *
 * <p>单个视图 SHALL 只覆盖一个内聚能力域，SHALL NOT 扩展成承载实体全部字段的万能接口。
 */
public interface UnitVitalsView {

    /** @return 最大生命值 */
    int getMaxHealth();

    /** @return 当前生命值 */
    int getCurrentHealth();

    /** @return 最大魔力值 */
    int getMaxMana();

    /** @return 当前魔力值 */
    int getCurrentMana();

    /** @return 是否存活 */
    boolean isAlive();

    /** @return 是否已死亡 */
    boolean isDead();

    /** @return 死亡时间（毫秒） */
    long getDeathTime();

    /** @return 个人 CP */
    int getPersonalCp();

    /** @return 团队 CP */
    int getTeamCp();

    /** @return 当前护盾值 */
    int getShieldValue();

    /** @return 是否处于回生中间态 */
    boolean isReliving();

    /** @return 回生预计结束时间（毫秒） */
    long getReliveEndTimeMillis();
}
