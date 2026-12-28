/** DES-001 §2 and SPEC-001/NFR-3: every stateful resource lives in eu-central-1. */
export const REGION = 'eu-central-1';

/** DES-001 §10: separate dev and prod stacks (D-9). */
export const ENVIRONMENTS = ['dev', 'prod'] as const;
export type EnvironmentName = (typeof ENVIRONMENTS)[number];

/**
 * This repository on GitHub (DES-001 D-12), whose jobs in the GitHub environment `dev` may assume the test role (§9).
 * The numeric ids are public and never change, even when the repository or its owner is renamed.
 */
export const GITHUB_REPOSITORY = {
  owner: 'tbgardner',
  ownerId: '107433798',
  name: 'fitness-tracker',
  id: '1475268116',
} as const;

/** ARCH-003 D-2: CloudFront certificates must be in us-east-1. Only the edge stacks (no user data) live here (exception to CON/P-8). */
export const EDGE_REGION = 'us-east-1';

/**
 * The public hosted zone of `fiare.app`, created by the domain registration (ARCH-003 D-1, runbook of PLAN-003/TASK-6).
 * The CDK app refers to it and never creates or deletes it. The id is not a secret.
 */
export const HOSTED_ZONE_ID = 'Z0201235390AF9R4VVTL5';

/** ARCH-003 §3.1: the only place in the infrastructure with host names (CP-003/BR-1). */
export const DOMAIN = 'fiare.app';

export interface AddressSettings {
  /** Host of the web app (and the CloudFront certificate's main name). */
  readonly webHost: string;
  /** Hosts that only redirect to the web host (prod: `www`). */
  readonly redirectHosts: readonly string[];
  readonly apiHost: string;
  /** ARCH-004 D-2: host of the Cognito custom domain, the sign-in address (and its certificate's main name). */
  readonly authHost: string;
  /** Prod only. */
  readonly contactAddress?: string;
  /** Prod only. */
  readonly sender?: string;
}

export const ADDRESSES: Record<EnvironmentName, AddressSettings> = {
  dev: { webHost: `dev.${DOMAIN}`, redirectHosts: [], apiHost: `api.dev.${DOMAIN}`, authHost: `auth.dev.${DOMAIN}` },
  prod: {
    webHost: DOMAIN,
    redirectHosts: [`www.${DOMAIN}`],
    apiHost: `api.${DOMAIN}`,
    authHost: `auth.${DOMAIN}`,
    contactAddress: `contact@${DOMAIN}`,
    sender: `Fiare <no-reply@${DOMAIN}>`,
  },
};

/**
 * ARCH-004 D-7: where the browser sheet returns to after a provider sign-in. Android and iOS share one callback; the web
 * returns to its own root address. Passed to the app builds as build configuration (ARCH-004 §3.1), never as a secret.
 */
export const MOBILE_REDIRECT_ADDRESS = 'fiare://auth/callback';

/**
 * ARCH-007 §3.1, D-1, D-7: the address of the web app, with a slash at the end: `/app/` on the web host. `WebAppUrl` keeps its
 * meaning (the address without a path: privacy links and the API's allowed origin).
 */
export function webAppAddress(environment: EnvironmentName): string {
  return `https://${ADDRESSES[environment].webHost}/app/`;
}

/** ARCH-007 D-6: where the web client returns after a provider sign-in, the web app's address. */
export function webRedirectAddress(environment: EnvironmentName): string {
  return webAppAddress(environment);
}
