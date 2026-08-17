// The dealer's side of Vehicles: the cars they own, and what they are asking for them.
//
// The first screen backed by the ledger rather than by backend memory, which shows in two
// places. Adding a car and offering it for sale are separate acts, because they are two
// contracts with two lifecycles — archiving a listing takes the car off the market and
// leaves the car alone. And the table is a view of the ledger a moment ago: PQS trails
// Canton, so a car may take a beat to appear.
//
// Only the car dealer's door routes here; see VehiclesView. That is a choice about what is
// worth showing, not a permission boundary — a customer who reached this screen anyway
// would find an empty inventory and a form the backend refuses, because the ledger says so
// and not because this file does.

import React, { useEffect, useState } from 'react'
import { useVehicleStore } from '../stores/vehicleStore'
import { usePartyStore } from '../stores/partyStore'

const AddVehicleForm: React.FC<{
    dealers: { party: string; name: string }[]
    ownParty?: string
    onSubmit: (vehicle: {
        owner: string
        vin: string
        make: string
        model: string
        year: number
    }) => Promise<void>
}> = ({ dealers, ownParty, onSubmit }) => {
    const [owner, setOwner] = useState('')
    const [vin, setVin] = useState('')
    const [make, setMake] = useState('')
    const [model, setModel] = useState('')
    const [year, setYear] = useState('2024')
    const [submitting, setSubmitting] = useState(false)

    // The dealer picked is not the organisation this door acts as. Unreachable in the cast
    // as it stands — one car dealer, and only their door renders this form — but a
    // deployment with two would put another dealer's name in the picker, and this door
    // cannot submit as them. The backend refuses it with an explanation either way; saying
    // it here is not the enforcement, only the earlier of the two.
    const notYou = owner !== '' && owner !== ownParty

    const handleSubmit = async (e: React.FormEvent) => {
        e.preventDefault()
        if (owner === '' || vin.trim() === '' || submitting) return
        setSubmitting(true)
        try {
            await onSubmit({
                owner,
                vin: vin.trim(),
                make: make.trim(),
                model: model.trim(),
                // The only place a number is parsed on this screen. A year is a count;
                // `price`, below, never is.
                year: parseInt(year, 10),
            })
            setVin('')
        } finally {
            setSubmitting(false)
        }
    }

    return (
        <form onSubmit={handleSubmit}>
            <div className="row">
                <div className="col-md-4 mb-3">
                    <label htmlFor="vehicle-owner" className="form-label">
                        Dealer
                    </label>
                    <select
                        id="vehicle-owner"
                        className="form-select"
                        value={owner}
                        onChange={(e) => setOwner(e.target.value)}
                        required
                    >
                        <option value="">Choose a dealer…</option>
                        {dealers.map((dealer) => (
                            <option key={dealer.party} value={dealer.party}>
                                {dealer.name}
                                {dealer.party === ownParty ? ' — you' : ''}
                            </option>
                        ))}
                    </select>
                </div>
                <div className="col-md-2 mb-3">
                    <label htmlFor="vehicle-vin" className="form-label">
                        VIN
                    </label>
                    <input
                        type="text"
                        id="vehicle-vin"
                        className="form-control"
                        placeholder="WBA1234567890ABCD"
                        value={vin}
                        onChange={(e) => setVin(e.target.value)}
                        required
                    />
                </div>
                <div className="col-md-2 mb-3">
                    <label htmlFor="vehicle-make" className="form-label">
                        Make
                    </label>
                    <input
                        type="text"
                        id="vehicle-make"
                        className="form-control"
                        placeholder="Volvo"
                        value={make}
                        onChange={(e) => setMake(e.target.value)}
                        required
                    />
                </div>
                <div className="col-md-2 mb-3">
                    <label htmlFor="vehicle-model" className="form-label">
                        Model
                    </label>
                    <input
                        type="text"
                        id="vehicle-model"
                        className="form-control"
                        placeholder="XC90"
                        value={model}
                        onChange={(e) => setModel(e.target.value)}
                        required
                    />
                </div>
                <div className="col-md-2 mb-3">
                    <label htmlFor="vehicle-year" className="form-label">
                        Year
                    </label>
                    <input
                        type="number"
                        id="vehicle-year"
                        className="form-control"
                        min={1901}
                        max={2099}
                        value={year}
                        onChange={(e) => setYear(e.target.value)}
                        required
                    />
                </div>
            </div>

            {notYou && (
                <div className="alert alert-warning">
                    This deployment can only submit commands as the party you are logged in as,
                    so a vehicle owned by that dealer cannot be created. Register the dealer
                    again on the Parties screen with <strong>This is me</strong> ticked.
                </div>
            )}

            <button type="submit" className="btn btn-primary" disabled={submitting}>
                {submitting ? 'Adding…' : 'Add vehicle'}
            </button>
        </form>
    )
}

// One row's worth of listing form, so each car keeps its own price field.
const ListVehicleForm: React.FC<{
    contractId: string
    onSubmit: (contractId: string, price: string) => Promise<void>
}> = ({ contractId, onSubmit }) => {
    // A string, and it stays one all the way to the ledger. `type="text"`, not
    // `type="number"`: a number input hands back a value that has been through a float.
    const [price, setPrice] = useState('')
    const [submitting, setSubmitting] = useState(false)

    const handleSubmit = async (e: React.FormEvent) => {
        e.preventDefault()
        if (price.trim() === '' || submitting) return
        setSubmitting(true)
        try {
            await onSubmit(contractId, price.trim())
            setPrice('')
        } finally {
            setSubmitting(false)
        }
    }

    return (
        <form onSubmit={handleSubmit} className="d-flex gap-2">
            <input
                type="text"
                className="form-control form-control-sm"
                style={{ maxWidth: '10rem' }}
                placeholder="38500.00"
                aria-label="Asking price"
                value={price}
                onChange={(e) => setPrice(e.target.value)}
            />
            <button type="submit" className="btn btn-sm btn-outline-primary" disabled={submitting}>
                {submitting ? 'Listing…' : 'List'}
            </button>
        </form>
    )
}

const DealerVehiclesView: React.FC = () => {
    const { vehicles, listings, fetchVehicles, fetchListings, createVehicle, listVehicle } =
        useVehicleStore()
    const { actors, self, fetchActors } = usePartyStore()

    useEffect(() => {
        fetchVehicles()
        fetchListings()
        fetchActors()
    }, [fetchVehicles, fetchListings, fetchActors])

    const dealers = actors.filter((actor) => actor.role === 'CarDealer')

    // Which cars are already on offer, so a row can say so. Keyed by the vehicle's contract
    // id, which is what the listing stores.
    const listedPrices = new Map(listings.map((l) => [l.vehicle.contractId, l.price]))

    return (
        <div>
            <h2>Vehicles</h2>
            <p>
                Cars on the ledger, and what they are on offer at. Unlike the parties above them,
                these are Daml contracts — they survive a restart, and a car is only in the
                showroom while somebody is offering it.
            </p>

            <h3>Add a vehicle</h3>
            {dealers.length === 0 ? (
                <p>
                    No car dealer in this deployment — its stack is not running, so there is
                    nobody who could own inventory.
                </p>
            ) : (
                <AddVehicleForm
                    dealers={dealers}
                    ownParty={self?.party}
                    onSubmit={(vehicle) => createVehicle(vehicle)}
                />
            )}

            <div className="mt-4">
                <h3>Inventory</h3>
                {vehicles.length === 0 ? (
                    <p>
                        No vehicles yet. If you just added one, the read may still be catching
                        up — PQS trails the ledger.
                    </p>
                ) : (
                    <table className="table nowrap">
                        <thead>
                            <tr>
                                <th>VIN</th>
                                <th>Make</th>
                                <th>Model</th>
                                <th>Year</th>
                                <th>Owner</th>
                                <th>On offer at</th>
                            </tr>
                        </thead>
                        <tbody>
                            {vehicles.map((vehicle) => (
                                <tr key={vehicle.contractId}>
                                    <td>
                                        <code>{vehicle.vin}</code>
                                    </td>
                                    <td>{vehicle.make}</td>
                                    <td>{vehicle.model}</td>
                                    <td>{vehicle.year}</td>
                                    <td>
                                        <code>{vehicle.owner}</code>
                                        {self?.party === vehicle.owner && (
                                            <span className="fw-bold"> — you</span>
                                        )}
                                    </td>
                                    <td>
                                        {listedPrices.has(vehicle.contractId) ? (
                                            listedPrices.get(vehicle.contractId)
                                        ) : (
                                            <ListVehicleForm
                                                contractId={vehicle.contractId}
                                                onSubmit={listVehicle}
                                            />
                                        )}
                                    </td>
                                </tr>
                            ))}
                        </tbody>
                    </table>
                )}
            </div>

            <div className="mt-4">
                <h3>Showroom</h3>
                <p>
                    What you are currently offering, and to whom. Listing a car names a viewer
                    and makes them an observer on the listing, so every row here is also a row
                    on that viewer&apos;s own Vehicles screen — the same contract read from
                    their participant, not this screen sending them anything.
                </p>
                <p>
                    The car in each row is the copy the listing carries, taken when it was listed
                    — which is how a customer sees a car whose <code>Vehicle</code> contract their
                    participant was never sent. No holder column for that reason: the listing does
                    not copy one, so nobody here knows who has the car.
                </p>
                {listings.length === 0 ? (
                    <p>Nothing on offer. List a car from the inventory above.</p>
                ) : (
                    <table className="table nowrap">
                        <thead>
                            <tr>
                                <th>Price</th>
                                <th>Make</th>
                                <th>Model</th>
                                <th>Year</th>
                                <th>VIN</th>
                                <th>Offered to</th>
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
                                        <code>{listing.viewer}</code>
                                    </td>
                                </tr>
                            ))}
                        </tbody>
                    </table>
                )}
            </div>
        </div>
    )
}

export default DealerVehiclesView
