const path = require('path');

module.exports = {
  testEnvironment: 'node',
  roots: ['<rootDir>/test'],
  testMatch: ['**/*.test.ts'],
  transform: {
    '^.+\\.tsx?$': 'ts-jest',
  },
  reporters: [
    'default',
    [
      require.resolve('jest-junit'),
      {
        // PLAN-003/TASK-16: JUnit results of the unit tests, for check_cases.py (a unit case is named after its ID). Kept apart from
        // the acceptance results, which test-acceptance.sh clears.
        outputDirectory: path.join(__dirname, '../tests/acceptance/build/test-results/infra-unit'),
        outputName: 'TEST-infra-unit.xml',
        titleTemplate: '{title}',
        classNameTemplate: '{classname}',
        ancestorSeparator: ' › ',
      },
    ],
  ],
};
