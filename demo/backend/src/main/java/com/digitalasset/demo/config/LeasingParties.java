// Copyright (c) 2026, Digital Asset (Switzerland) GmbH and/or its affiliates. All rights reserved.
// SPDX-License-Identifier: 0BSD

package com.digitalasset.demo.config;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.openapitools.model.Role;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * The three organisations in the vehicle leasing workflow, and how to reach each one.
 *
 * <p>Configuration rather than domain state. There is exactly one car dealer, one leasing company
 * and one customer, each hosted on its own Canton participant, so who exists is settled at
 * deployment time and there is nothing to register at runtime — this replaces the in-memory
 * registry that lost every entry on restart.
 *
 * <p>A party id and a token arrive from {@code splice-onboarding} at container start. The party is
 * what makes an entry real: an organisation whose stack is not running has none, which is why
 * {@link #active()} rather than {@link #getParties()} is what the rest of the backend reads.
 *
 * <p>{@code ledgerPort} and {@code pqsDatabase} are the whole reason this is not just a list of
 * names: a party's contracts exist on its own participant and nowhere else, so reaching them means
 * reaching that node. {@code LedgerApi} and {@code Pqs} each open one connection per entry here and
 * pick between them by the acting party, which is the one whose door the request came in by.
 */
@Component
@ConfigurationProperties(prefix = "leasing")
public class LeasingParties {

  private List<Deployment> parties = new ArrayList<>();

  /** One organisation: who it is, and the participant and PQS database that hold its contracts. */
  public static class Deployment {
    private Role role;
    private String name;
    private String party;
    private String token;
    private int ledgerPort;
    private String pqsDatabase;

    public Role getRole() {
      return role;
    }

    public void setRole(Role role) {
      this.role = role;
    }

    public String getName() {
      return name;
    }

    public void setName(String name) {
      this.name = name;
    }

    public String getParty() {
      return party;
    }

    public void setParty(String party) {
      this.party = party;
    }

    /**
     * The backend's ledger token for this party, issued by {@code splice-onboarding} and handed
     * over through the onboarding volume. Not application authentication — there is none — but the
     * credential the backend presents to this organisation's participant.
     */
    public String getToken() {
      return token;
    }

    public void setToken(String token) {
      this.token = token;
    }

    public int getLedgerPort() {
      return ledgerPort;
    }

    public void setLedgerPort(int ledgerPort) {
      this.ledgerPort = ledgerPort;
    }

    public String getPqsDatabase() {
      return pqsDatabase;
    }

    public void setPqsDatabase(String pqsDatabase) {
      this.pqsDatabase = pqsDatabase;
    }
  }

  public List<Deployment> getParties() {
    return parties;
  }

  public void setParties(List<Deployment> parties) {
    this.parties = parties;
  }

  /**
   * The organisations whose stack is up. An entry with no party id is one whose profile is off, and
   * connecting to its participant would fail at startup rather than when somebody tried to use it.
   */
  public List<Deployment> active() {
    return parties.stream().filter(d -> d.getParty() != null && !d.getParty().isBlank()).toList();
  }

  /** The organisation a party id names, or empty if this deployment has never heard of it. */
  public Optional<Deployment> byParty(String party) {
    return party == null
        ? Optional.empty()
        : active().stream().filter(d -> party.equals(d.getParty())).findFirst();
  }

  /**
   * The organisation playing this role, or empty if its stack is not up.
   *
   * <p>How a request finds its party: nginx names the role, {@link
   * com.digitalasset.demo.identity.ActingParty} looks it up here. At most one entry per role, by
   * construction — there is exactly one car dealer.
   */
  public Optional<Deployment> byRole(Role role) {
    return role == null
        ? Optional.empty()
        : active().stream().filter(d -> role == d.getRole()).findFirst();
  }

  /** The leasing role a party plays, or empty if this deployment has never heard of it. */
  public Optional<Role> roleOf(String party) {
    return byParty(party).map(Deployment::getRole);
  }
}
