package com.gzc.just.play.last.war.centralserver.config;

import javax.inject.Singleton;
import javax.sql.DataSource;

import dagger.BindsInstance;
import dagger.Component;

import com.gzc.just.play.last.war.centralserver.guild.repository.JdbcGuildMemberRepository;
import com.gzc.just.play.last.war.centralserver.guild.repository.JdbcGuildRepository;
import com.gzc.just.play.last.war.centralserver.hero.JdbcUserHeroRepository;
import com.gzc.just.play.last.war.centralserver.inventory.repository.JdbcInventoryRepository;
import com.gzc.just.play.last.war.centralserver.inventory.repository.JdbcItemRepository;
import com.gzc.just.play.last.war.centralserver.inventory.repository.JdbcItemStackRepository;
import com.gzc.just.play.last.war.centralserver.quest.repository.JdbcQuestProgressRepository;
import com.gzc.just.play.last.war.centralserver.quest.repository.JdbcQuestRepository;
import com.gzc.just.play.last.war.centralserver.repository.JdbcCentralPlayerRepository;
import com.gzc.just.play.last.war.centralserver.repository.JdbcStatusRepository;

/**
 * 中心服原生 JDBC 仓储的编译期子图：运行期数据源经 {@code @BindsInstance} 提供，
 * 10 个 {@code ProcessDao} 仓储由 {@code @Inject} 构造器构造，启动壳只做 provision 转发，
 * SHALL NOT 手写 {@code new} 构造第二套实例。
 */
@Singleton
@Component
public interface CentralRepositoryComponent {

    /** 获取由图构造的 JdbcCentralPlayerRepository。 */
    JdbcCentralPlayerRepository jdbcCentralPlayerRepository();

    /** 获取由图构造的 JdbcGuildMemberRepository。 */
    JdbcGuildMemberRepository jdbcGuildMemberRepository();

    /** 获取由图构造的 JdbcGuildRepository。 */
    JdbcGuildRepository jdbcGuildRepository();

    /** 获取由图构造的 JdbcInventoryRepository。 */
    JdbcInventoryRepository jdbcInventoryRepository();

    /** 获取由图构造的 JdbcItemRepository。 */
    JdbcItemRepository jdbcItemRepository();

    /** 获取由图构造的 JdbcItemStackRepository。 */
    JdbcItemStackRepository jdbcItemStackRepository();

    /** 获取由图构造的 JdbcQuestProgressRepository。 */
    JdbcQuestProgressRepository jdbcQuestProgressRepository();

    /** 获取由图构造的 JdbcQuestRepository。 */
    JdbcQuestRepository jdbcQuestRepository();

    /** 获取由图构造的 JdbcStatusRepository。 */
    JdbcStatusRepository jdbcStatusRepository();

    /** 获取由图构造的 JdbcUserHeroRepository。 */
    JdbcUserHeroRepository jdbcUserHeroRepository();

    /** 构建器：运行期数据源由唯一装配点提供。 */
    @Component.Builder
    interface Builder {

        /** 绑定运行期数据源。 */
        @BindsInstance
        Builder dataSource(DataSource dataSource);

        /** 构建编译期子图。 */
        CentralRepositoryComponent build();
    }

    /** 按运行期数据源创建子图，供启动壳转发。 */
    static CentralRepositoryComponent create(DataSource dataSource) {
        return DaggerCentralRepositoryComponent.builder().dataSource(dataSource).build();
    }
}
