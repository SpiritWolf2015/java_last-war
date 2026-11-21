package com.gzc.just.play.last.war.sceneserver.battle.manager;

/**
 * 单播回包（GS->GC），用于视野增量（Appear/Disappear）等“定向发送”。
 */
@FunctionalInterface
public interface BattleUnicastOutbound {
    boolean sendToUser(long guid, int otherMsgId, byte[] payload);
}
