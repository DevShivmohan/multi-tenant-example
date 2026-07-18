package com.multi.tenancy.config;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import org.flywaydb.core.Flyway;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;

import javax.sql.DataSource;

@Configuration
@EnableConfigurationProperties(MasterDataSourceProperties.class)
public class MasterDataSourceConfig {

    private final MasterDataSourceProperties props;

    public MasterDataSourceConfig(MasterDataSourceProperties props) {
        this.props = props;
    }

    @Bean(name = "masterDataSource")
    public DataSource masterDataSource() {
        HikariConfig hikari = new HikariConfig();
        hikari.setPoolName("HikariPool-master");
        hikari.setJdbcUrl(props.getUrl());
        hikari.setUsername(props.getUsername());
        hikari.setPassword(props.getPassword());
        hikari.setDriverClassName(
                props.getDriverClassName() != null ? props.getDriverClassName() : "org.postgresql.Driver"
        );
        hikari.setMaximumPoolSize(props.getPool().getMaximumPoolSize());
        hikari.setMinimumIdle(props.getPool().getMinimumIdle());
        hikari.setConnectionTimeout(props.getPool().getConnectionTimeout());
        hikari.setIdleTimeout(props.getPool().getIdleTimeout());
        hikari.setMaxLifetime(props.getPool().getMaxLifetime());

        HikariDataSource ds = new HikariDataSource(hikari);

        // Migrate master_db's own schema (tenant_configs table) before anything reads from it
        Flyway.configure()
                .dataSource(ds)
                .locations("classpath:db/migration/master")
                .baselineOnMigrate(true)
                .load()
                .migrate();

        return ds;
    }

    @Bean(name = "masterJdbcTemplate")
    public JdbcTemplate masterJdbcTemplate(DataSource masterDataSource) {
        return new JdbcTemplate(masterDataSource);
    }
}