// Copyright (c) 2026, Digital Asset (Switzerland) GmbH and/or its affiliates. All rights reserved.
// SPDX-License-Identifier: 0BSD

// It used to bounce you to /login when there was no session. There is no session and no
// login: the address you opened already says which organisation you are, so there is
// nowhere to send you and nothing to wait for.

import React from 'react';
import { usePartyStore } from '../stores/partyStore';

const HomeView: React.FC = () => {
    const { self } = usePartyStore();

    return (
        <main>
            <h1>Home</h1>
            {self && (
                <p>
                    You are looking at this deal as <strong>{self.name}</strong>. Every screen
                    here reads that organisation's own participant, so what you can see is
                    decided by the ledger. To watch one of the others, open its address.
                </p>
            )}
        </main>
    );
};

export default HomeView;
