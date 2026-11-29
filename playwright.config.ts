import { defineConfig } from '@playwright/test';
import process from 'node:process';
import dotenv from 'dotenv';

dotenv.config({ override: true });

export default defineConfig({
  testDir: './e2e',
  timeout: 120_000,
  expect: { timeout: 15_000 },
  use: {
    baseURL: process.env.E2E_BASE_URL || 'http://localhost:3000',
    browserName: 'chromium',
    trace: 'retain-on-failure'
  },
  reporter: 'list'
});
