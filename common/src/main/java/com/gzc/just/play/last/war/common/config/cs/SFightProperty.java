package com.gzc.just.play.last.war.common.config.cs;

/**
 * 战斗属性表（移植 C++ SFightProperty，FBAll_Const.h:1614）。
 *
 * 字段顺序与 C++ struct 一致，供 Codec 按 offset 编码；共 20 个 int32（80 字节，无 padding）。
 */
public class SFightProperty {

    public int phyAttPower;

    public int magicAttPower;

    public int phyDefAbility;

    public int magicDefAbility;

    public int moveSpeed;

    public int attackSpeed;

    public int attackDist;

    public int maxHP;

    public int maxMP;

    public int hpRecover;

    public int mpRecover;

    public int reliveSecond;

    public int criPersent;

    public int criHarm;

    public int cpRecover;

    public int dizzinessCounter;

    public int silenceCounter;

    public int disarmCounter;

    public int restrainCounter;

    public int invisibleCounter;
}
