#!/bin/bash
# Copyright (c) 2026, Digital Asset (Switzerland) GmbH and/or its affiliates. All rights reserved.
# SPDX-License-Identifier: 0BSD

# This script is executed by the `splice-onboarding` container. It leverages provided functions from `/app/utils`
# and the resolved environment to onboard a backend service user to a participant (handling user creation and rights assignment),
# and propagating the necessary environment variables to the backend service via the `backend-service.sh` script stored in the shared `onboarding` volume.
# The backend service container sources this shared script during its initialization phase, prior to launching the main process.
# Note: This onboarding script is intended for local development environment only and is not meant for production use.

# One backend user per organisation, each created on that organisation's own participant with
# that participant's own admin token. The single backend process then holds one connection per
# party, and a request can only reach a party's contracts through the participant that hosts it.
# Granting all three on one participant would not work even if we wanted it to: a party lives on
# exactly one node, and the other two nodes have never heard of it.
#
# The `*_PARTICIPANT_ADMIN_TOKEN` and `*_PARTY` variables come from the per-organisation auth
# scripts, which `health-check.sh` sources before running anything in `/app/scripts/on`.
#
# `grant_rights` also understands `ParticipantAdmin`; do not use it. ReadAs+ActAs on one party is
# the whole authority a backend needs, and ParticipantAdmin would additionally let it allocate
# parties and upload DARs.

set -eo pipefail

source /app/utils.sh

# Accumulated across the three organisations and written once, because the backend sources one
# file and needs every party it can act as.
BACKEND_ENV=""

onboard() {
  local org=$1 prefix=$2 adminToken=$3 party=$4 userName=$5 userId=$6 audience=$7
  local participant="canton:${prefix}${PARTICIPANT_JSON_API_PORT_SUFFIX}"

  create_user  "$adminToken" "$userId" "$userName" "" "$participant"
  grant_rights "$adminToken" "$userId" "$party" "ReadAs ActAs" "$participant"

  BACKEND_ENV="${BACKEND_ENV}  export ${org}_PARTY=${party}
"
  # The credential the backend presents to this participant. Not application
  # authentication -- there is none -- and the only token in the system now.
  local token
  token=$(generate_jwt "$userName" "$audience")
  BACKEND_ENV="${BACKEND_ENV}  export ${org}_BACKEND_USER_TOKEN=${token}
"
}

if [ "$CAR_DEALER_PROFILE" == "on" ]; then
  onboard CAR_DEALER 3 "$CAR_DEALER_PARTICIPANT_ADMIN_TOKEN" "$CAR_DEALER_PARTY" \
    "$AUTH_CAR_DEALER_BACKEND_USER_NAME" \
    "${AUTH_CAR_DEALER_BACKEND_USER_ID:-$AUTH_CAR_DEALER_BACKEND_USER_NAME}" \
    "$AUTH_CAR_DEALER_AUDIENCE"
  BACKEND_ENV="${BACKEND_ENV}  export APP_BACKEND_USER_ID=${AUTH_CAR_DEALER_BACKEND_USER_ID:-$AUTH_CAR_DEALER_BACKEND_USER_NAME}
"
fi

# Each organisation is onboarded only if its stack is up. The backend drops any party whose
# id is blank, so a deployment running one or two of the three simply serves that many doors.
if [ "$CUSTOMER_PROFILE" == "on" ]; then
  onboard CUSTOMER 2 "$CUSTOMER_PARTICIPANT_ADMIN_TOKEN" "$CUSTOMER_PARTY" \
    "$AUTH_CUSTOMER_BACKEND_USER_NAME" "$AUTH_CUSTOMER_BACKEND_USER_NAME" \
    "$AUTH_CUSTOMER_AUDIENCE"
fi

if [ "$LEASING_COMPANY_PROFILE" == "on" ]; then
  onboard LEASING_COMPANY 5 "$LEASING_COMPANY_PARTICIPANT_ADMIN_TOKEN" "$LEASING_COMPANY_PARTY" \
    "$AUTH_LEASING_COMPANY_BACKEND_USER_NAME" "$AUTH_LEASING_COMPANY_BACKEND_USER_NAME" \
    "$AUTH_LEASING_COMPANY_AUDIENCE"
fi

share_file "backend-service/on/backend-service.sh" <<EOF
${BACKEND_ENV}
EOF
