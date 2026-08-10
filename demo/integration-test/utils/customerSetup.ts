import type {APIRequestContext} from 'playwright-core';
import TagProvider from '../fixtures/workflow';
import {Keycloak} from './keycloak';
import {createParty, createUser as createLedgerUser, grantRights} from './ledger';


export default class CustomerSetup {
  request: APIRequestContext;
  tagProvider: TagProvider;
  userName!: string;
  userId!: string;
  partyId!: string;

  private constructor(request: APIRequestContext, tagProvider: TagProvider) {
    this.request = request;
    this.tagProvider = tagProvider;
  }

  static async create(request: APIRequestContext, keycloak: Keycloak, tagProvider: TagProvider): Promise<CustomerSetup> {
    const instance = new CustomerSetup(request, tagProvider);
    const tag = tagProvider.base;

    console.log(`Creating user with tag: ${tag}`);
    const secret = process.env.AUTH_CUSTOMER_VALIDATOR_CLIENT_SECRET!
    const clientId = process.env.AUTH_CUSTOMER_VALIDATOR_CLIENT_ID!
    const partyIdHint = `${tag}-${process.env.CUSTOMER_PARTY_HINT || 'customer'}`;
    const participant = 'localhost:2' + process.env.PARTICIPANT_JSON_API_PORT_SUFFIX;

    // 0. Get admin token for the app user participant
    const adminToken = await keycloak.getAdminToken(secret, clientId)

    // 1. Create a new ledger party
    instance.partyId = await createParty(request, adminToken, partyIdHint, participant);

    // 2. Create a new keycloak user
    instance.userId = await keycloak.createUser(instance.partyId, tag);

    // 3. Create a new ledger user
    await createLedgerUser(request, adminToken, instance.userId, tag, instance.partyId, participant);

    // 4. Grant rights to the user
    await grantRights(request, adminToken, instance.userId, instance.partyId, "ReadAs ActAs", participant);

    instance.userName = `customer-${tag}`;
    return instance;
  }
}
