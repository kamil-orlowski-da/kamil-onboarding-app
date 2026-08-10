// Copyright (c) 2026, Digital Asset (Switzerland) GmbH and/or its affiliates. All rights reserved.
// SPDX-License-Identifier: 0BSD

// The three doors. Each organisation has one hostname on one port, and the pairing is the
// whole of identity in this application — see config/nginx/frontend.conf.

export const DOORS = [
    { role: 'CarDealer', name: 'Car Dealer', host: 'car-dealer.localhost', port: 3000 },
    { role: 'Customer', name: 'Customer', host: 'customer.localhost', port: 2000 },
    { role: 'LeasingCompany', name: 'Leasing Company', host: 'leasing-company.localhost', port: 5000 },
] as const;

export const url = (door: (typeof DOORS)[number], path = '/') =>
    `http://${door.host}:${door.port}${path}`;
