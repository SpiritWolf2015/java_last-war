package com.gzc.just.play.last.war.sceneserver.battle.system;

/** VirtualCategory（自 SightSystem 拆分出的顶层类型）。 */
public enum VirtualCategory {
    /** 典型：陷阱/地雷/机关（只对 owner 可见，且对 owner 恒可见）。 */
    TRAP,
    /** 典型：仅自己可见的特效/提示（只对 owner 可见，且对 owner 恒可见）。 */
    PRIVATE_EFFECT,
    /** 典型：关卡物件/地图机关（对所有 watcher 恒可见）。 */
    LEVEL_OBJECT
}
