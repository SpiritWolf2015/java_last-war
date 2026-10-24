package com.gzc.just.play.last.war.centralserver.config.cs;

/**
 * 技能效果链节点（移植 C++ SSNextSkillEffectCfg，FBAll_Const.h:2273，72 字节）。
 *
 * 由配置里的事件串解析而来（形如 20025:1000(20026:0,20017:500)）。
 */
public class SNextSkillEffectCfg {

    /** 后续技能效果 id */
    public int skillEffectID;
    /** 延迟毫秒 */
    public int delay;
    /** 依赖的效果 id 列表（括号内的子项） */
    public final int[] dependedArr = new int[16];
}
