package com.gzc.just.play.last.war.sceneserver.battle.system;

/**
 * Range/场域对象唯一键：同一施法者的 uniqueId 在同一场战斗里视为唯一。
 * <p>
 * 说明：这里不直接用 uniqueId 当 objGuid，是为了避免冲突以及与单位 objGuid 混淆。
 */
public record RangeKey(long casterGuid, int uniqueId, int specialGroup) {
}
