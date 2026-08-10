#!/bin/bash
# Copyright (c) 2026, Digital Asset (Switzerland) GmbH and/or its affiliates. All rights reserved.
# SPDX-License-Identifier: 0BSD

set -eo pipefail

source /app/utils.sh

if [ "$AUTH_MODE" == "oauth2" ]; then
  # create user for pqs for car-dealer
  create_user "$CAR_DEALER_PARTICIPANT_ADMIN_TOKEN" $AUTH_CAR_DEALER_PQS_USER_ID $AUTH_CAR_DEALER_PQS_USER_NAME "" "canton:3${PARTICIPANT_JSON_API_PORT_SUFFIX}"
  grant_rights "$CAR_DEALER_PARTICIPANT_ADMIN_TOKEN" $AUTH_CAR_DEALER_PQS_USER_ID $CAR_DEALER_PARTY "ReadAs" "canton:3${PARTICIPANT_JSON_API_PORT_SUFFIX}"

else
  create_user "$CAR_DEALER_PARTICIPANT_ADMIN_TOKEN" $AUTH_CAR_DEALER_PQS_USER_NAME $AUTH_CAR_DEALER_PQS_USER_NAME "" "canton:3${PARTICIPANT_JSON_API_PORT_SUFFIX}"
  grant_rights "$CAR_DEALER_PARTICIPANT_ADMIN_TOKEN" $AUTH_CAR_DEALER_PQS_USER_NAME $CAR_DEALER_PARTY "ReadAs" "canton:3${PARTICIPANT_JSON_API_PORT_SUFFIX}"

  # we need share token
  CAR_DEALER_PQS_USER_TOKEN=$(generate_jwt "$AUTH_CAR_DEALER_PQS_USER_NAME" "$AUTH_CAR_DEALER_AUDIENCE")
  share_file "car-dealer-pqs.conf" <<EOF
  pipeline.oauth.accessToken="${CAR_DEALER_PQS_USER_TOKEN}"
EOF
fi

