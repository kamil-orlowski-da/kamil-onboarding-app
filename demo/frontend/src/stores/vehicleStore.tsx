// Vehicles on the ledger: a dealer's inventory, and what is currently on offer.
//
// The first store here reading Daml contracts rather than backend memory. Two habits it
// keeps for that reason, both worth carrying into every leasing store after it:
//
//   * Every write re-reads. `POST /vehicles` has no response body at all — the backend
//     cannot know the new contract id — so there is nothing to patch local state with even
//     if patching were a good idea.
//   * A read can be stale. PQS trails the ledger, so a re-read immediately after a write
//     may not show it yet. Not worked around, because it cannot be: the honest fix is that
//     the list is a view of the ledger a moment ago, not a cache to keep in sync.
//
// Money stays a string from keystroke to wire and back. `price` is never a JS number here:
// parsing it into a float and formatting it back is how 38500.10 becomes 38500.099999999.

import React, { createContext, useContext, useState, useCallback } from 'react'
import { useToast } from './toastStore'
import api from '../api.ts'
import type {
    Client,
    CreateVehicleRequest,
    Vehicle,
    VehicleListing,
} from '../openapi.d.ts'
import { useErrorHandling } from '../utils/error'
import { generateCommandId } from '../utils/commandId'

interface VehicleState {
    vehicles: Vehicle[]
    listings: VehicleListing[]
}

interface VehicleContextType extends VehicleState {
    fetchVehicles: (owner?: string) => Promise<void>
    fetchListings: () => Promise<void>
    createVehicle: (request: CreateVehicleRequest) => Promise<void>
    listVehicle: (contractId: string, price: string) => Promise<void>
}

interface VehicleProviderProps {
    children: React.ReactNode
}

const VehicleContext = createContext<VehicleContextType | undefined>(undefined)

export const VehicleProvider = ({ children }: VehicleProviderProps) => {
    const [vehicles, setVehicles] = useState<Vehicle[]>([])
    const [listings, setListings] = useState<VehicleListing[]>([])
    const toast = useToast()

    const fetchVehicles = useCallback(
        useErrorHandling(`Fetching Vehicles`)(async (owner?: string) => {
            const client: Client = await api.getClient()
            const response = await client.listVehicles(owner ? { owner } : null)
            setVehicles(response.data)
        }),
        [setVehicles]
    )

    const fetchListings = useCallback(
        useErrorHandling(`Fetching Listings`)(async () => {
            const client: Client = await api.getClient()
            const response = await client.listVehicleListings(null)
            setListings(response.data)
        }),
        [setListings]
    )

    const createVehicle = useCallback(
        useErrorHandling(`Adding Vehicle`)(async (request: CreateVehicleRequest) => {
            const client: Client = await api.getClient()
            // The commandId is generated once, here, outside any retry: it is what makes a
            // resubmission idempotent on the ledger rather than a second car.
            await client.createVehicle({ commandId: generateCommandId() }, request)
            await fetchVehicles()
            toast.displaySuccess(`Added ${request.make} ${request.model}`)
        }),
        [fetchVehicles, toast]
    )

    const listVehicle = useCallback(
        useErrorHandling(`Listing Vehicle`)(async (contractId: string, price: string) => {
            const client: Client = await api.getClient()
            await client.listVehicle({ contractId, commandId: generateCommandId() }, { price })
            // Both lists: the listing is new, and the vehicle's row now shows it is on offer.
            // `Vehicle_List` is nonconsuming, so the vehicle's own contract id is unchanged —
            // a second call here would add a second listing rather than replace the first.
            await Promise.all([fetchVehicles(), fetchListings()])
            toast.displaySuccess(`Listed at ${price}`)
        }),
        [fetchVehicles, fetchListings, toast]
    )

    return (
        <VehicleContext.Provider
            value={{
                vehicles,
                listings,
                fetchVehicles,
                fetchListings,
                createVehicle,
                listVehicle,
            }}
        >
            {children}
        </VehicleContext.Provider>
    )
}

export const useVehicleStore = () => {
    const context = useContext(VehicleContext)
    if (context === undefined) {
        throw new Error('useVehicleStore must be used within a VehicleProvider')
    }
    return context
}
