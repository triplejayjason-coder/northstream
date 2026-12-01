<?php
/**
 * NorthStream — example configuration (CANONICAL FORMAT).
 *
 * Copy this file to config.php and fill in the real values:
 *   - On the host: /home/xdhb2564/northstream-config/config.php
 *     (outside the web root, 0600 — already exists; verify its keys match
 *     the canonical keys below, see DEPLOY.md step b).
 *   - Dev only: backend/config.php next to this file (never committed —
 *     *config.php is in .gitignore).
 *
 * NO REAL CREDENTIALS IN THIS FILE. Never commit a filled-in config.php.
 *
 * Canonical keys (what src/Config.php expects):
 *   db_host   — database host, e.g. 'localhost'
 *   db_name   — database name, e.g. 'xdhb2564_northstream'
 *   db_user   — database username, e.g. 'xdhb2564_northstream'
 *   db_pass   — database password (from the host config file only)
 *   api_token — read-only token for the public API v1.
 *               Per plan §14 this token is treated as PUBLIC KNOWLEDGE:
 *               it is embedded in the APK and grants read-only access to
 *               already-public data only. Rate limiting is the real
 *               protection. The token must still be set before the app
 *               can call the API — until then the API returns 401.
 *   square_webhook_secret — Square webhook signature key (v0.8.0
 *               Premium). Set at deploy time from the Square dashboard;
 *               empty = the webhook refuses every delivery. Never put
 *               the real key in this file.
 *   square_checkout_url — Square checkout / payment-link URL for the
 *               Premium plans (v0.8.0). Empty = the app shows
 *               "checkout link not set up yet".
 */

return [
    'db_host'   => 'localhost',
    'db_name'   => 'xdhb2564_northstream',
    'db_user'   => 'xdhb2564_northstream',
    'db_pass'   => '',
    'api_token' => '',
    'square_webhook_secret' => '',
    'square_checkout_url' => '',
];
