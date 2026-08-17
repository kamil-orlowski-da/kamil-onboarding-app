// Copyright (c) 2026, Digital Asset (Switzerland) GmbH and/or its affiliates. All rights reserved.
// SPDX-License-Identifier: 0BSD

import React from 'react';
import { Link } from 'react-router-dom';
import { usePartyStore } from '../stores/partyStore';

const Header: React.FC = () => {
    return (
        <header>
            <nav className="navbar navbar-expand-lg navbar-light bg-light">
                <div className="container-fluid">
                    <a className="navbar-brand" href="#">
                        Canton Network Quickstart
                    </a>
                    <div>
                        <button
                            className="navbar-toggler"
                            type="button"
                            data-bs-toggle="collapse"
                            data-bs-target="#navbarNav"
                            aria-controls="navbarNav"
                            aria-expanded="false"
                            aria-label="Toggle navigation"
                        >
                            <span className="navbar-toggler-icon"></span>
                        </button>
                    </div>
                    <div className="collapse navbar-collapse" id="navbarNav">
                        <ul className="navbar-nav me-auto mb-2 mb-lg-0">
                            <li className="nav-item">
                                <Link className="nav-link" to="/">Home</Link>
                            </li>
                            <li className="nav-item">
                                <Link className="nav-link" to="/vehicles">Vehicles</Link>
                            </li>
                            <li className="nav-item">
                                <Link className="nav-link" to="/parties">Parties</Link>
                            </li>
                        </ul>
                    </div>
                </div>
                <div>
                    <OrganisationName />
                </div>
            </nav>
        </header>
    );
};

// A nameplate, not a session. Which organisation this is was decided by the address in the
// address bar, so there is nothing here to sign out of and no other organisation to switch
// to — that is a different hostname. Displayed all the same, because one browser with three
// tabs open on three organisations is exactly how this demo is meant to be watched, and the
// tabs are otherwise identical.
const OrganisationName: React.FC = () => {
    const { self, fetchSelf } = usePartyStore();

    React.useEffect(() => {
        fetchSelf();
    }, [fetchSelf]);

    if (self === null) {
        return <div className="ms-auto">Loading...</div>;
    }

    // The name only. The role label next to it said the same word twice — "Car Dealer",
    // "Car dealer" — because a name and a role are the same thing when there is exactly one
    // organisation per role.
    return (
        <ul className="navbar-nav ms-auto">
            <li className="nav-item">
                <span className="nav-link fw-bold" id="organisation-name">
                    {self.name}
                </span>
            </li>
        </ul>
    );
};

export default Header;
