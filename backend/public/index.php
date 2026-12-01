<?php
declare(strict_types=1);

/**
 * NorthStream — front controller (subdomain docroot).
 *
 * Routes:
 *   /api/v1/channels  /api/v1/sources  /api/v1/version
 *   /api/v1/guide  /api/v1/guide.xml
 *                                       → read-only public API v1 (src/Api.php)
 *   /api/v1/licence/config  /api/v1/licence/validate
 *   /api/v1/sync/upload  /api/v1/sync/download
 *                                       → Premium licence + cloud sync
 *                                         (src/LicenceApi.php, v0.8.0).
 *                                         Authenticated by the licence
 *                                         key, NOT the app token — the
 *                                         one exception to the public
 *                                         API's token rule.
 *   /api/v1/square/webhook              → Square webhook
 *                                         (src/SquareWebhook.php, v0.8.0).
 *                                         Authenticated by Square's
 *                                         HMAC signature header.
 *   /admin/  /admin/login  /admin/settings  /admin/sources
 *   /admin/channels  /admin/duplicates  /admin/epg  /admin/logout
 *   (also /admin-d2d08cfcf80f/* — the non-obvious admin path the
 *    Phase 2 auth files redirect and post to; both prefixes route
 *    to the same admin pages)
 *                                       → admin pages in ../admin/ (repo
 *                                         layout) or /home/xdhb2564/
 *                                         northstream-admin/ (host layout);
 *                                         included, never served directly
 *   /                               → service status (JSON)
 *
 * HTTPS is forced here and in .htaccess. Nothing outside public/ is ever
 * served as a file: src/ and admin/ live outside the docroot and are only
 * reached through this controller. The public API never touches admin
 * code paths, and admin endpoints never accept the app token.
 *
 * Paths are resolved layout-agnostically (repo layout first, then the
 * host layout) — the same pattern the job scripts use for bootstrap.php.
 * This file works deployed as-is with no host-side patching: the Phase 2
 * deploy had hand-patched these paths on the host, and the Phase 3
 * re-copy overwrote the patch and broke the API (500 on every request).
 * That class of failure is now impossible by construction.
 */

// Bootstrap: repo layout first, then host layout.
$bootstrapCandidates = [
    __DIR__ . '/../src/bootstrap.php',
    '/home/xdhb2564/northstream-src/bootstrap.php',
    dirname(__DIR__) . '/src/bootstrap.php',
];
$bootstrapped = false;
foreach ($bootstrapCandidates as $candidate) {
    if (is_file($candidate)) {
        require_once $candidate;
        $bootstrapped = true;
        break;
    }
}
if (!$bootstrapped) {
    http_response_code(500);
    header('Content-Type: application/json; charset=utf-8');
    echo json_encode(['error' => 'Internal server error.'], JSON_UNESCAPED_SLASHES);
    exit;
}

// Force HTTPS (except on localhost dev). Behind LiteSpeed the forwarded
// proto header is also honoured.
$isHttps = (!empty($_SERVER['HTTPS']) && $_SERVER['HTTPS'] !== 'off')
    || (!empty($_SERVER['HTTP_X_FORWARDED_PROTO']) && $_SERVER['HTTP_X_FORWARDED_PROTO'] === 'https');
$host = (string) ($_SERVER['HTTP_HOST'] ?? '');
$isLocal = $host === 'localhost' || str_starts_with($host, '127.0.0.1') || str_starts_with($host, '[::1]');
if (!$isHttps && !$isLocal) {
    $url = 'https://' . $host . (string) ($_SERVER['REQUEST_URI'] ?? '/');
    header('Location: ' . $url, true, 301);
    exit;
}

try {
    $path = parse_url((string) ($_SERVER['REQUEST_URI'] ?? '/'), PHP_URL_PATH) ?: '/';
    $path = rtrim($path, '/');
    if ($path === '') {
        $path = '/';
    }

    // Public API v1 (read-only catalogue/guide).
    if (str_starts_with($path, '/api/v1/')) {
        // Premium licence + cloud sync (v0.8.0): authenticated by the
        // licence key, not the app token — routed before Api::handle
        // so the read-only token check never applies to them.
        if (str_starts_with($path, '/api/v1/licence/')
            || str_starts_with($path, '/api/v1/sync/')) {
            LicenceApi::handle($path);
            exit;
        }
        // Square webhook (v0.8.0): authenticated by Square's HMAC
        // signature header.
        if ($path === '/api/v1/square/webhook') {
            SquareWebhook::handle();
            exit;
        }
        Api::handle($path);
        exit;
    }

    // The admin also lives at its non-obvious path
    // /admin-d2d08cfcf80f/*: the host's Phase 2 auth files (Auth.php,
    // login.php, logout.php, settings.php) redirect and post there,
    // while the repo's admin files use plain /admin/*. Route both
    // prefixes to the same admin pages so sign-in works whichever
    // file generation is on the host. (Found 2026-11-30: the secret
    // login URL 404'd because no index.php version ever routed it —
    // the admin sign-in never worked, unnoticed because no admin
    // user exists yet.)
    $secretAdmin = '/admin-d2d08cfcf80f';
    if ($path === $secretAdmin || str_starts_with($path, $secretAdmin . '/')) {
        $path = '/admin' . substr($path, strlen($secretAdmin));
    }

    // Admin pages: repo layout (../admin) or host layout
    // (/home/xdhb2564/northstream-admin) — same layout-agnostic
    // pattern as the bootstrap above. Served from outside the web
    // root; included, never served directly.
    $adminDir = __DIR__ . '/../admin';
    if (!is_dir($adminDir)) {
        $adminDir = '/home/xdhb2564/northstream-admin';
    }
    $adminRoutes = [
        '/admin'            => 'index.php',
        '/admin/login'      => 'login.php',
        '/admin/logout'     => 'logout.php',
        '/admin/settings'   => 'settings.php',
        '/admin/sources'    => 'sources.php',
        '/admin/channels'   => 'channels.php',
        '/admin/duplicates' => 'duplicates.php',
        '/admin/epg'        => 'epg.php',
    ];
    if (isset($adminRoutes[$path])) {
        $file = $adminDir . '/' . $adminRoutes[$path];
        if (is_file($file)) {
            require $file;
            exit;
        }
    }
    if (str_starts_with($path, '/admin')) {
        http_response_code(404);
        header('Content-Type: text/html; charset=utf-8');
        echo '<h1>404 — page not found</h1>';
        exit;
    }

    // Root: minimal service status. No catalogue data is exposed here.
    if ($path === '/') {
        header('Content-Type: application/json; charset=utf-8');
        echo json_encode([
            'service' => 'NorthStream',
            'api'     => '/api/v1/',
        ], JSON_UNESCAPED_SLASHES);
        exit;
    }

    http_response_code(404);
    header('Content-Type: application/json; charset=utf-8');
    echo json_encode(['error' => 'Not found.'], JSON_UNESCAPED_SLASHES);
} catch (Throwable $e) {
    // Clean error: log the detail, show nothing sensitive to the visitor.
    error_log('NorthStream error: ' . $e->getMessage());
    http_response_code(500);
    header('Content-Type: application/json; charset=utf-8');
    echo json_encode(['error' => 'Internal server error.'], JSON_UNESCAPED_SLASHES);
}
