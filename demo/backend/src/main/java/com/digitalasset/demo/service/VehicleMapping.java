// Copyright (c) 2026, Digital Asset (Switzerland) GmbH and/or its affiliates. All rights reserved.
// SPDX-License-Identifier: 0BSD

package com.digitalasset.demo.service;

import com.digitalasset.demo.pqs.Contract;
import demo_leasing.leasing.vehicle.Vehicle;
import demo_leasing.leasing.vehicle.VehicleListing;
import java.math.BigDecimal;

/**
 * Ledger payloads to API models.
 *
 * <p>Its own class because two endpoints inline a vehicle: the inventory list and the showroom,
 * where each listing carries the car it is offering. They reach it from different sides — the
 * inventory from a {@code Vehicle} contract, the showroom from the copy on a {@code VehicleListing}
 * — so this is three conversions rather than one and a caller.
 *
 * <p>Spelled {@code toApiListing} rather than a third {@code toApi}, because both would take a
 * {@code Contract<?>} and erasure leaves them the same method.
 *
 * <p>The Daml classes and the generated API models share their names, so the API side is spelled
 * out in full throughout — the same convention upstream's {@code AppInstallsApiImpl} uses.
 */
final class VehicleMapping {

  private VehicleMapping() {}

  static org.openapitools.model.Vehicle toApi(Contract<Vehicle> contract) {
    Vehicle payload = contract.payload;
    return new org.openapitools.model.Vehicle(
        contract.contractId.getContractId,
        payload.getOwner.getParty,
        payload.getVin,
        payload.getHolder.getParty,
        payload.getMake,
        payload.getModel,
        // Daml's Int is 64-bit and the API says int32. Narrowing is safe for a production
        // year, and the spec's 1901-2099 bound means an out-of-range one never reaches the
        // ledger in the first place.
        payload.getYear.intValue());
  }

  /**
   * The same car, minus the holder, as a listing would describe it.
   *
   * <p>Only for the body of {@code POST /vehicles/{id}:list}, which has the {@code Vehicle}
   * contract in hand because it just read it. Dropping the holder is not tidying — it is what keeps
   * that body identical to the row {@code GET /vehicle-listings} will serve for the contract, which
   * copied every field but that one.
   */
  static org.openapitools.model.ListedVehicle toListed(Contract<Vehicle> contract) {
    Vehicle payload = contract.payload;
    return new org.openapitools.model.ListedVehicle(
        contract.contractId.getContractId,
        payload.getOwner.getParty,
        payload.getVin,
        payload.getMake,
        payload.getModel,
        payload.getYear.intValue());
  }

  /**
   * A listing, with the car it describes.
   *
   * <p>No {@code Vehicle} contract involved: {@code Vehicle_List} copies the car's fields onto the
   * listing, and this reads them back off it. That is what makes the showroom work for a viewer,
   * who is an observer on the listing and nothing on the vehicle — their participant holds the row
   * this is built from and does not hold the other one.
   *
   * <p>So the inlined vehicle is the car as of the moment it was listed, and {@code contractId} is
   * the only field of it that still points at live ledger state. It is a {@code ListedVehicle}
   * rather than a {@code Vehicle} because the listing does not copy the holder: a showroom row
   * genuinely does not know who has the car, and the API says so instead of inventing one.
   */
  static org.openapitools.model.VehicleListing toApiListing(Contract<VehicleListing> contract) {
    VehicleListing payload = contract.payload;
    var vehicle =
        new org.openapitools.model.ListedVehicle(
            payload.getVehicle.getContractId,
            // The listing's owner is the vehicle's: only the owner can exercise the choice.
            payload.getOwner.getParty,
            payload.getVin,
            payload.getMake,
            payload.getModel,
            payload.getYear.intValue());
    return new org.openapitools.model.VehicleListing(
        contract.contractId.getContractId,
        payload.getOwner.getParty,
        payload.getViewer.getParty,
        toApiPrice(payload.getPrice),
        vehicle);
  }

  /**
   * A ledger decimal as the API's price string.
   *
   * <p>Both halves of this are load-bearing. Daml's {@code Decimal} is {@code Numeric 10}, so
   * {@code 38500.00} comes back as {@code 38500.0000000000} and needs the zeros stripped. But
   * {@code stripTrailingZeros()} alone renders that as {@code 3.85E+4}, which fails the {@code
   * Price} pattern in the spec — so {@code toPlainString} is not cosmetic either.
   */
  static String toApiPrice(BigDecimal price) {
    return price.stripTrailingZeros().toPlainString();
  }
}
