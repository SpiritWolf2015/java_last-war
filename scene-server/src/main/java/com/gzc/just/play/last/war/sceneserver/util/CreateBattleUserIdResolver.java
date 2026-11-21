package com.gzc.just.play.last.war.sceneserver.util;

import java.util.function.Function;

/** 从 CreateBattle 载荷中提取 userId 的解析器，逻辑委托回 {@link BattleMessageParser}。 */
public class CreateBattleUserIdResolver implements Function<byte[], Long> {

    /** 持有解析宿主，用于调用其真实解析方法。 */
    private final BattleMessageParser owner;

    public CreateBattleUserIdResolver(BattleMessageParser owner) {
        this.owner = owner;
    }

    @Override
    public Long apply(byte[] data) {
        return owner.extractUserIdFromCreateBattle(data);
    }
}
