package com.gzc.just.play.last.war.centralserver.config.cs;

/**
 * NPC 配置（移植 C++ SNPCCfg，FBAll_Const.h:2072）。
 *
 * 字段顺序与 C++ struct 一致，供 Codec 按 offset 编码；注意 C++ 未在构造函数里 memset，
 * 未赋值字段的取值以加载结果为准。
 */
public class SNPCCfg {

    /** XML 属性 un32ID */
    public int eOT;
    public int race;
    public int attendantCate;
    public int magicCate;
    /** XML 键 eNpcType，默认 1 */
    public int npcCate;
    /** XML 键 eNpcChildType，默认 1 */
    public int npcCateChild;
    public int aiCate;
    public int aiTarID;
    public int pursueDist;
    public int guardDist;
    /** XML 键 eAttackMode */
    public int attMode;
    public int attackWay;
    public final SFightProperty baseFP = new SFightProperty();
    public int gotExp;
    /** XML 键 n32KillCP，解析时 ×1000 */
    public int killGotCP;
    /** XML 键 n32ConsumeCP，解析时 ×1000 */
    public int consumeCP;
    public boolean ifCanControl;
    public int collideRadius;
    /** XML 键 un32SkillType1..5（NPC 上限 5） */
    public final int[] skillList = new int[5];
    /** XML 键 un32PassSkillID，逗号分隔，最多 16 */
    public final int[] passiveSkillID = new int[16];
    /** XML 键 eCamp */
    public int campID;
    public int shopID;
    /** XML 键 n32GroupID */
    public int wmGroupCate;
    /** 下标为属性枚举 id，长度 eEffectCate_Restrain+1 = 23 */
    public final int[] consumePer = new int[23];
    public final int[] absorbAttriChange = new int[23];
    public final float[] emitPos = new float[3];
    public final float[] onHitPos = new float[3];
    /** XML 键 n32IsLocked（>0 为 true） */
    public boolean isLocked;
}
