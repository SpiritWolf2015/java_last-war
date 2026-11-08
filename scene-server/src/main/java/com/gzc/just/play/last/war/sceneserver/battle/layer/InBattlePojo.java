package com.gzc.just.play.last.war.sceneserver.battle.layer;

/**
 * 战斗内 pojo 层契约：标识纯数据载体类。
 *
 * <p>本接口为层次归属的标记接口，按 ISP 永久保持不声明任何方法：战斗内类形态差异大，
 * 强迫实现公共方法会引入用不到的契约。层间能力方法由角色子接口承载（如
 * {@code BattleMessageHandler} 的 handle 方法、{@code battle/world} 下的能力域窄接口），
 * 「渐进填充方法」候选已定稿关闭，本接口只负责标识层次。
 * 实现本接口的类 SHALL 不承载业务逻辑。
 */
public interface InBattlePojo {
}
