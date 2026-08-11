// Copyright (c) 2026, Digital Asset (Switzerland) GmbH and/or its affiliates. All rights reserved.
// SPDX-License-Identifier: 0BSD

import React from 'react';
import './App.css';
import { Routes, Route } from 'react-router-dom';
import { ToastProvider } from './stores/toastStore';
import HomeView from './views/HomeView';
import Header from './components/Header';
import ToastNotification from './components/ToastNotification';
import PartiesView from './views/PartiesView';
import { PartyProvider } from './stores/partyStore';
import VehiclesView from './views/VehiclesView';
import { VehicleProvider } from './stores/vehicleStore';

const App: React.FC = () => {
    // Nests left to right, so VehicleProvider goes last: inside ToastProvider, which
    // `useErrorHandling` needs, and inside PartyProvider, whose dealer list the vehicles
    // screen reads.
    const AppProviders = composeProviders(ToastProvider, PartyProvider, VehicleProvider);

    return (
        <AppProviders>
            <Header />
            <main className="container mt-4">
                <Routes>
                    <Route path="/" element={<HomeView />} />
                    <Route path="/parties" element={<PartiesView />} />
                    <Route path="/vehicles" element={<VehiclesView />} />
                </Routes>
            </main>
            <ToastNotification />
        </AppProviders>
    );
};

const composeProviders = (...providers: React.ComponentType<{ children: React.ReactNode }>[]) => {
    return providers.reduce(
        (AccumulatedProviders, CurrentProvider) => {
            return ({ children }: { children: React.ReactNode }) => (
                <AccumulatedProviders>
                    <CurrentProvider>
                        {children}
                    </CurrentProvider>
                </AccumulatedProviders>
            );
        },
        ({ children }: { children: React.ReactNode }) => <>{children}</>
    );
};

export default App;
