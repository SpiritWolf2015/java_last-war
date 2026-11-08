package com.gzc.just.play.last.war.sceneserver.sight.cssight;

import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattlePojo;

/**
 * 对齐 C++ {@code ESysSightType} 的枚举（消息发送类型）。
 *
 * <p>描述消息发送的范围类型，与视野判定机制 ({@link SightType}) 正交。
 *
 * <ul>
 *   <li>{@link #ALL}：发送给所有 watcher（对应 ESysSightType_All）</li>
 *   <li>{@link #SELF_AND_OB}：发送给自身玩家和 OB 观众（对应 ESysSightType_SelfAndOB）</li>
 *   <li>{@link #OB_ONLY}：仅发送给 OB 观众（对应 ESysSightType_OB）</li>
 *   <li>{@link #DEFAULT}：使用默认视野判定（对应 ESysSightType_Default）</li>
 * </ul>
 */
public enum SightMsgType implements InBattlePojo {
    ALL, SELF_AND_OB, OB_ONLY, DEFAULT
}
