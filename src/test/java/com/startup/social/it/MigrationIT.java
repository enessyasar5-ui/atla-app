package com.startup.social.it;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ScriptUtils;

import java.sql.Connection;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Flyway'den önce kurulmuş, içi dolu bir veritabanı güncellenince veri kaybolmaz. */
class MigrationIT extends ApiIT {

    @Value("${spring.datasource.url}")
    private String url;
    @Value("${spring.datasource.username}")
    private String username;
    @Value("${spring.datasource.password}")
    private String password;

    @Test
    void oldDatabaseWithDataIsUpgradedInPlace() throws Exception {
        String oldUrl = url.replace("social_db_it", "social_db_old_it");
        DriverManagerDataSource old = new DriverManagerDataSource(oldUrl, username, password);
        flyway(old).cleanDisabled(false).load().clean();
        try (Connection connection = old.getConnection()) {
            ScriptUtils.executeSqlScript(connection, new ClassPathResource("db/migration/V1__baseline.sql"));
        }
        JdbcTemplate sql = new JdbcTemplate(old);
        sql.update("insert into companies (code, name) values ('OLD', 'Old company')");
        sql.update("insert into subscription_plans (name, interval_type, price, active) values ('Haftalik Ulasim', 'WEEKLY', 99.00, true)");

        flyway(old).load().migrate();
        flyway(old).load().migrate(); // ikinci açılış

        assertEquals("Old company", sql.queryForObject("select name from companies where code = 'OLD'", String.class));
        assertEquals(2, sql.queryForObject("select count(*) from subscription_plans", Integer.class));
        assertEquals(99.0, sql.queryForObject("select price from subscription_plans where name = 'Haftalik Ulasim'", Double.class),
                "var olan planın fiyatı değişmemeli");
    }

    private static org.flywaydb.core.api.configuration.FluentConfiguration flyway(DriverManagerDataSource dataSource) {
        // application.properties ile aynı ayar
        return Flyway.configure().dataSource(dataSource).baselineOnMigrate(true).baselineVersion("1");
    }
}
