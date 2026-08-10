#!/bin/bash
# Copyright (c) 2026, Digital Asset (Switzerland) GmbH and/or its affiliates. All rights reserved.
# SPDX-License-Identifier: 0BSD

set -eo pipefail

source /app/utils.sh

# What the Playwright suite needs to know about a running stack. Short, now that there are no
# credentials in it: the party ids let a test recognise an organisation in a response, and the
# port suffixes locate a participant. Everything about who a request is comes from the
# hostname it uses, which the suite already knows.

if [ "$TEST_MODE" == "on" ]; then
write_to_file "/integration-test/.generated.env" <<EOF
CAR_DEALER_PARTY=${CAR_DEALER_PARTY}
CUSTOMER_PARTY=${CUSTOMER_PARTY}
LEASING_COMPANY_PARTY=${LEASING_COMPANY_PARTY}
DSO_PARTY=${DSO_PARTY}
PARTICIPANT_JSON_API_PORT_SUFFIX=${PARTICIPANT_JSON_API_PORT_SUFFIX}
VALIDATOR_ADMIN_API_PORT_SUFFIX=${VALIDATOR_ADMIN_API_PORT_SUFFIX}
EOF

else
  rm -f ./integration-test/.generated.env
fi
