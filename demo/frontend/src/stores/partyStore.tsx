// Who is in the leasing deal: the three organisations the backend is configured with.
//
// Unauthenticated on the backend, so this store works before anyone has logged in — which it
// must, since a party-picker has to list who exists before you have picked one.
//
// Read-only. The list is deployment configuration and cannot change while the app is running,
// but it is still fetched rather than hardcoded: which organisations are up is the backend's
// answer to give, and in oauth2 mode only the car dealer is.

import React, { createContext, useContext, useState, useCallback } from 'react'
import api from '../api.ts'
import type { Actor, Client } from '../openapi.d.ts'
import { useErrorHandling } from '../utils/error'

interface PartyState {
    actors: Actor[]
}

interface PartyContextType extends PartyState {
    fetchActors: () => Promise<void>
}

interface PartyProviderProps {
    children: React.ReactNode
}

const PartyContext = createContext<PartyContextType | undefined>(undefined)

export const PartyProvider = ({ children }: PartyProviderProps) => {
    const [actors, setActors] = useState<Actor[]>([])

    const fetchActors = useCallback(
        useErrorHandling(`Fetching Parties`)(async () => {
            const client: Client = await api.getClient()
            const response = await client.listActors()
            setActors(response.data)
        }),
        [setActors]
    )

    return (
        <PartyContext.Provider value={{ actors, fetchActors }}>{children}</PartyContext.Provider>
    )
}

export const usePartyStore = () => {
    const context = useContext(PartyContext)
    if (context === undefined) {
        throw new Error('usePartyStore must be used within a PartyProvider')
    }
    return context
}
