#!/bin/bash
# Copyright (c) 2026, Digital Asset (Switzerland) GmbH and/or its affiliates. All rights reserved.
# SPDX-License-Identifier: 0BSD

set -eo pipefail

source /app/utils.sh

if [ "$AUTH_MODE" == "oauth2" ]; then
  # create user for pqs for customer
  create_user "$CUSTOMER_PARTICIPANT_ADMIN_TOKEN" $AUTH_CUSTOMER_PQS_USER_ID $AUTH_CUSTOMER_PQS_USER_NAME "" "canton:2${PARTICIPANT_JSON_API_PORT_SUFFIX}"
  grant_rights "$CUSTOMER_PARTICIPANT_ADMIN_TOKEN" $AUTH_CUSTOMER_PQS_USER_ID $CUSTOMER_PARTY "ReadAs" "canton:2${PARTICIPANT_JSON_API_PORT_SUFFIX}"

else
  create_user "$CUSTOMER_PARTICIPANT_ADMIN_TOKEN" $AUTH_CUSTOMER_PQS_USER_NAME $AUTH_CUSTOMER_PQS_USER_NAME "" "canton:2${PARTICIPANT_JSON_API_PORT_SUFFIX}"
  grant_rights "$CUSTOMER_PARTICIPANT_ADMIN_TOKEN" $AUTH_CUSTOMER_PQS_USER_NAME $CUSTOMER_PARTY "ReadAs" "canton:2${PARTICIPANT_JSON_API_PORT_SUFFIX}"

  # we need share token
  CUSTOMER_PQS_USER_TOKEN=$(generate_jwt "$AUTH_CUSTOMER_PQS_USER_NAME" "$AUTH_CUSTOMER_AUDIENCE")
  share_file "customer-pqs.conf" <<EOF
  pipeline.oauth.accessToken="${CUSTOMER_PQS_USER_TOKEN}"
EOF
fi
