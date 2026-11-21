package com.gzc.just.play.last.war.sceneserver.config;

import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Vector3;

/**
 * 静态 NPC 配置记录（对齐 C++ {@code SMapObjCfg}）。
 */
public record MapStaticNpcCfg(
    int mapId,
    int objTypeId,       // 对齐 C++ eObjTypeID，即 unitTypeId
    int objIdx,          // 对齐 C++ un32ObjIdx
    int campId,          // 对齐 C++ n32CampID
    Position bornPos,    // 对齐 C++ cBornPos
    Vector3 bornDir,     // 对齐 C++ cBorDir
    int visibility,      // 对齐 C++ n32Visibility，默认 1000
    int attackMode       // 对齐 C++ eAttackMode
) {
}
