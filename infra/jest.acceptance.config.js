// The infra level of the acceptance tests (TST-001 levels: infra; PLAN-001/TASK-12): CDK assertion tests that test tasks write
// under tests/acceptance/src/infra, run by this project's jest. Run it with `npm run test:acceptance` (test-acceptance.sh), which
// type-checks the suite first and writes JUnit results for check_cases.py, the gate on the results.
const path = require('path');

const repo = path.resolve(__dirname, '..');

module.exports = {
  rootDir: repo,
  roots: ['<rootDir>/tests/acceptance'],
  testMatch: ['<rootDir>/tests/acceptance/src/infra/**/*.test.ts'],
  testPathIgnorePatterns: ['/node_modules/', '/build/'],
  testEnvironment: 'node',
  // The suite lives outside this project, so its imports (aws-cdk-lib, constructs) resolve from here.
  modulePaths: ['<rootDir>/infra/node_modules'],
  transform: {
    '^.+\\.tsx?$': [require.resolve('ts-jest'), { tsconfig: path.join(__dirname, 'tsconfig.acceptance.json') }],
  },
  reporters: [
    'default',
    [
      require.resolve('jest-junit'),
      {
        outputDirectory: path.join(repo, 'tests/acceptance/build/test-results/infra'),
        outputName: 'TEST-infra.xml',
        // Test names are the case names (TC-3.3.1 ...), as check_cases.py reads them.
        titleTemplate: '{title}',
        classNameTemplate: '{classname}',
        ancestorSeparator: ' › ',
        reportTestSuiteErrors: true,
      },
    ],
  ],
};
