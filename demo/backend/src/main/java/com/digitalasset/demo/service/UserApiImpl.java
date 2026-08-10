// Copyright (c) 2026, Digital Asset (Switzerland) GmbH and/or its affiliates. All rights reserved.
// SPDX-License-Identifier: 0BSD
package com.digitalasset.demo.service;

import com.digitalasset.demo.api.UserApi;
import com.digitalasset.demo.config.LeasingParties;
import com.digitalasset.demo.repository.TenantPropertiesRepository;
import com.digitalasset.demo.repository.TenantPropertiesRepository.TenantProperties;
import com.digitalasset.demo.security.AuthenticatedUserProvider;
import io.opentelemetry.instrumentation.annotations.WithSpan;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import org.openapitools.model.AuthenticatedUser;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.RequestMapping;

@Controller
@RequestMapping("${openapi.asset.base-path:}")
public class UserApiImpl implements UserApi {
  private final TenantPropertiesRepository tenantPropertiesRepository;
  private final AuthenticatedUserProvider authenticatedUserProvider;
  private final LeasingParties parties;

  @Autowired
  public UserApiImpl(
      TenantPropertiesRepository tenantPropertiesRepository,
      AuthenticatedUserProvider authenticatedUserProvider,
      LeasingParties parties) {
    this.tenantPropertiesRepository = tenantPropertiesRepository;
    this.authenticatedUserProvider = authenticatedUserProvider;
    this.parties = parties;
  }

  @Override
  @WithSpan
  public CompletableFuture<ResponseEntity<AuthenticatedUser>> getAuthenticatedUser() {
    return CompletableFuture.completedFuture(authenticatedUserProvider.getUser())
        .thenApply(
            maybeUser ->
                maybeUser
                    .map(
                        user -> {
                          // Lookup wallet URL from tenant properties
                          String walletUrl =
                              Optional.ofNullable(
                                      tenantPropertiesRepository.getTenant(user.tenantId()))
                                  .map(TenantProperties::getWalletUrl)
                                  .orElse(null);
                          // Create the AuthenticatedUser object
                          AuthenticatedUser out =
                              new AuthenticatedUser(
                                  user.username(),
                                  user.partyId(),
                                  user.roles(),
                                  user.isAdmin(),
                                  walletUrl);
                          // Which part this party plays in the leasing workflow. Left null for
                          // a party that is none of the three: being logged in says nothing
                          // about having a leasing role. A display hint only — every endpoint
                          // re-checks regardless of what the frontend rendered.
                          parties.roleOf(user.partyId()).ifPresent(out::setLeasingRole);
                          // Return the AuthenticatedUser in the response
                          return ResponseEntity.ok(out);
                        })
                    .orElse(ResponseEntity.status(HttpStatus.UNAUTHORIZED).build()));
  }
}
