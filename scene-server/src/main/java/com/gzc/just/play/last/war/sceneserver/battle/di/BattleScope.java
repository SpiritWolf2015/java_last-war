package com.gzc.just.play.last.war.sceneserver.battle.di;

import java.lang.annotation.Documented;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import javax.inject.Scope;

/**
 * 战斗作用域：标记绑定到每场战斗对象图上的实例。
 *
 * <p>与进程级 {@code @Singleton} 区分：同一进程内每场战斗拥有独立的
 * {@code BattleComponent}，带本注解的绑定在该组件内只创建一次，
 * 战斗结束随组件一同回收；跨战斗 SHALL NOT 共享。
 */
@Scope
@Documented
@Retention(RetentionPolicy.RUNTIME)
public @interface BattleScope {
}
