#!/bin/bash
# Copyright (c) 2026, Digital Asset (Switzerland) GmbH and/or its affiliates. All rights reserved.
# SPDX-License-Identifier: 0BSD

set -eo pipefail
trap 'touch /tmp/error' ERR
exec > /proc/1/fd/1 2>&1

if [ ! -f /tmp/all-done ]; then
  ONBOARDING_SCRIPTS_DIR="/app/scripts/on"
  ONBOARDING_TEMP_DIR="/tmp/onboarding-scripts/$(hostname)"

  if [ ! -d "$ONBOARDING_TEMP_DIR" ]; then
    mkdir -p "$ONBOARDING_TEMP_DIR"
  fi

  if [ -f /app/do-init ]; then
    echo "Initializing ..."
    export DO_INIT=true
  fi
  source /app/utils.sh

  if [ "$CAR_DEALER_PROFILE" == "on" ]; then
    source /app/car-dealer-auth.sh
    if [ "$DO_INIT" == "true" ] && [ ! -f /tmp/car-dealer-init-dars-uploaded ]; then
      upload_dars "$CAR_DEALER_PARTICIPANT_ADMIN_TOKEN" "canton:3${PARTICIPANT_JSON_API_PORT_SUFFIX}"
      touch /tmp/car-dealer-init-dars-uploaded
    fi
  fi

  if [ "$CUSTOMER_PROFILE" == "on" ]; then
    source /app/customer-auth.sh
    if [ "$DO_INIT" == "true" ] && [ ! -f /tmp/customer-init-dars-uploaded ]; then
      upload_dars "$CUSTOMER_PARTICIPANT_ADMIN_TOKEN" "canton:2${PARTICIPANT_JSON_API_PORT_SUFFIX}"
      touch /tmp/customer-init-dars-uploaded
    fi
  fi

  if [ "$LEASING_COMPANY_PROFILE" == "on" ]; then
    source /app/leasing-company-auth.sh
    if [ "$DO_INIT" == "true" ] && [ ! -f /tmp/leasing-company-init-dars-uploaded ]; then
      upload_dars "$LEASING_COMPANY_PARTICIPANT_ADMIN_TOKEN" "canton:5${PARTICIPANT_JSON_API_PORT_SUFFIX}"
      touch /tmp/leasing-company-init-dars-uploaded
    fi
  fi

  echo "Executing onboarding scripts..." >&2

  for script in $(ls "$ONBOARDING_SCRIPTS_DIR"); do
    script_name=$(basename "$script")
    done_file="$ONBOARDING_TEMP_DIR/${script_name}.done"

    if [ ! -f "$done_file" ]; then
      echo "executing $script_name" >&2
      chmod +x "$ONBOARDING_SCRIPTS_DIR/$script"
      "$ONBOARDING_SCRIPTS_DIR/$script"
      echo "$script_name done" >&2
      touch "$done_file"
    fi
  done
  touch /tmp/all-done
fi

