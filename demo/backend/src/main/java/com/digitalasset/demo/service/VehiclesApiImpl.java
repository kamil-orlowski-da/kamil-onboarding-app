// Copyright (c) 2026, Digital Asset (Switzerland) GmbH and/or its affiliates. All rights reserved.
// SPDX-License-Identifier: 0BSD

package com.digitalasset.demo.service;

import static com.digitalasset.demo.service.ServiceUtils.ensurePresent;
import static com.digitalasset.demo.service.ServiceUtils.traceServiceCallAsync;
import static com.digitalasset.demo.utility.TracingUtils.tracingCtx;

import com.digitalasset.demo.api.VehiclesApi;
import com.digitalasset.demo.config.LeasingParties;
import com.digitalasset.demo.identity.ActingParty;
import com.digitalasset.demo.ledger.LedgerApi;
import com.digitalasset.demo.pqs.Pqs;
import com.digitalasset.transcode.java.Party;
import demo_leasing.leasing.vehicle.Vehicle;
import io.opentelemetry.instrumentation.annotations.WithSpan;
import java.math.BigDecimal;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import org.openapitools.model.CreateVehicleListingRequest;
import org.openapitools.model.CreateVehicleRequest;
import org.openapitools.model.Role;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.server.ResponseStatusException;

/**
 * Vehicles on the ledger: the dealer's inventory, and putting a car on offer.
 *
 * <p>The first endpoints here backed by Canton rather than by backend memory. Who the parties are
 * is configuration ({@link LeasingParties}); a vehicle is the asset the whole workflow moves, so it
 * belongs on the ledger, and it is the ledger that decides who may see or change one.
 *
 * <p>Every read and write names the acting party. There is one participant and one PQS database per
 * organisation, so the door a request came in by decides which ledger answers — a dealer reading
 * vehicles sees the dealer's participant, and the customer's holds nothing of theirs.
 *
 * <p>Reads come from PQS, which trails the ledger, so a read straight after a write may not show
 * it. Nothing here hides that — {@code POST /vehicles} could not return the new contract even if it
 * wanted to, because {@link LedgerApi#create} discards the transaction.
 */
@Controller
@RequestMapping("${openapi.asset.base-path:}")
public class VehiclesApiImpl implements VehiclesApi {
  private static final Logger logger = LoggerFactory.getLogger(VehiclesApiImpl.class);

  private final Pqs pqs;
  private final LedgerApi ledger;
  private final LeasingParties parties;
  private final ActingParty acting;

  @Autowired
  public VehiclesApiImpl(Pqs pqs, LedgerApi ledger, LeasingParties parties, ActingParty acting) {
    this.pqs = pqs;
    this.ledger = ledger;
    this.parties = parties;
    this.acting = acting;
  }

  @Override
  @WithSpan
  public CompletableFuture<ResponseEntity<List<org.openapitools.model.Vehicle>>> listVehicles(
      String owner) {
    // Read on the request thread, before the trace: the acting party comes from a request
    // header, and traceServiceCallAsync runs its body on a ForkJoinPool thread where the
    // request is no longer in scope.
    String actingParty = acting.party();
    var ctx = tracingCtx(logger, "listVehicles", "owner", owner);
    return traceServiceCallAsync(
        ctx,
        () ->
            // Read from the acting party's own PQS database — the only one that can hold
            // contracts they are a stakeholder on. Filtered in the stream rather than in SQL:
            // every vehicle a party can see fits in memory at demo scale, and Pqs.activeWhere
            // is where a payload-column filter would go once it does not.
            pqs.active(actingParty, Vehicle.class)
                .thenApply(
                    contracts ->
                        ResponseEntity.ok(
                            contracts.stream()
                                .filter(
                                    c ->
                                        owner == null
                                            || owner.isBlank()
                                            || owner.equals(c.payload.getOwner.getParty))
                                .map(VehicleMapping::toApi)
                                // PQS returns no order of its own. Sorted by VIN so the table
                                // does not reshuffle between reads.
                                .sorted(
                                    Comparator.comparing(org.openapitools.model.Vehicle::getVin))
                                .toList())));
  }

  @Override
  @WithSpan
  public CompletableFuture<ResponseEntity<Void>> createVehicle(
      String commandId, CreateVehicleRequest request) {
    String actingParty = acting.party();
    var ctx =
        tracingCtx(logger, "createVehicle", "owner", request.getOwner(), "vin", request.getVin());
    return traceServiceCallAsync(
        ctx,
        () -> {
          String owner = requireSubmittableOwner(request.getOwner(), actingParty);
          // Defaults to the owner, which is a car on the forecourt. Blank counts as absent so
          // an untouched optional form field means the same as omitting it.
          String holder =
              request.getHolder() == null || request.getHolder().isBlank()
                  ? owner
                  : request.getHolder().trim();

          Vehicle vehicle =
              new Vehicle(
                  new Party(owner),
                  request.getVin(),
                  new Party(holder),
                  request.getMake(),
                  request.getModel(),
                  // int32 in the API, Int64 on the ledger.
                  request.getYear().longValue());

          return ledger
              .create(owner, vehicle, commandId)
              .thenApply(ignored -> ResponseEntity.status(HttpStatus.CREATED).<Void>build());
        });
  }

  @Override
  @WithSpan
  public CompletableFuture<ResponseEntity<org.openapitools.model.VehicleListing>> listVehicle(
      String contractId, String commandId, CreateVehicleListingRequest request) {
    String actingParty = acting.party();
    var ctx = tracingCtx(logger, "listVehicle", "contractId", contractId);
    return traceServiceCallAsync(
        ctx,
        () ->
            pqs.contractByContractId(actingParty, Vehicle.class, contractId)
                .thenCompose(
                    optContract -> {
                      var vehicle =
                          ensurePresent(
                              optContract, "Vehicle not found for contract %s", contractId);
                      // The ledger's owner, not one supplied by the caller: whoever owns the
                      // car is the only party who can exercise the choice.
                      requireSubmittableOwner(vehicle.payload.getOwner.getParty, actingParty);

                      // Deployment configuration, not a request field. Listing a car is what
                      // discloses it, and letting a caller name the party it gets disclosed
                      // to would make this endpoint the thing deciding who sees what — which
                      // is the job the ledger is here to do. With one customer in the cast
                      // there is exactly one answer; a deployment with several needs a real
                      // choice of viewer in the request, and this line is where that goes.
                      String viewer =
                          ensurePresent(
                                  parties.byRole(Role.CUSTOMER),
                                  "No customer is configured in this deployment")
                              .getParty();

                      // Already matched against the Price pattern by Bean Validation, so this
                      // cannot throw. Numeric 10 also cannot round it, since the pattern caps
                      // it at ten decimal places.
                      BigDecimal price = new BigDecimal(request.getPrice());

                      return ledger
                          .exerciseAndGetResult(
                              actingParty,
                              vehicle.contractId,
                              new Vehicle.Vehicle_List(price, new Party(viewer)),
                              commandId)
                          .thenApply(
                              listingCid ->
                                  // Assembled rather than read back: exercising a choice
                                  // returns its result, and every other field is either the
                                  // request or the vehicle we just fetched. A PQS re-read here
                                  // would race the lag.
                                  //
                                  // The inlined vehicle is the same car the choice copied onto
                                  // the listing, read from the source it was copied from — so
                                  // this body matches what GET /vehicle-listings will return
                                  // for the contract, not merely resemble it.
                                  ResponseEntity.status(HttpStatus.CREATED)
                                      .body(
                                          new org.openapitools.model.VehicleListing(
                                              listingCid.getContractId,
                                              vehicle.payload.getOwner.getParty,
                                              viewer,
                                              VehicleMapping.toApiPrice(price),
                                              VehicleMapping.toListed(vehicle))));
                    }));
  }

  /**
   * The party to own the vehicle, or the first rung of the ladder that says no.
   *
   * <p>Three distinct mistakes, three statuses, and the order matters — each rung assumes the ones
   * above it passed:
   *
   * <ul>
   *   <li><b>404</b> — not one of the three parties this deployment knows.
   *   <li><b>400</b> — known, but not the car dealer. Malformed with respect to the configured cast
   *       rather than forbidden. Demo-scoped: once a lease can transfer a car, a leasing company
   *       owns vehicles too and this rung goes.
   *   <li><b>403</b> — somebody else's inventory. The one that survives any topology change; it is
   *       what you would enforce on a real deployment too.
   * </ul>
   *
   * <p>A fourth rung used to sit below these, rejecting any owner other than the single party the
   * backend could act as. It went with the split: there are three connections now, and the acting
   * party is one of them by construction, so the 403 above already covers it.
   *
   * <p>403 rather than 501, deliberately: it is a fact about who this door lets you act as, and
   * {@code frontend/src/utils/error.ts} shows a 403 body through {@code toast.displayError} while
   * 501 falls into the generic "Unexpected error" branch that discards the message — and the body
   * is the entire point.
   */
  private String requireSubmittableOwner(String owner, String actingParty) {
    var actor = ensurePresent(parties.byParty(owner), "No known party %s", owner);

    if (actor.getRole() != Role.CAR_DEALER) {
      throw new ResponseStatusException(
          HttpStatus.BAD_REQUEST,
          String.format(
              "Party %s is the %s, and only a CarDealer can own inventory",
              owner, actor.getRole().getValue()));
    }

    if (!owner.equals(actingParty)) {
      throw new ResponseStatusException(
          HttpStatus.FORBIDDEN,
          String.format("This door acts as %s and cannot act for %s", actingParty, owner));
    }

    return owner;
  }
}
