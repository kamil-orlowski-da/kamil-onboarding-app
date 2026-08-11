// One route, two screens. Which one you get is decided by which door you opened.
//
// A dealer and a customer are not the same user with different buttons enabled: the dealer
// owns cars and offers them, the customer only ever sees what has been offered. Those are
// different tables of different contracts, so they are different views rather than one
// view full of conditionals.
//
// This only decides what is worth rendering. It is not the boundary — the ledger is. A
// customer's participant holds no `Vehicle`, so the dealer's inventory would be empty on
// that door anyway, and its form would be refused by the backend. Routing on the role
// spares them a screen that could only disappoint; it does not protect anything.
//
// The leasing company gets the customer's screen, and correctly finds it empty: a listing
// discloses to its viewer and nobody else, and nobody lists a car to them. That is the
// point of the screen, so it is a better answer than hiding the page.

import React, { useEffect } from 'react'
import { usePartyStore } from '../stores/partyStore'
import DealerVehiclesView from './DealerVehiclesView'
import CustomerVehiclesView from './CustomerVehiclesView'

const VehiclesView: React.FC = () => {
    const { self, fetchSelf } = usePartyStore()

    // The header asks for this too, and the answer cannot change while the app is running.
    // Asked again here all the same, so which screen renders does not depend on another
    // component having mounted first.
    useEffect(() => {
        fetchSelf()
    }, [fetchSelf])

    // Nothing, rather than a guess. Rendering the dealer's screen while the role is unknown
    // would flash an inventory and an add form at a customer, and the fetch is one request
    // against the local backend.
    if (self === null) {
        return <p>Loading…</p>
    }

    return self.role === 'CarDealer' ? <DealerVehiclesView /> : <CustomerVehiclesView />
}

export default VehiclesView
