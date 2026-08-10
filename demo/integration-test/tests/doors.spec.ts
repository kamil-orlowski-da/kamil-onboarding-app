// Copyright (c) 2026, Digital Asset (Switzerland) GmbH and/or its affiliates. All rights reserved.
// SPDX-License-Identifier: 0BSD

// The address is the identity.
//
// This is what replaced the login tests. There is no session to establish, so what is worth
// asserting is the property that took its place: each door is one organisation and cannot be
// talked into being another. The interesting cases are the negative ones — the two below that
// pair a hostname with somebody else's port, which under the old aliasing config served the
// app happily and let a username decide who you were.

import { test, expect } from '@playwright/test';
import { DOORS, url } from './global';

for (const door of DOORS) {
    test(`${door.name} door identifies itself`, async ({ page }) => {
        await page.goto(url(door));
        await expect(page.locator('#organisation-name')).toHaveText(door.name);
    });

    test(`${door.name} door acts as ${door.name} on the API`, async ({ request }) => {
        const response = await request.get(url(door, '/api/actors/current'));
        expect(response.status()).toBe(200);
        expect(await response.json()).toMatchObject({ role: door.role, name: door.name });
    });

    test(`${door.name} is marked on its own Parties screen`, async ({ page }) => {
        await page.goto(url(door, '/parties'));
        await expect(page.getByRole('row').filter({ hasText: door.name })).toContainText('— you');
    });
}

// Every hostname paired with a port that is not its own. The map in frontend.conf lists three
// pairings and defaults to nothing, so these get 421 before a byte of the app is served.
const mismatched = DOORS.flatMap((door) =>
    DOORS.filter((other) => other !== door).map((other) => ({ host: door.host, port: other.port })),
);

for (const { host, port } of mismatched) {
    test(`${host}:${port} is refused`, async ({ request }) => {
        const response = await request.get(`http://${host}:${port}/`, { maxRedirects: 0 });
        expect(response.status()).toBe(421);
    });
}

test('bare localhost:3000 redirects to the car dealer', async ({ request }) => {
    const response = await request.get('http://localhost:3000/', { maxRedirects: 0 });
    expect(response.status()).toBe(301);
    expect(response.headers()['location']).toBe('http://car-dealer.localhost:3000/');
});
