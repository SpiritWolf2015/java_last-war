package com.gzc.just.play.last.war.sceneserver.battle.layer;

/**
 * 战斗内 controller 层契约：标识入站消息入口、消息分发与协议适配类。
 *
 * <p>本接口为层次归属的标记接口，按 ISP 永久保持不声明任何方法：战斗内类形态差异大，
 * 强迫实现公共方法会引入用不到的契约。层间能力方法由角色子接口承载（如
 * {@code BattleMessageHandler} 的 handle 方法、{@code battle/world} 下的能力域窄接口），
 * 「渐进填充方法」候选已定稿关闭，本接口只负责标识层次。
 * 战斗内类 SHALL 只实现 controller / service / dao / pojo 中的一个层次契约接口。
 */
public interface InBattleController {
}
