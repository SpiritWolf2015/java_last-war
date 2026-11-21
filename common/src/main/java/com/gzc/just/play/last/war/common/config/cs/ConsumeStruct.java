package com.gzc.just.play.last.war.common.config.cs;

/** 消耗项（C++ ConsumeStruct：消耗类型 + 价格）。 */
public class ConsumeStruct {

    /** EConsumeType：0 = eConsumeType_Free（免费） */
    public int type;

    public int price;

    public ConsumeStruct(int type, int price) {
        this.type = type;
        this.price = price;
    }

    public boolean isFree() {
        return type == SHeroBuyCfg.CONSUME_TYPE_FREE;
    }
}
