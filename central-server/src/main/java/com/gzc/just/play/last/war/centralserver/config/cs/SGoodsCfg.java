package com.gzc.just.play.last.war.centralserver.config.cs;

/**
 * 物品配置（移植 C++ SGoodsCfg，FBAll_Const.h:2000）。
 *
 * 数据来自两个 XML：ItemCfg.xml 提供主体字段，CombineCfg.xml 提供合成关系。
 */
public class SGoodsCfg {

    /** XML 属性 un32GoodsID */
    public int goodsID;
    /** 与 goodsID 同值（C++ 里 eOT 与 un32GoodsID 取同一个数） */
    public int eOT;
    public int typeID;
    /** 三个平行列表 attributeKeyList / attributeValList / attributePerList 按位配对，上限 10 */
    public final GoodsEffect[] effectList = new GoodsEffect[10];
    public int useTimes;
    /** XML 键 bDestroyAfterUsed */
    public boolean usedDestory;
    public int skillID;
    /** XML 键 un32PassSkillID，逗号分隔，最多 16 */
    public final int[] passiveSkillID = new int[16];
    public boolean usedAfterBuyed;
    /** XML 键 un32CdTime，解析时 ×1000 */
    public int cdTime;
    public boolean uniqueID;
    /** XML 键 un8OverlapTimes */
    public int overlapTimes;
    /** XML 键 un8CPCostType */
    public int cpCostType;
    /** 解析时 ×1000 */
    public int cpCost;
    public int functionType;
    public int uniqueTypeID;
    public int combineCPCost;
    public final GoodsCompose compose = new GoodsCompose();
    /** XML 键 bIsCanDeathToBuy */
    public boolean ifCanBuyWhenDeath;

    {
        for (int i = 0; i < effectList.length; i++) {
            effectList[i] = new GoodsEffect();
        }
    }

    /** 物品效果项（C++ SGoodsEffect：属性 id、数值、百分比） */
    public static class GoodsEffect {
        public int attr;
        public int val;
        public int percent;
    }

    /** 合成关系（C++ SGoodsCompose：下级两件 + 上级所属列表） */
    public static class GoodsCompose {
        public int child1Type;
        public int child2Type;
        /** sUpInfo[10]：父件与兄弟件 */
        public final UpInfo[] upInfo = new UpInfo[10];

        {
            for (int i = 0; i < upInfo.length; i++) {
                upInfo[i] = new UpInfo();
            }
        }

        public static class UpInfo {
            public int parentType;
            public int brotherType;
        }
    }
}
