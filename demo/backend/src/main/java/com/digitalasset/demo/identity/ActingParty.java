// Copyright (c) 2026, Digital Asset (Switzerland) GmbH and/or its affiliates. All rights reserved.
// SPDX-License-Identifier: 0BSD

package com.digitalasset.demo.identity;

import com.digitalasset.demo.config.LeasingParties;
import jakarta.servlet.http.HttpServletRequest;
import org.openapitools.model.Role;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.server.ResponseStatusException;

/**
 * Which organisation a request belongs to, taken from the door it came in by.
 *
 * <p>This is what used to be a login. Each organisation has a hostname of its own —
 * car-dealer.localhost, customer.localhost, leasing-company.localhost — and nginx binds each one to
 * exactly one role, in the {@code map} at the top of {@code config/nginx/frontend.conf}, and states
 * it in {@code X-Leasing-Role}. There is no session, no credential and nothing for a request to
 * choose: reaching the dealer's participant means knocking on the dealer's door.
 *
 * <p>The header is not a claim the client makes. nginx sets it with {@code proxy_set_header}, which
 * discards whatever arrived under that name, and refuses a hostname on the wrong port before the
 * proxy is reached at all. A request carrying no header has bypassed nginx — that is the only way
 * to produce one — and is refused here rather than defaulted to somebody.
 *
 * <p>Resolve on the request thread. The header lives on the request, and the service methods hand
 * their bodies to {@code traceServiceCallAsync}, which runs them on a ForkJoinPool thread where the
 * request is no longer in scope. Every caller therefore reads the party first and closes over it.
 */
@Component
public class ActingParty {

  /** Set by nginx, per door. Never read from the client. */
  public static final String ROLE_HEADER = "X-Leasing-Role";

  private final LeasingParties parties;

  public ActingParty(LeasingParties parties) {
    this.parties = parties;
  }

  /** The organisation this request belongs to, with the participant and PQS database it needs. */
  public LeasingParties.Deployment organisation() {
    Role role = role();
    return parties
        .byRole(role)
        .orElseThrow(
            () ->
                // Configured but not running: the role is one of the three, and this
                // deployment has no party for it because its profile is off. 503 rather
                // than 404 — come back when it is up.
                new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    String.format("The %s is not running in this deployment", role.getValue())));
  }

  /** The party to read and submit as. */
  public String party() {
    return organisation().getParty();
  }

  private Role role() {
    String header = header();
    try {
      return Role.valueOf(header);
    } catch (IllegalArgumentException e) {
      throw new ResponseStatusException(
          HttpStatus.BAD_REQUEST,
          String.format("%s: %s names no organisation this application knows", ROLE_HEADER, header),
          e);
    }
  }

  private String header() {
    if (!(RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attrs)) {
      throw new IllegalStateException(
          "No request in scope. The acting party comes from a request header, so it has to be read"
              + " on the request thread — see the class comment.");
    }
    HttpServletRequest request = attrs.getRequest();
    String header = request.getHeader(ROLE_HEADER);
    if (header == null || header.isBlank()) {
      throw new ResponseStatusException(
          HttpStatus.BAD_REQUEST,
          String.format(
              "No %s header. Reach the application through one of its doors —"
                  + " car-dealer.localhost, customer.localhost or leasing-company.localhost —"
                  + " rather than the backend port directly.",
              ROLE_HEADER));
    }
    return header.trim();
  }
}
