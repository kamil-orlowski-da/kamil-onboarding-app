# Vehicle Leasing

What this repository adds on top of [cn-quickstart][], and what it takes away. The
quickstart was imported verbatim first (see the commit that says so — `README.md` and
everything else at this level is upstream's), so everything described here reads as a diff
against it.

The story: a **car dealer** supplies a vehicle, a **leasing company** finances it and owns
it for the term, a **customer** leases it and may buy it out at the end. Each of the three
is a real Canton party on a participant of its own, so what one of them can see is decided
by the ledger rather than by this application. So far the parties exist and the vehicles do:
a dealer can put a car on the ledger and offer it for sale. The lease itself — the contract
between the three of them — is not modelled yet.

A separate file rather than a section in upstream's `README.md`, so bumping the quickstart
stays a merge instead of a reconciliation. What the quickstart gave us — login, tenant
registration, and the licensing demo, all of which "What was removed" below takes out — is
drawn as sequence diagrams in [QUICKSTART-FLOWS.md](QUICKSTART-FLOWS.md).

[cn-quickstart]: https://github.com/digital-asset/cn-quickstart

## What was added

| Where | What |
| --- | --- |
| `demo/docker/modules/localnet/` | A third organisation: the `leasing-company` participant, validator, wallet and ANS UIs on port prefix `5`. `app-provider` and `app-user` renamed to `car-dealer` and `customer` |
| `demo/common/openapi.yaml` | `Parties` tag: `GET /actors` and `GET /actors/current`; the `Role`/`Actor` schemas |
| `demo/backend/.../config/LeasingParties.java` | The three organisations and how to reach each: party, token, ledger port, PQS database |
| `demo/backend/.../ledger/LedgerApi.java` | One gRPC channel per participant, chosen by the acting party |
| `demo/backend/.../pqs/Pqs.java` | One PQS database per participant; every read names the party reading |
| `demo/backend/.../service/ActorsApiImpl.java` | Lists the three from config, and answers which one this door is |
| `demo/backend/.../identity/ActingParty.java` | Turns the `X-Leasing-Role` header nginx sets into the party a request acts as |
| `demo/config/nginx/frontend.conf` | Binds each organisation's hostname to one role, and refuses a hostname on somebody else's port |
| `demo/frontend/src/` | `views/PartiesView.tsx`, `stores/partyStore.tsx`, `roles.ts`, plus the route in `App.tsx` and the nav link in `Header.tsx` |
| `demo/daml/leasing/daml/Leasing/Vehicle.daml` | `Vehicle` (a car, signed by its owner) and `VehicleListing` (what it is on offer at, to whom), plus the nonconsuming `Vehicle_List` choice — which is where a car gets disclosed to a customer |
| `demo/common/openapi.yaml` | `Vehicles` tag: `GET`/`POST /vehicles`, `POST /vehicles/{contractId}:list`, `GET /vehicle-listings`; the `Vehicle`/`VehicleListing`/`Price` schemas |
| `demo/backend/.../service/VehiclesApiImpl.java` | The inventory and the listing write, with the ownership ladder. `VehicleListingsApiImpl` serves the showroom; `VehicleMapping` converts payloads |
| `demo/frontend/src/` | `views/VehiclesView.tsx`, `stores/vehicleStore.tsx` |

## What was removed

Upstream's licensing demo API is gone: the `/app-install-requests`, `/app-installs`,
`/licenses` and `/license-renewal-requests` paths, their four `*ApiImpl` classes, and the
views, stores and modals that drove them (`AppInstallsView`, `LicensesView`,
`appInstallStore`, `licenseStore`, the three `License*Modal`s, `types.ts`), plus
`workflow.spec.ts` and its page objects.

**Authentication is gone entirely**, and with it most of what was left. `spring-boot-starter-security`
and both OAuth2 starters are off the classpath; the whole `security/` package — both filter
chains, `AuthUtils`, the token and user providers, the two authority classes — is deleted,
along with `TenantPropertiesRepository`, `AdminApiImpl`, `UserApiImpl`, `FeatureFlagsImpl`,
`LoginLinksApiImpl`, the `/user`, `/login-links`, `/feature-flags` and
`/admin/tenant-registrations` paths, `LoginView`, `TenantRegistrationView`, `userStore`,
`tenantRegistrationStore`, `docker/modules/keycloak/` and every `AUTH_MODE` branch in the
Makefile, the compose files and the onboarding scripts. `docker/modules/devnet/` went too: it
was the OAuth2 deployment of an application that no longer has an OAuth2 mode.

What replaced it is one header. See "The address is the identity" below.

The party registry went with the split. `PartyRegistry`, the three `POST` registrations that
wrote to it, `PartyRequests`, and the `register-app-user-tenant` container that registered a
tenant at runtime are all gone: with one participant per organisation there is a fixed cast of
three, each with a party its own validator allocated, so who exists is configuration rather
than something to create. `GET /actors` now reads `LeasingParties`, and the **This is me**
checkbox has nothing left to do — the party a door acts as *is* one of the three.

The Daml model went too. Upstream's `daml/licensing/` and its tests are replaced by
`demo/daml/leasing/`, a package with no templates in it yet, and the
`make create-app-install-request` helper that seeded the demo is gone with them.

**The plumbing stays**, and that is the whole point of the split: `LedgerApi` (submit and
exercise), `Pqs` (read), `TokenStandardProxy`, `ChoiceContextUtils`, and `DamlRepository`
— which keeps its wiring and its row-extraction helpers, but no longer has a single query,
because there is nothing yet to query. So the path from an HTTP call to a ledger
transaction is intact end to end; only the contracts travelling down it are missing.

Two consequences worth knowing. Upstream's `README.md` still documents the licensing
endpoints, since editing 28 KB of upstream prose would cost more at merge time than it
saves. And `Modal.tsx` and `DurationInput.tsx` are kept as domain-neutral components with
no current caller — a lease has a term, and confirmations need a modal.

One build detail that will look odd. `daml/build.gradle.kts` feeds the four splice
token-standard DARs to the codegen task on top of our own DAR. A DAR only carries the
dependencies its own code uses, and `Leasing.Vehicle` uses none of the token standard — so
without those lines the generated `AnyValue` and `RelTime` that `ChoiceContextUtils` and
`Utils` import would not exist and the backend would not compile. The lines become redundant
as soon as a leasing template does use the token standard, which the lease will when it
pays. `dpm build` says as much already: it warns that both packages' token-standard
data-dependencies are unused.

Everything else the earlier TypeScript version of this app had was dropped, because the
quickstart already answers it: its own config for `config.ts`, generated Spring interfaces
and `ResponseStatusException` for the hand-written router and error classes, Actuator for
`/health`, and its existing `utils/format.ts`, `utils/error.ts` and toast store for ours. Its
bearer-token `authenticator.ts` validated nothing; neither does anything here now, on purpose.

## Running it

From `demo/`:

```bash
make setup     # writes .env.local: party hint, observability, test mode
make start     # builds everything, then brings up LocalNet, PQS, the backend and nginx
make status    # what is up
make stop
```

Then <http://car-dealer.localhost:3000>, or `make start-vite-dev` for the frontend with hot
reload on port 5173. There is nothing to log in as, and every screen is reachable
immediately.

One door per organisation, and the door is who you are:

| Open | You are | Participant | Wallet |
| --- | --- | --- | --- |
| <http://car-dealer.localhost:3000> | the car dealer | `3901` | <http://wallet.localhost:3000> |
| <http://customer.localhost:2000> | the customer | `2901` | <http://wallet.localhost:2000> |
| <http://leasing-company.localhost:5000> | the leasing company | `5901` | <http://wallet.localhost:5000> |

The three doors lead to the same place — one frontend bundle, one backend on 8080 — and the
hostname is the only thing that picks who you are. Open two of them in one browser and you
really are two organisations at once; there is no session to log one out by logging the other
in, and no request either tab can send that makes it the other one.

The pairing is exact. `customer.localhost:3000` is the customer's name on the dealer's port
and gets a `421 Misdirected Request` rather than quietly serving the dealer's app, which is
what the old aliasing config did.

The walk-through: at the car dealer's door, add a car on the Vehicles screen. Open the
customer's door in a second tab and look at Vehicles — both tables are empty, and that is the
point. The car is a contract on the dealer's participant with the dealer as its only
stakeholder, so the customer's participant never received it and the customer's PQS has
nothing to return.

Now list it, back at the dealer's door, and reload the customer's tab. Inventory is still
empty; the Showroom is not. That is the whole demo in one step. `Vehicle_List` names the
customer as the listing's `viewer` and an observer on it, so that contract — and only that
contract — is sent to their participant. They can see a Volvo XC90 is on offer at 38500 and
still cannot read the `Vehicle` it points at.

Which is why the listing copies the car's fields onto itself rather than only holding a
`ContractId Vehicle`. An observer on the listing is no stakeholder on the vehicle, so a
contract id alone would disclose a car they could name and not fetch. The copy is the
disclosure. Its price is being true as of the moment of listing, and having no `holder` —
the choice does not copy one, so a showroom row genuinely does not know who has the car.

Backend only, without the browser. Nothing needs a credential, but everything except `/actors`
needs to know which organisation is asking, and going straight to port 8080 skips the nginx
that would have said. Send the header yourself:

```bash
curl localhost:8080/actors                                  # the cast, on any door
curl -H 'X-Leasing-Role: CAR_DEALER' localhost:8080/actors/current

D='X-Leasing-Role: CAR_DEALER'                              # PARTY is from /actors
curl -H "$D" -X POST "localhost:8080/vehicles?commandId=$(uuidgen)" \
  -H 'Content-Type: application/json' \
  -d '{"owner":"'"$PARTY"'","vin":"WBA1234567890ABCD","make":"Volvo",
       "model":"XC90","year":2020}' -i        # 201, no body — see below
curl -H "$D" "localhost:8080/vehicles?owner=$PARTY"

curl -H "$D" -X POST "localhost:8080/vehicles/$CID:list?commandId=$(uuidgen)" \
  -H 'Content-Type: application/json' \
  -d '{"price":"38500.00"}'                   # 201 *with* a body, unlike the create
curl -H "$D" localhost:8080/vehicle-listings

curl -H 'X-Leasing-Role: CUSTOMER' localhost:8080/vehicles          # []
curl -H 'X-Leasing-Role: CUSTOMER' localhost:8080/vehicle-listings  # the listing
```

No `viewer` in that list request body. The backend uses the party configured as the customer,
so a caller cannot name somebody else to disclose a car to; a deployment with more than one
customer is where that becomes a real field.

Sending it by hand like this is only possible because you reached the backend port directly.
Through nginx the header is set with `proxy_set_header`, which discards whatever the browser
sent under that name — a tab at the customer's door cannot claim to be the dealer.

Read the `price` that comes back: `38500` is right, `38500.0000000000` and `3.85E+4` are the
two ways of getting `Numeric 10` wrong.

## One backend, three participants

Each organisation gets a full LocalNet stack — participant node, Splice validator, wallet and
ANS UIs, its own databases, its own port prefix — because that is the unit cn-quickstart
models. A party is created by its own validator from a `validator-party-hint` and lives on
exactly one node, so this is what makes the three of them genuinely separate rather than three
labels over one ledger.

| Organisation | Port prefix | UI port | Was |
| --- | --- | --- | --- |
| `car-dealer` | `3` | 3000 | `app-provider` |
| `customer` | `2` | 2000 | `app-user` |
| `leasing-company` | `5` | 5000 | — |

The application tier stays single. One `backend-service` on 8080 opens one gRPC channel and
one PQS datasource per participant and picks between them by the acting party:
`LeasingParties` holds the three, `LedgerApi` keys its connections by party, and every `Pqs`
read takes the party reading. So the backend never chooses a party — the door does — and there
is no connection that could submit as somebody else even by mistake, because the credentials
for a party only exist on its own node.

That also means `POST /vehicles` no longer needs to check that the owner is the one party the
process can act as. `VehiclesApiImpl.requireSubmittableOwner` keeps the rungs that are real
authorization — 404 for a party this deployment does not know, 400 for a non-dealer owner, 403
for somebody else's inventory — and drops the fourth, which only ever described the old
single-party deployment.

**The LocalNet fork.** `demo/docker/modules/` came from cn-quickstart verbatim, and renaming
`app-provider` to `car-dealer` and `app-user` to `customer` touches nearly every file in it.
A future quickstart bump is therefore a reconciliation rather than a merge. That is the price
of names that match the domain, paid deliberately. One thing was left alone: the vendored
Splice test sources under `daml/external-test-sources/`, where `app-provider` is Splice's own
test party name and unrelated to our topology.

**All three always run.** There used to be an `AUTH_MODE` that gated the leasing company's
profile and two of the three PQS pipelines, because only the car dealer had a Keycloak realm.
With no authentication there is nothing to have a realm for, so the variable, the branches and
the module are gone and `make start` brings up the three of them. The backend still needs no
switch: a `leasing.parties` entry whose party id is blank is simply dropped, so a deployment
running one or two organisations serves that many doors.

## The address is the identity

There is no authentication in this application, and the demo is better for it. What a login
was actually doing here was picking one of three parties, and the three parties already have
three addresses. So the hostname does the picking: `config/nginx/frontend.conf` holds a `map`
from `host:port` to a role, sets `X-Leasing-Role` on the way to the backend, and `ActingParty`
looks that role up in `LeasingParties` to get the party every read and write then names.

Three properties fall out of that, and they are why this is not just "auth removed":

* **Nothing a client sends can change it.** `proxy_set_header` overwrites the header, so a
  browser at the customer's door cannot claim the dealer's role.
* **Mismatched pairings are refused, not aliased.** The map defaults to empty and the server
  block answers 421, so `customer.localhost:3000` is an error rather than the dealer's app
  under the customer's name — which is exactly what it used to be.
* **It is stateless.** No session, no cookie, no storage state in the Playwright suite, and
  three tabs are three organisations with nothing shared between them.

The cost is real and worth stating: this is not authorization, and nothing here would be
adequate on a deployment anyone could reach. It is a demo of a ledger's isolation, and the
ledger's isolation is not what got removed — a door still cannot read another organisation's
contracts, because that participant never received them.

## One thing that will look wrong

**A wrong owner is a 403, not a 500.** `VehiclesApiImpl` checks the owner before submitting,
because the alternative is an unmapped gRPC failure rendered as a 500 with a stack trace —
there is no gRPC-to-HTTP exception mapper in this backend, which is a gap worth filling. Same
for reading as a party the deployment has no connection for: `Pqs` and `LedgerApi` both fail
loudly with the list of parties they do know, rather than quietly answering from the wrong one.

## Adding the leasing workflow

The order that keeps everything type-checked, since the spec is the source of truth for
both sides:

1. Model the contracts in Daml. `Leasing/Vehicle.daml` is the worked example in the tree now
   — a template, an `ensure` clause, a nonconsuming choice that creates a second template,
   and an `observer` on that second one, which is the only reason anybody outside the
   dealer sees anything. Decide who a contract discloses to here; it is not a decision the
   backend can make later. A lease goes in its own module importing that one, since a
   module cycle is a
   compile error and `Lease` will need to fetch the vehicle it is for. Tests go in
   `demo/daml/leasing-tests/`, run by `make test-daml`.
2. Add the paths and schemas to `demo/common/openapi.yaml` — a collection path per
   aggregate plus `{id}:<verb>` for each state transition, which is the convention the
   licensing paths already follow.
3. Implement the generated interface in `demo/backend/.../service/`. Interfaces are
   named from the first path segment, so `/leases` gives you `LeasesApi`.
4. `npm run gen:openapi` in `demo/frontend`, then a store under `src/stores/` and a
   view under `src/views/`, wired into `App.tsx`.

Two conventions worth keeping whatever the domain grows into: ids stay opaque strings the
client never parses or builds, and anything monetary stays a string end to end — a
`Decimal` schema with pattern `^-?[0-9]+(\.[0-9]+)?$`, never `type: number` — so no money
goes through a binary float.

One thing to get right in step 4: **reads go stale.** State changes underneath you when
another party acts, and nothing pushes that to the browser. Re-read after every write
rather than patching local state from the response, and poll where it matters.
