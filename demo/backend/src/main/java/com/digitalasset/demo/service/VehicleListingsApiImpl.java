// Copyright (c) 2026, Digital Asset (Switzerland) GmbH and/or its affiliates. All rights reserved.
// SPDX-License-Identifier: 0BSD

package com.digitalasset.demo.service;

import static com.digitalasset.demo.service.ServiceUtils.traceServiceCallAsync;
import static com.digitalasset.demo.utility.TracingUtils.tracingCtx;

import com.digitalasset.demo.api.VehicleListingsApi;
import com.digitalasset.demo.identity.ActingParty;
import com.digitalasset.demo.pqs.Contract;
import com.digitalasset.demo.pqs.Pqs;
import demo_leasing.leasing.vehicle.Vehicle;
import demo_leasing.leasing.vehicle.VehicleListing;
import io.opentelemetry.instrumentation.annotations.WithSpan;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.RequestMapping;

/**
 * The showroom: which vehicles are currently on offer, and at what price.
 *
 * <p>Its own controller because the generator names interfaces from the first path segment, so
 * {@code /vehicle-listings} lands here rather than on {@code VehiclesApi}. That suits the model
 * anyway — a listing is a separate contract with its own lifecycle, and archiving one takes a car
 * off the market without touching the car.
 *
 * <p>You see the listings your own participant holds, and a listing has two stakeholders: the owner
 * who signed it and the viewer {@code Vehicle_List} disclosed it to. The dealer sees what they are
 * offering, the customer sees what they have been offered, and the leasing company — named on
 * neither — gets nothing. All three of those are the ledger deciding, not this endpoint.
 *
 * <p>One read, no join. A listing carries its own copy of the car's fields, so the vehicle in a
 * showroom row comes off the listing's payload. That is not a shortcut: a viewer is an observer on
 * the listing and nothing on the {@link Vehicle}, so their participant does not hold the contract a
 * join would need. Reading the car separately would work for the dealer and return an empty
 * showroom for the very party the listing exists to inform.
 */
@Controller
@RequestMapping("${openapi.asset.base-path:}")
public class VehicleListingsApiImpl implements VehicleListingsApi {
  private static final Logger logger = LoggerFactory.getLogger(VehicleListingsApiImpl.class);

  private final Pqs pqs;
  private final ActingParty acting;

  @Autowired
  public VehicleListingsApiImpl(Pqs pqs, ActingParty acting) {
    this.pqs = pqs;
    this.acting = acting;
  }

  @Override
  @WithSpan
  public CompletableFuture<ResponseEntity<List<org.openapitools.model.VehicleListing>>>
      listVehicleListings(String owner) {
    // Read on the request thread, before the trace: the acting party comes from a request
    // header, and traceServiceCallAsync runs its body on a ForkJoinPool thread where the
    // request is no longer in scope.
    String actingParty = acting.party();
    var ctx = tracingCtx(logger, "listVehicleListings", "owner", owner);
    return traceServiceCallAsync(
        ctx,
        () ->
            pqs.active(actingParty, VehicleListing.class)
                .thenApply(
                    contracts ->
                        ResponseEntity.ok(
                            contracts.stream()
                                .filter(
                                    c ->
                                        owner == null
                                            || owner.isBlank()
                                            || owner.equals(c.payload.getOwner.getParty))
                                // Cheapest first, which is what a showroom does. Sorted on
                                // the ledger's BigDecimal, before it becomes a string — "9"
                                // sorts after "10" as text.
                                .sorted(
                                    Comparator.comparing(
                                        (Contract<VehicleListing> c) -> c.payload.getPrice))
                                .map(VehicleMapping::toApiListing)
                                .toList())));
  }
}
