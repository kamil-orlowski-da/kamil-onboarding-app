# Keycloak export
Keycloak imports configuration from `docker/oauth/data/*.json` files on startup. Those file were exported from Keycloak that had been configured in Keycloak Administration Console as described below using 
```sh
/opt/keycloak/bin/kc.sh export --dir=/tmp/export --realm CarDealer
/opt/keycloak/bin/kc.sh export --dir=/tmp/export --realm Customer
```

## Setup via Keycloak Administration Console
In http://keycloak.localhost:8082/admin/master/console/#/master admin/admin setup
- two realms
  - CarDealer
  - Customer

For each realm create a `client scope` >
  - Type: Default
  - Protocol: OpenID Connect

with a `mapper` by configuration `Audience` >
  - Included Custom Audience: https://canton.network.global

For each realm create clients:
  - CarDealer:
    - car-dealer-backend-oidc:
      - Client authentication: off
      - Authentication flow: Standard Flow
      - Valid redirect URIs: http://car-dealer.localhost:3000/*
      - Valid post logout redirect URIs: +
      - Web origins: * 
    - car-dealer-unsafe:
      - Client authentication: off
      - Authentication flow: Direct access grant  
    - car-dealer-validator:
      - Client authentication: on
      - Authentication flow: Service accounts roles
    - car-dealer-backend:
        - Client authentication: on
        - Authentication flow: Service accounts roles
    - car-dealer-pqs:
        - Client authentication: on
        - Authentication flow: Service accounts roles
  - Customer:
      - customer-wallet:
          - Client authentication: off
          - Authentication flow: Standard Flow
          - Valid redirect URIs: http://wallet.localhost:2000
          - Valid post logout redirect URIs: +
          - Web origins: *
      - car-dealer-backend-oidc:
          - Client authentication: off
          - Authentication flow: Standard Flow
          - Valid redirect URIs: http://car-dealer.localhost:3000/*
          - Valid post logout redirect URIs: +
          - Web origins: *
      - customer-unsafe:
          - Client authentication: off
          - Authentication flow: Direct access grant
      - customer-validator:
          - Client authentication: on
          - Authentication flow: Service accounts roles 

For each realm create users:    
  - car-dealer
  - customer

### NOTE: if you make changes to keycloak configuration don't forget to change also .env file in the root directory of the project

