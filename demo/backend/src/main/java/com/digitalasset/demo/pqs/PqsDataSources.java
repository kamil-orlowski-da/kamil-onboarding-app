// Copyright (c) 2026, Digital Asset (Switzerland) GmbH and/or its affiliates. All rights reserved.
// SPDX-License-Identifier: 0BSD

package com.digitalasset.demo.pqs;

import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * The per-party PQS connections, wrapped rather than injected as a bare {@code Map}: Spring reads
 * {@code Map<String, JdbcTemplate>} as "every JdbcTemplate bean, by bean name", which is not this.
 */
public record PqsDataSources(Map<String, JdbcTemplate> byParty) {}
