package com.gzc.just.play.last.war.sceneserver.battle.system;

/** VirtualKey（自 SightSystem 拆分出的顶层类型）。 */
public record VirtualKey(VirtualCategory category, long ownerObjGuid, int uniqueId, int specialGroup) {
}
