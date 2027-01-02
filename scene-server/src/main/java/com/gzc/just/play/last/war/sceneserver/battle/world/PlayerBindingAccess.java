package com.gzc.just.play.last.war.sceneserver.battle.world;

import java.util.Map;

/**
 * 玩家绑定表具名读写窄接口：由 {@link PlayerBindingTable} 承接，
 * 供进程级 {@code PlayerRegistry} 薄转发，避免直接引用战斗内 dao 实现类型。
 */
public interface PlayerBindingAccess {

    /** 返回玩家到英雄 objguid 的只读映射。 */
    Map<Long, Long> allOf();

    /** 按玩家主键移除绑定与标记，返回旧英雄 objguid。 */
    Long unbind(long playerGuid);

    /** 具名更新：绑定玩家与英雄 objguid。 */
    void bind(long playerGuid, long heroObjGuid);

    /** 按玩家主键查英雄 objguid。 */
    Long find(long playerGuid);

    /** 按英雄 objguid 反查玩家 guid。 */
    Long resolveByHero(long heroObjGuid);

    /** 标记玩家是否为 OB。 */
    void setObserver(long playerGuid, boolean observer);

    /** 返回玩家是否为 OB。 */
    boolean isObserver(long playerGuid);

    /** 标记玩家是否为 AI 机器人。 */
    void setAiRobot(long playerGuid, boolean aiRobot);

    /** 返回玩家是否为 AI 机器人。 */
    boolean isAiRobot(long playerGuid);
}
