package com.gzc.just.play.last.war.sceneserver.battle.layer;

/**
 * 战斗内实体身份角色接口：标识可进入战斗数据源的实体，并提供其主键。
 *
 * <p>本接口是角色子接口，SHALL NOT 与 {@code InBattleController} / {@code InBattleService} /
 * {@code InBattleDao} / {@code InBattlePojo} 四个空标记层次契约混同，也不声明层次。
 * 实现类 SHALL 由 Lombok 生成主键访问器，源码 SHALL NOT 因此新增手写方法；值对象、
 * 枚举与一次性结果载体 SHALL NOT 实现本接口。
 *
 * <p>主键沿用战斗内既有 ID 语义：动态单位为 battle 内递增序号、静态建筑为配置 objIdx，
 * 两场战斗允许出现相同主键值，故实现方 SHALL 按 {@code @BattleScope} 逐场隔离，
 * SHALL NOT 提供按战斗标识反查其它战斗实例的入口。
 */
public interface InBattleEntity {

    /**
     * 返回本实体在战斗数据源中的主键（objGuid）。
     *
     * <p>方法名与 {@code GameObject} 由 Lombok 生成的主键访问器一致，实现类 SHALL NOT
     * 为此新增手写方法。
     *
     * @return 实体主键，正值表示合法
     */
    long getObjectId();
}
