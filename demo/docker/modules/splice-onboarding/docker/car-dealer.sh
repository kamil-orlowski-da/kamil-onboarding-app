#!/bin/bash
# Copyright (c) 2026, Digital Asset (Switzerland) GmbH and/or its affiliates. All rights reserved.
# SPDX-License-Identifier: 0BSD

set -eo pipefail

source /app/utils.sh

export CAR_DEALER_PARTICIPANT_ADMIN_TOKEN=$(generate_jwt "$AUTH_CAR_DEALER_VALIDATOR_USER_NAME" "$AUTH_CAR_DEALER_AUDIENCE")
export CAR_DEALER_PARTY=$(get_user_party "$CAR_DEALER_PARTICIPANT_ADMIN_TOKEN" $AUTH_CAR_DEALER_VALIDATOR_USER_NAME "canton:3${PARTICIPANT_JSON_API_PORT_SUFFIX}")

if [ "$DO_INIT" == "true" ] && [ ! -f /tmp/car-dealer-init-user-cleanup ]; then
  delete_user "$CAR_DEALER_PARTICIPANT_ADMIN_TOKEN" participant_admin "canton:3${PARTICIPANT_JSON_API_PORT_SUFFIX}"
  touch /tmp/car-dealer-init-user-cleanup

fi
