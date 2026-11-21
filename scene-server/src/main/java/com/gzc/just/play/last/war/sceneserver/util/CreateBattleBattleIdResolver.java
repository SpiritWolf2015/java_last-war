package com.gzc.just.play.last.war.sceneserver.util;

import java.util.function.BiFunction;

/** 从 CreateBattle 载荷中提取 battleId 的解析器，逻辑委托回 {@link BattleMessageParser}。 */
public class CreateBattleBattleIdResolver implements BiFunction<byte[], Long, Long> {

    /** 持有解析宿主，用于调用其真实解析方法。 */
    private final BattleMessageParser owner;

    public CreateBattleBattleIdResolver(BattleMessageParser owner) {
        this.owner = owner;
    }

    @Override
    public Long apply(byte[] data, Long userId) {
        return owner.extractBattleIdFromCreateBattle(data);
    }
}
