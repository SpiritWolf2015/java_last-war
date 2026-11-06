package com.gzc.just.play.last.war.sceneserver.battle.di;

import java.lang.annotation.Documented;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import javax.inject.Qualifier;

/** 引导战（GUIDE1 / GUIDE2）的 GC 来源消息处理器表。 */
@Qualifier
@Documented
@Retention(RetentionPolicy.RUNTIME)
public @interface GuideGcMessages {
}
