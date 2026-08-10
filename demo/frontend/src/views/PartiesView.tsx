// Who is in this deal: the car dealer, the leasing company and the customer.
//
// Read-only, and there is nothing here to create. Each of the three is a real Canton party on
// a participant of its own, allocated by that organisation's validator at deployment time, so
// the backend reads this list out of configuration rather than a registry. The screen that used
// to invent parties from a form is gone with the registry it wrote to.
//
// The same three rows on all three doors, with the one you are looking through marked. That
// mark is the whole of identity here: it is not who you logged in as, it is which address you
// opened, and it is why the other two screens show you what they show you.

import React, { useEffect } from 'react'
import { usePartyStore } from '../stores/partyStore'
import { ROLE_LABELS } from '../roles'

const PartiesView: React.FC = () => {
    const { actors, self, fetchActors } = usePartyStore()

    useEffect(() => {
        fetchActors()
    }, [fetchActors])

    return (
        <div>
            <h2>Vehicle Leasing Parties</h2>
            <p>
                A car dealer supplies the vehicle, a leasing company finances it, a customer
                leases it. Each is hosted on its own Canton participant, so what one of them can
                see is decided by the ledger rather than by this application.
            </p>

            {actors.length === 0 ? (
                <p>No parties configured — the stack is still starting, or every profile is off.</p>
            ) : (
                <table className="table nowrap">
                    <thead>
                        <tr>
                            <th>Name</th>
                            <th>Role</th>
                            <th>Party</th>
                        </tr>
                    </thead>
                    <tbody>
                        {actors.map((actor) => (
                            <tr key={actor.party}>
                                <td>
                                    {actor.name}
                                    {self?.party === actor.party && (
                                        <span className="fw-bold"> — you</span>
                                    )}
                                </td>
                                <td>{ROLE_LABELS[actor.role]}</td>
                                <td>
                                    <code>{actor.party}</code>
                                </td>
                            </tr>
                        ))}
                    </tbody>
                </table>
            )}
        </div>
    )
}

export default PartiesView
