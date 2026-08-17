// The customer's side of Vehicles: what has been offered to them, and for how much.
//
// Deliberately not the dealer's screen with the controls taken away. There is no inventory
// here because there is nothing to hide — the customer's participant holds no `Vehicle`
// contract at all, so `GET /vehicles` would come back empty on its own and a table of
// nothing would suggest the cars were merely elsewhere. What they hold is listings, and a
// listing is the whole of what they know about a car.
//
// So every column below comes off the listing's own payload: `Vehicle_List` copies the
// car's fields onto it, and that copy is what disclosure means here. No holder column, for
// the same reason it is missing on the dealer's screen — the choice does not copy one.
// Price is a string from the wire to the cell, never parsed.

import React, { useEffect } from 'react'
import { useVehicleStore } from '../stores/vehicleStore'

const CustomerVehiclesView: React.FC = () => {
    const { listings, fetchListings } = useVehicleStore()

    useEffect(() => {
        fetchListings()
    }, [fetchListings])

    return (
        <div>
            <h2>Vehicles</h2>
            <p>
                Cars that have been offered to you. These are Daml contracts on your own
                participant: a dealer listing a car named you as the viewer, which is what put
                the car in front of you. Nothing on this screen is a search over what exists —
                a car nobody has offered you is not hidden here, it is absent.
            </p>

            {listings.length === 0 ? (
                <p>
                    Nothing on offer yet. A car reaches this page when the dealer lists it; if
                    they just did, the read may still be catching up — PQS trails the ledger.
                </p>
            ) : (
                <table className="table nowrap">
                    <thead>
                        <tr>
                            <th>Price</th>
                            <th>Make</th>
                            <th>Model</th>
                            <th>Year</th>
                            <th>VIN</th>
                            <th>Offered by</th>
                        </tr>
                    </thead>
                    <tbody>
                        {listings.map((listing) => (
                            <tr key={listing.contractId}>
                                <td>{listing.price}</td>
                                <td>{listing.vehicle.make}</td>
                                <td>{listing.vehicle.model}</td>
                                <td>{listing.vehicle.year}</td>
                                <td>
                                    <code>{listing.vehicle.vin}</code>
                                </td>
                                <td>
                                    <code>{listing.owner}</code>
                                </td>
                            </tr>
                        ))}
                    </tbody>
                </table>
            )}
        </div>
    )
}

export default CustomerVehiclesView
