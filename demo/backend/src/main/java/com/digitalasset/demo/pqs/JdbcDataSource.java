// Copyright (c) 2026, Digital Asset (Switzerland) GmbH and/or its affiliates. All rights reserved.
// SPDX-License-Identifier: 0BSD

package com.digitalasset.demo.pqs;

import com.digitalasset.demo.config.LeasingParties;
import com.digitalasset.demo.config.PostgresConfig;
import java.util.LinkedHashMap;
import java.util.Map;
import javax.sql.DataSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

/**
 * One PQS connection per organisation.
 *
 * <p>Each participant has a Scribe pipeline of its own writing to a database of its own, so there
 * is no single database that holds "the ledger" — there is one per party, each containing only what
 * that party is a stakeholder on. Reading as the wrong party is therefore not a permission error
 * but a wrong answer, which is why {@link Pqs} takes the reading party rather than defaulting.
 *
 * <p>Everything but the database name is shared: the same Postgres server, user and password serve
 * all three, because in LocalNet they are databases in one instance.
 */
@Configuration
public class JdbcDataSource {

  private final Logger logger = LoggerFactory.getLogger(JdbcDataSource.class);

  @Autowired private PostgresConfig postgresConfig;

  @Autowired private LeasingParties leasingParties;

  private DataSource dataSourceFor(String database) {
    DriverManagerDataSource dataSource = new DriverManagerDataSource();
    dataSource.setDriverClassName("org.postgresql.Driver");
    String url =
        String.format(
            "jdbc:postgresql://%s:%d/%s",
            postgresConfig.getHost(), postgresConfig.getPort(), database);
    logger.info("Connecting to {} as {}", url, postgresConfig.getUsername());
    dataSource.setUrl(url);
    dataSource.setUsername(postgresConfig.getUsername());
    dataSource.setPassword(postgresConfig.getPassword()); // TODO: Make password optional
    return dataSource;
  }

  /**
   * A {@link JdbcTemplate} per party. Ordered so the first entry is the car dealer's, which is what
   * the fallback beans below expose for anything that has no party to read as.
   */
  @Bean
  public PqsDataSources pqsDataSources() {
    Map<String, JdbcTemplate> byParty = new LinkedHashMap<>();
    leasingParties
        .active()
        .forEach(
            d -> byParty.put(d.getParty(), new JdbcTemplate(dataSourceFor(d.getPqsDatabase()))));
    if (byParty.isEmpty()) {
      throw new IllegalStateException(
          "No leasing party has a party id — splice-onboarding has not run, or every profile is"
              + " off. The backend cannot read any PQS database.");
    }
    return new PqsDataSources(byParty);
  }

  /**
   * The default connection, kept so Spring Boot does not try to autoconfigure a {@code DataSource}
   * of its own and so that anything injecting a bare {@link JdbcTemplate} still resolves. It is the
   * first active party's — never assume it is the caller's.
   */
  @Bean
  @Primary
  public DataSource dataSource() {
    return dataSourceFor(leasingParties.active().getFirst().getPqsDatabase());
  }

  @Bean
  public JdbcTemplate jdbcTemplate(DataSource dataSource) {
    return new JdbcTemplate(dataSource);
  }
}
