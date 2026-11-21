package com.gzc.just.play.last.war.sceneserver.attribute;

/**
 * 暴击结果
 */
public class CriticalResult {
    final boolean critical;

    final float damage;

    public CriticalResult(boolean critical, float damage) {
        this.critical = critical;
        this.damage = damage;
    }

    public boolean isCritical() {
        return critical;
    }

    public float getDamage() {
        return damage;
    }
}
