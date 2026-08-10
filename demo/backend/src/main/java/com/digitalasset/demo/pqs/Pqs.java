// Copyright (c) 2026, Digital Asset (Switzerland) GmbH and/or its affiliates. All rights reserved.
// SPDX-License-Identifier: 0BSD

package com.digitalasset.demo.pqs;

import static com.digitalasset.demo.utility.TracingUtils.*;

import com.digitalasset.transcode.Converter;
import com.digitalasset.transcode.codec.json.JsonStringCodec;
import com.digitalasset.transcode.java.ContractId;
import com.digitalasset.transcode.java.Template;
import com.digitalasset.transcode.java.Utils;
import com.digitalasset.transcode.schema.Dictionary;
import com.digitalasset.transcode.schema.Identifier;
import daml.Daml;
import io.opentelemetry.instrumentation.annotations.WithSpan;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowCallbackHandler;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Component;

/**
 * PQS adapter that provides access to Daml contracts from a Postgres database.
 *
 * <p>Every read names the party reading. There is one PQS database per participant, each holding
 * only the contracts its own party is a stakeholder on, so the reading party decides which database
 * answers — and reading as the wrong one returns the wrong contracts rather than an error. Pass the
 * party the request is acting as, which is what {@link
 * com.digitalasset.demo.identity.ActingParty#party()} hands you.
 *
 * <p>An empty result for a party that plainly should see something is the failure mode to know
 * about here: a missing {@code ReadAs} grant, a stalled Scribe pipeline and correct Canton
 * isolation are indistinguishable from this side.
 */
@Component
public class Pqs {

  private static final Logger logger = LoggerFactory.getLogger(Pqs.class);

  private final PqsDataSources dataSources;
  private final Dictionary<Converter<String, Object>> json2Dto;

  @Autowired
  public Pqs(PqsDataSources dataSources) {
    this.dataSources = dataSources;
    this.json2Dto = Utils.getConverters(new JsonStringCodec(true, true, false), Daml.ENTITIES);
  }

  private JdbcTemplate as(String readAs) {
    JdbcTemplate template = dataSources.byParty().get(readAs);
    if (template == null) {
      throw new IllegalArgumentException(
          String.format(
              "No PQS database for party %s. This deployment knows %s.",
              readAs, dataSources.byParty().keySet()));
    }
    return template;
  }

  /** Retrieves all active contracts of a specific template type visible to {@code readAs}. */
  @WithSpan
  public <T extends Template> CompletableFuture<List<Contract<T>>> active(
      String readAs, Class<T> clazz) {
    Identifier identifier = Utils.getTemplateIdByClass(clazz);
    var ctx =
        tracingCtx(logger, "active", "templateId", identifier.qualifiedName(), "readAs", readAs);
    return runAndTraceAsync(
        ctx,
        () -> {
          String sql = "select contract_id, payload from active(?)";
          return as(readAs)
              .query(sql, new PqsContractRowMapper<>(identifier), identifier.qualifiedName());
        });
  }

  /** Retrieves all active contracts of a specific template type with a custom WHERE clause. */
  @WithSpan
  public <T extends Template> CompletableFuture<List<Contract<T>>> activeWhere(
      String readAs, Class<T> clazz, String whereClause, Object... params) {
    Identifier identifier = Utils.getTemplateIdByClass(clazz);
    var ctx =
        tracingCtx(
            logger,
            "activeWhere",
            "templateId",
            identifier.qualifiedName(),
            "readAs",
            readAs,
            "whereClause",
            whereClause);
    return runAndTraceAsync(
        ctx,
        () -> {
          String sql = "select contract_id, payload from active(?) where " + whereClause;
          return as(readAs)
              .query(
                  sql,
                  new PqsContractRowMapper<>(identifier),
                  combineParams(identifier.qualifiedName(), params));
        });
  }

  /** Retrieves a contract by its contract ID from the underlying store. */
  @WithSpan
  public <T extends Template> CompletableFuture<Optional<Contract<T>>> contractByContractId(
      String readAs, Class<T> clazz, Object... params) {
    Identifier identifier = Utils.getTemplateIdByClass(clazz);
    var ctx =
        tracingCtx(
            logger,
            "PQS contractByContractId",
            "templateId",
            identifier.qualifiedName(),
            "readAs",
            readAs,
            "params",
            params);
    return runAndTraceAsync(
        ctx,
        () -> {
          String sql = "select contract_id, payload from active(?) where contract_id = ?";
          try {
            return Optional.ofNullable(
                as(readAs)
                    .queryForObject(
                        sql,
                        new PqsContractRowMapper<>(identifier),
                        combineParams(identifier.qualifiedName(), params)));
          } catch (EmptyResultDataAccessException e) {
            return Optional.empty();
          }
        });
  }

  @WithSpan
  public CompletableFuture<Void> query(
      String readAs, String sql, RowCallbackHandler callback, Object... params) {
    var ctx = tracingCtx(logger, "query", "readAs", readAs, "sql", sql, "params", params);
    return runAndTraceAsync(
        ctx,
        () -> {
          as(readAs).query(sql, callback, params);
          return null;
        });
  }

  private Object[] combineParams(String qname, Object... params) {
    Object[] combined = new Object[params.length + 1];
    combined[0] = qname;
    System.arraycopy(params, 0, combined, 1, params.length);
    return combined;
  }

  public Dictionary<Converter<String, Object>> getJson2Dto() {
    return json2Dto;
  }

  private class PqsContractRowMapper<T extends Template> implements RowMapper<Contract<T>> {
    private final Identifier templateId;

    public PqsContractRowMapper(Identifier templateId) {
      this.templateId = templateId;
    }

    @WithSpan
    @Override
    public Contract<T> mapRow(ResultSet rs, int rowNum) throws SQLException {
      return new Contract<>(
          new ContractId<>(rs.getString("contract_id")),
          (T) json2Dto.template(templateId).convert(rs.getString("payload")));
    }
  }
}
