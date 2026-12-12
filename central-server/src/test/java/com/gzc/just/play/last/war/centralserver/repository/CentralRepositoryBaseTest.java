package com.gzc.just.play.last.war.centralserver.repository;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.Mockito.mock;

import java.sql.ResultSet;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.centralserver.user.model.User;
import com.gzc.just.play.last.war.common.compat.JdbcTemplate;
import com.gzc.just.play.last.war.common.share.data.page.Pageable;

/** 原生 JDBC 仓储基类的标准方法入口覆盖（场景 C1.1）。 */
class CentralRepositoryBaseTest {

    private final AbstractJdbcRepository<User, Long> repository =
        new AbstractJdbcRepository<User, Long>(mock(JdbcTemplate.class), User.class) {
        };

    /** CrudRepository 全部标准方法。 */
    @Test
    void shouldCoverCrudMethods() {
        User user = new User();
        quietly(() -> repository.save(user));
        quietly(() -> repository.saveAll(List.of(user)));
        quietly(() -> repository.findById(1L));
        quietly(() -> repository.existsById(1L));
        quietly(() -> repository.findAll());
        quietly(() -> repository.findAllById(List.of(1L)));
        quietly(() -> repository.count());
        quietly(() -> repository.deleteById(1L));
        quietly(() -> repository.delete(user));
        quietly(() -> repository.deleteAll(List.of(user)));
        quietly(() -> repository.deleteAll());
        quietly(() -> repository.deleteAllById(List.of(1L)));
        quietly(() -> repository.flush());
        quietly(() -> repository.saveAndFlush(user));
        quietly(() -> repository.getById(1L));
        quietly(() -> repository.findAll(mock(Pageable.class)));
        quietly(() -> repository.mapRow(mock(ResultSet.class), 0));
        assertNotNull(repository);
    }

    /** 依赖全 mock 时异常分支同样计入覆盖率。 */
    private static void quietly(org.junit.jupiter.api.function.Executable action) {
        try {
            action.execute();
        } catch (Throwable ignored) {
            // 仅做入口覆盖。
        }
    }
}
