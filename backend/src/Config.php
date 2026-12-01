<?php
declare(strict_types=1);

/**
 * NorthStream — configuration loader.
 *
 * Load order:
 *   1. Host config: /home/xdhb2564/northstream-config/config.php
 *      (absolute host path, outside the web root, 0600). Preferred.
 *   2. Local config: backend/config.php next to this file's parent
 *      (dev only — never committed; *config.php is in .gitignore).
 *   3. Neither exists: a clean RuntimeException (no stack trace or
 *      credential detail is ever shown to a visitor).
 *
 * Key tolerance: the exact keys in the host config file are unknown from
 * this repo (it was written on the host before this skeleton), so the
 * loader accepts plausible aliases for the same values and normalises
 * them to the canonical keys documented in config.example.php:
 *   db_host   <- db_host | host
 *   db_name   <- db_name | database | db
 *   db_user   <- db_user | username | user
 *   db_pass   <- db_pass | password | pass
 *   api_token <- api_token | token
 *   square_webhook_secret <- square_webhook_secret |
 *     square_webhook_signature_key | square_signature_key
 *     (v0.8.0 Premium: Square webhook signature key — set at deploy
 *     time in the Square dashboard; empty = webhook refused.)
 *   square_checkout_url <- square_checkout_url | square_checkout
 *     (v0.8.0 Premium: Square checkout/payment-link URL for the
 *     Premium plans; empty = the app shows "checkout not set up yet".)
 * DEPLOY-TIME VERIFICATION (DEPLOY.md step b): confirm which keys the
 * host file actually uses. If it uses a key not listed above, adjust
 * this loader or the host file at deploy time.
 */
final class Config
{
    private const HOST_CONFIG = '/home/xdhb2564/northstream-config/config.php';

    /** @var array<string,string>|null */
    private static ?array $data = null;

    /** @var string|null 'host' | 'local' | null */
    private static ?string $source = null;

    /** @return array<string,string> */
    public static function all(): array
    {
        if (self::$data !== null) {
            return self::$data;
        }

        $path = null;
        if (is_file(self::HOST_CONFIG)) {
            $path = self::HOST_CONFIG;
            self::$source = 'host';
        } else {
            $local = dirname(__DIR__) . '/config.php';
            if (is_file($local)) {
                $path = $local;
                self::$source = 'local';
            }
        }

        if ($path === null) {
            throw new RuntimeException(
                'NorthStream configuration not found. Expected '
                . self::HOST_CONFIG . ' or a local config.php — see DEPLOY.md.'
            );
        }

        $raw = require $path;
        if (!is_array($raw)) {
            throw new RuntimeException('NorthStream configuration file did not return an array: ' . $path);
        }

        self::$data = self::normalise($raw);
        return self::$data;
    }

    /** Where the config was loaded from: 'host', 'local', or null if not loaded. */
    public static function source(): ?string
    {
        return self::$source;
    }

    public static function get(string $key, string $default = ''): string
    {
        $all = self::all();
        return $all[$key] ?? $default;
    }

    /** @return array{host:string,name:string,user:string,pass:string} */
    public static function db(): array
    {
        return [
            'host' => self::get('db_host', 'localhost'),
            'name' => self::get('db_name', ''),
            'user' => self::get('db_user', ''),
            'pass' => self::get('db_pass', ''),
        ];
    }

    /** The read-only public API token ('' = not set; API then returns 401). */
    public static function apiToken(): string
    {
        return self::get('api_token', '');
    }

    /**
     * Square webhook signature key ('' = not set; the webhook then
     * refuses every delivery with 500). Set at deploy time from the
     * Square dashboard — never in the repo.
     */
    public static function squareWebhookSecret(): string
    {
        return self::get('square_webhook_secret', '');
    }

    /**
     * Square checkout / payment-link URL for Premium ('' = not set up
     * yet; the app shows "checkout link not set up yet"). Set at
     * deploy time once the Square products exist.
     */
    public static function squareCheckoutUrl(): string
    {
        return self::get('square_checkout_url', '');
    }

    /** @param array<string,mixed> $raw @return array<string,string> */
    private static function normalise(array $raw): array
    {
        $aliases = [
            'db_host'   => ['db_host', 'host'],
            'db_name'   => ['db_name', 'database', 'db'],
            'db_user'   => ['db_user', 'username', 'user'],
            'db_pass'   => ['db_pass', 'password', 'pass'],
            'api_token' => ['api_token', 'token'],
            'square_webhook_secret' => [
                'square_webhook_secret',
                'square_webhook_signature_key',
                'square_signature_key',
            ],
            'square_checkout_url' => [
                'square_checkout_url',
                'square_checkout',
            ],
        ];

        $out = [];
        foreach ($aliases as $canonical => $keys) {
            foreach ($keys as $k) {
                if (isset($raw[$k]) && $raw[$k] !== '') {
                    $out[$canonical] = (string) $raw[$k];
                    break;
                }
            }
            if (!isset($out[$canonical])) {
                $out[$canonical] = '';
            }
        }
        return $out;
    }
}
