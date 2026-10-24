package com.gzc.just.play.last.war.centralserver.config.cs;

/**
 * 英雄配置（移植 C++ SHeroCfg，FBAll_Const.h:2104）。
 *
 * 字段顺序与 C++ struct 一致（eOT 之后有 4 字节 padding，由 Codec 处理）：
 * eOT, n64Cost, eMagicCate, eAttackWay, n32BaseExp, n32ExpGrowth,
 * sBaseFP, sGrowthFP, n32CPRecover, n32CollideRadius,
 * aun32SkillList[7], aun32PassitiveSkillList[3], cEmitPos, cOnHitPos, aun32BuyItemList[32]。
 */
public class SHeroCfg {

    /** XML 键为 szNOStr，即对象类型 id（真实值形如 10001、19999） */
    public int eOT;
    /** C++ LoadHeroCfg 没有为它赋值（全函数无对应 XML 键），保留字段置 0 */
    public long n64Cost;
    public int magicCate;
    public int attackWay;
    public int baseExp;
    public int expGrowth;
    public final SFightProperty baseFP = new SFightProperty();
    public final SFightProperty growthFP = new SFightProperty();
    /** XML 键 n32CPRecover，解析时 ×1000（C++ 同） */
    public int cpRecover;
    /** XML 键拼写为 n32CollideRadious */
    public int collideRadius;
    /** XML 键 un32SkillType1..7 */
    public final int[] skillList = new int[7];
    /** XML 只有 un32SkillTypeP 一个键，对应下标 0；[1][2] 无配置来源 */
    public final int[] passitiveSkillList = new int[3];
    /** 逗号分隔 3 段，各段 /1000 */
    public final float[] emitPos = new float[3];
    public final float[] onHitPos = new float[3];
    /** un32PreItem + un32MidItem + un32ProItem 三段顺序拼接 */
    public final int[] buyItemList = new int[32];
}
