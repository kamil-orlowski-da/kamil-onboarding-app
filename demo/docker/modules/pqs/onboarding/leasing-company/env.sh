#!/bin/bash
# Copyright (c) 2026, Digital Asset (Switzerland) GmbH and/or its affiliates. All rights reserved.
# SPDX-License-Identifier: 0BSD

set -eo pipefail

source /app/utils.sh

if [ "$AUTH_MODE" == "oauth2" ]; then
  # create user for pqs for leasing-company
  create_user "$LEASING_COMPANY_PARTICIPANT_ADMIN_TOKEN" $AUTH_LEASING_COMPANY_PQS_USER_ID $AUTH_LEASING_COMPANY_PQS_USER_NAME "" "canton:5${PARTICIPANT_JSON_API_PORT_SUFFIX}"
  grant_rights "$LEASING_COMPANY_PARTICIPANT_ADMIN_TOKEN" $AUTH_LEASING_COMPANY_PQS_USER_ID $LEASING_COMPANY_PARTY "ReadAs" "canton:5${PARTICIPANT_JSON_API_PORT_SUFFIX}"

else
  create_user "$LEASING_COMPANY_PARTICIPANT_ADMIN_TOKEN" $AUTH_LEASING_COMPANY_PQS_USER_NAME $AUTH_LEASING_COMPANY_PQS_USER_NAME "" "canton:5${PARTICIPANT_JSON_API_PORT_SUFFIX}"
  grant_rights "$LEASING_COMPANY_PARTICIPANT_ADMIN_TOKEN" $AUTH_LEASING_COMPANY_PQS_USER_NAME $LEASING_COMPANY_PARTY "ReadAs" "canton:5${PARTICIPANT_JSON_API_PORT_SUFFIX}"

  # we need share token
  LEASING_COMPANY_PQS_USER_TOKEN=$(generate_jwt "$AUTH_LEASING_COMPANY_PQS_USER_NAME" "$AUTH_LEASING_COMPANY_AUDIENCE")
  share_file "leasing-company-pqs.conf" <<EOF
  pipeline.oauth.accessToken="${LEASING_COMPANY_PQS_USER_TOKEN}"
EOF
fi
