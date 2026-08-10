#!/bin/bash
# Copyright (c) 2026, Digital Asset (Switzerland) GmbH and/or its affiliates. All rights reserved.
# SPDX-License-Identifier: 0BSD

set -eo pipefail

source /app/utils.sh

export LEASING_COMPANY_PARTICIPANT_ADMIN_TOKEN=$(generate_jwt "$AUTH_LEASING_COMPANY_VALIDATOR_USER_NAME" "$AUTH_LEASING_COMPANY_AUDIENCE")
export LEASING_COMPANY_PARTY=$(get_user_party "$LEASING_COMPANY_PARTICIPANT_ADMIN_TOKEN" $AUTH_LEASING_COMPANY_VALIDATOR_USER_NAME "canton:5${PARTICIPANT_JSON_API_PORT_SUFFIX}")
export LEASING_COMPANY_WALLET_ADMIN_TOKEN=$(generate_jwt "$AUTH_LEASING_COMPANY_WALLET_ADMIN_USER_NAME" "$AUTH_LEASING_COMPANY_AUDIENCE")
export DSO_PARTY=$(get_dso_party_id "$LEASING_COMPANY_WALLET_ADMIN_TOKEN" "splice:5${VALIDATOR_ADMIN_API_PORT_SUFFIX}")

if [ "$DO_INIT" == "true" ] && [ ! -f /tmp/leasing-company-init-user-cleanup ]; then
  delete_user "$LEASING_COMPANY_PARTICIPANT_ADMIN_TOKEN" participant_admin "canton:5${PARTICIPANT_JSON_API_PORT_SUFFIX}"
  touch /tmp/leasing-company-init-user-cleanup
fi
