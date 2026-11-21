package com.gzc.just.play.last.war.sceneserver.config;

import com.gzc.just.play.last.war.sceneserver.gameobject.base.Vector3;

/**
 * 英雄出生点：{@code bPos} 为泉水坐标，{@code bPosDir} 为初始朝向。
 */
public record HeroBornPos(int mapId, int camp, Vector3 pos, Vector3 dir) {
}
