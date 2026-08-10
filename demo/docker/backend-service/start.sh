#!/bin/bash
# Copyright (c) 2026, Digital Asset (Switzerland) GmbH and/or its affiliates. All rights reserved.
# SPDX-License-Identifier: 0BSD

set -eou pipefail

# source all scripts from /onboarding/backend-service/on so that env variables exported by them are available in the main process
for script in /onboarding/backend-service/on/*.sh; do
# shellcheck disable=SC1090
  [ -f "$script" ] && source "$script"
done

# TEST_MODE used to switch on a `test` Spring profile here, which resolved a party from the
# JWT's party_id claim instead of from the tenant registration. Both the claim and the
# registration are gone: a party comes from the door now, and there is nothing left for the
# profile to override. TEST_MODE still gates the Playwright fixtures, but the backend runs the
# same way either way.

tar -xf /backend.tar -C /opt
/opt/backend/bin/backend
