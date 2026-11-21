package com.gzc.just.play.last.war.common.config.cs;

/** 合成关系（C++ SGoodsCompose：下级两件 + 上级所属列表）。 */
public class GoodsCompose {

    public int child1Type;

    public int child2Type;

    /** sUpInfo[10]：父件与兄弟件 */
    public UpInfo[] upInfo = new UpInfo[10];

    {
        for (int i = 0; i < upInfo.length; i++) {
            upInfo[i] = new UpInfo();
        }
    }
}
