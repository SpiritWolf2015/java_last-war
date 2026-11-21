package com.gzc.just.play.last.war.sceneserver.battle.manager;

import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Vector3;

/**
 * 静态 NPC 配置（对齐 C++ `SMapObjCfg`）。
 *
 * @param objTypeId  NPC 类型 ID
 * @param objIdx    NPC 索引
 * @param bornPos   出生位置
 * @param bornDir   出生方向
 * @param campId    阵营 ID
 */
public record StaticNpcCfg(int objTypeId,
    int objIdx,
    Position bornPos,
    Vector3 bornDir,
    int campId) {
}
