package com.gzc.just.play.last.war.common.compat;

/** 生成主键持有器的默认实现。 */
public class GeneratedKeyHolder implements KeyHolder {

    private Number key;

    @Override
    public Number getKey() {
        return key;
    }

    @Override
    public void setKey(Number newKey) {
        this.key = newKey;
    }
}
