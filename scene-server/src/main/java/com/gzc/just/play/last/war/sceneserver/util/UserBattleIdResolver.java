package com.gzc.just.play.last.war.sceneserver.util;

import java.util.function.BiFunction;

/** 按 userId 反查 battleId 的解析器，逻辑委托回 {@link BattleMessageParser}。 */
public class UserBattleIdResolver implements BiFunction<byte[], Long, Long> {

    /** 持有解析宿主，用于调用其真实解析方法。 */
    private final BattleMessageParser owner;

    public UserBattleIdResolver(BattleMessageParser owner) {
        this.owner = owner;
    }

    @Override
    public Long apply(byte[] data, Long userId) {
        return owner.resolveBattleIdByUser(userId);
    }
}
