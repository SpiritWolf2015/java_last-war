package com.gzc.just.play.last.war.sceneserver.config;

/**
 * AOE 中心类别（对齐 C++ eSAOECate_*）。
 */
public enum SkillAOECate {
    SELF_CENTER,    // 施法者为中心
    FIX_DIST_EX,    // 施法者位置 + 朝向 * releaseDist
    TARGET_CENTER   // 目标为中心（无目标则退化为 SELF_CENTER）
}
