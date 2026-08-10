// Who is in the leasing deal, and which one of them this application is.
//
// Both come from the same list, so they live in one store. `actors` is the cast — the three
// organisations the backend was configured with, the same answer on every door. `self` is
// which of them you have opened: the backend reads it off the hostname the request arrived
// on, so car-dealer.localhost is the car dealer and there is nothing to pick.
//
// This is what used to be a session. There is no login, no logout and no user: `self` cannot
// change while the app is running, and reaching a different organisation means opening a
// different address. The one failure worth handling is `self` coming back empty, which means
// the app was served from somewhere that is not one of the three doors.
//
// Read-only, and fetched rather than hardcoded: which organisations are up is the backend's
// answer to give.

import React, { createContext, useContext, useState, useCallback } from 'react'
import api from '../api.ts'
import type { Actor, Client } from '../openapi.d.ts'
import { useErrorHandling } from '../utils/error'

interface PartyState {
    actors: Actor[]
    self: Actor | null
}

interface PartyContextType extends PartyState {
    fetchActors: () => Promise<void>
    fetchSelf: () => Promise<void>
}

interface PartyProviderProps {
    children: React.ReactNode
}

const PartyContext = createContext<PartyContextType | undefined>(undefined)

export const PartyProvider = ({ children }: PartyProviderProps) => {
    const [actors, setActors] = useState<Actor[]>([])
    const [self, setSelf] = useState<Actor | null>(null)

    const fetchActors = useCallback(
        useErrorHandling(`Fetching Parties`)(async () => {
            const client: Client = await api.getClient()
            const response = await client.listActors()
            setActors(response.data)
        }),
        [setActors]
    )

    const fetchSelf = useCallback(
        useErrorHandling(`Identifying this organisation`)(async () => {
            const client: Client = await api.getClient()
            const response = await client.getCurrentActor()
            setSelf(response.data)
        }),
        [setSelf]
    )

    return (
        <PartyContext.Provider value={{ actors, self, fetchActors, fetchSelf }}>
            {children}
        </PartyContext.Provider>
    )
}

export const usePartyStore = () => {
    const context = useContext(PartyContext)
    if (context === undefined) {
        throw new Error('usePartyStore must be used within a PartyProvider')
    }
    return context
}
