package com.gzc.just.play.last.war.sceneserver.battle.world;

import io.netty.channel.ChannelHandlerContext;

import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;

/**
 * 战斗消息入站能力早构造句柄。
 *
 * <p>早构造、只依赖战斗根对象；运行期把能力方法委托回根对象，供单位对象图按能力域注入。
 */
public class BattleMessageGatewayHandle implements BattleMessageGateway, InBattleService {

    private final BattleSession session;

    public BattleMessageGatewayHandle(BattleSession session) {
        this.session = session;
    }

    @Override
    public boolean submitMessage(long playerId, int messageId, byte[] messageBytes) {
        return session.submitMessage(playerId, messageId, messageBytes);
    }

    @Override
    public boolean submitMessage(long playerId, int messageId, byte[] messageBytes, ChannelHandlerContext ctx) {
        return session.submitMessage(playerId, messageId, messageBytes, ctx);
    }
}
