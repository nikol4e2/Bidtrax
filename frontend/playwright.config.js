import { defineConfig } from '@playwright/test';

const baseURL = process.env.PLAYWRIGHT_BASE_URL || 'http://localhost:5173';

export default defineConfig({
    testDir: './e2e',
    timeout: 30_000,
    use: {
        baseURL,
        headless: true,
    },
    ...(process.env.PLAYWRIGHT_BASE_URL
        ? {}
        : {
            webServer: {
                command: 'npm run dev',
                url: 'http://localhost:5173',
                reuseExistingServer: !process.env.CI,
            },
        }),
});