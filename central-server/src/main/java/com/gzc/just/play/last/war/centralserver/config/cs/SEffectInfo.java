package com.gzc.just.play.last.war.centralserver.config.cs;

/**
 * 效果信息（移植 C++ SEffectInfo，FBAll_Const.h:2243，284 字节）。
 *
 * 加算与乘算各有 16 组「计算类型 + 数值」，由 XML 的 eEffectPlusRate / eEffectMultiplyRate
 * 以 1:500;2:300 形式提供。
 */
public class SEffectInfo {

    public int effectCate;
    public int effectBaseValue;
    public int effectRate;
    public final int[] addCacuCate = new int[16];
    public final int[] addCacuValue = new int[16];
    public final int[] multCacuCate = new int[16];
    public final int[] multCacuValue = new int[16];
    public boolean ifBlastAttack;
    public int blastAttPercent;
    public int blastAttRate;
}
