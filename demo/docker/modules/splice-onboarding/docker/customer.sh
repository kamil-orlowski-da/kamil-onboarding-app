#!/bin/bash
# Copyright (c) 2026, Digital Asset (Switzerland) GmbH and/or its affiliates. All rights reserved.
# SPDX-License-Identifier: 0BSD

set -eo pipefail

source /app/utils.sh

export CUSTOMER_PARTICIPANT_ADMIN_TOKEN=$(generate_jwt "$AUTH_CUSTOMER_VALIDATOR_USER_NAME" "$AUTH_CUSTOMER_AUDIENCE")
export CUSTOMER_PARTY=$(get_user_party "$CUSTOMER_PARTICIPANT_ADMIN_TOKEN" $AUTH_CUSTOMER_VALIDATOR_USER_NAME "canton:2${PARTICIPANT_JSON_API_PORT_SUFFIX}")
export CUSTOMER_WALLET_ADMIN_TOKEN=$(generate_jwt "$AUTH_CUSTOMER_WALLET_ADMIN_USER_NAME" "$AUTH_CUSTOMER_AUDIENCE")
export DSO_PARTY=$(get_dso_party_id "$CUSTOMER_WALLET_ADMIN_TOKEN" "splice:2${VALIDATOR_ADMIN_API_PORT_SUFFIX}")

if [ "$DO_INIT" == "true" ] && [ ! -f /tmp/customer-init-user-cleanup ]; then
  delete_user "$CUSTOMER_PARTICIPANT_ADMIN_TOKEN" participant_admin "canton:2${PARTICIPANT_JSON_API_PORT_SUFFIX}"
  touch /tmp/customer-init-user-cleanup
fi
