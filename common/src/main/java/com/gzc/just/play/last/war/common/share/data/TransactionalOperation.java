package com.gzc.just.play.last.war.common.share.data;

/** 事务操作接口：在事务中执行并返回结果。 */
@FunctionalInterface
public interface TransactionalOperation<T> {

    T execute();
}
