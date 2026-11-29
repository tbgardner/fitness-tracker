/** DES-001 §2 and SPEC-001/NFR-3: every stateful resource lives in eu-central-1. */
export const REGION = 'eu-central-1';

/** DES-001 §10: separate dev and prod stacks (D-9). */
export const ENVIRONMENTS = ['dev', 'prod'] as const;
export type EnvironmentName = (typeof ENVIRONMENTS)[number];
