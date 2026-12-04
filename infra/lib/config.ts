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
