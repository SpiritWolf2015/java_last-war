package com.gzc.just.play.last.war.centralserver.config.cs;

/**
 * 机器人 AI 行为配置（移植 C++ SRobotAICfg，FBAll_Const.h:2037，84 字节无填充）。
 *
 * C++ 对同一份 RobotAICfg.xml 按三种 AI 类型各加载一次（Guide/PvE/Match），
 * 因此内存里是 3 份、n32AiType 不同。
 */
public class SRobotAICfg {

    /** ERobotAIType：0=Guide，1=PvE，2=Match */
    public int aiType;
    /** XML 属性 un32ID */
    public int id;
    /** XML 键 n32FunctionID */
    public int modelID;
    /** XML 键 n32NodeID */
    public int nodeType;
    /** XML 键 n32ExNodeID */
    public int parentID;
    /** XML 键 n32Value，逗号分隔，最多 16 */
    public final int[] parameters = new int[16];
}
