import { defineConfig} from '@playwright/test';
import * as dotenv from 'dotenv';
import {existsSync} from 'fs';
import * as path from 'path';

// Loaded if the stack was started in TEST_MODE, and not required. The suite used to refuse
// to start without it because it held the Keycloak credentials every test logged in with;
// what is left in it is party ids, and the door tests do not need one. A running stack is
// the only prerequisite now.
const envPath = path.resolve(__dirname, '.generated.env');
if (existsSync(envPath)) {
  dotenv.config({path: envPath});
}


/**
 * See https://playwright.dev/docs/test-configuration.
 */
export default defineConfig({
  testDir: './tests',
  /* Timeouts */
  timeout: 60_000,
  expect: {
    timeout: 20_000,
  },

  /* Run tests in files in parallel */
  fullyParallel: true,
  /* Fail the build on CI if you accidentally left test.only in the source code. */
  forbidOnly: !!process.env.CI,
  /* Retry on CI only */
  retries: process.env.CI ? 2 : 0,
  /* Reporter to use. See https://playwright.dev/docs/test-reporters */
  reporter: [
    ['list'],
    ['html', {open: 'never'}],
    ['junit', { outputFile: 'results.xml' }]
  ],
  /* Shared settings for all the projects below. See https://playwright.dev/docs/api/class-testoptions. */
  use: {
    browserName: 'chromium',
    actionTimeout: 20_000,
    // default timeout for navigation/waitForNavigation
    navigationTimeout: 30_000,

    /* Collect trace when retrying the failed test. See https://playwright.dev/docs/trace-viewer */
    trace: 'retain-on-failure',
  },

  // One project, no dependencies and no stored state. There is nothing to log in as, so
  // there is no setup project whose storageState everything else waits on.
  projects: [
    {
      name: 'doors',
      testMatch: '**/doors.spec.ts',
    },
  ],
});
