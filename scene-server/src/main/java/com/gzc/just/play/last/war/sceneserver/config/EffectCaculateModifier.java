package com.gzc.just.play.last.war.sceneserver.config;

/**
 * 单条加成项：对齐 C++ `(cate[i], value[i])`。
 */
public class EffectCaculateModifier {
    EffectCaculateCate cate;

    /** 千分比。 */
    int permille;

    public EffectCaculateModifier() {
    }

    public EffectCaculateModifier(EffectCaculateCate cate, int permille) {
        this.cate = cate;
        this.permille = permille;
    }

    public EffectCaculateCate getCate() {
        return cate;
    }

    public void setCate(EffectCaculateCate cate) {
        this.cate = cate;
    }

    public int getPermille() {
        return permille;
    }

    public void setPermille(int permille) {
        this.permille = permille;
    }
}
