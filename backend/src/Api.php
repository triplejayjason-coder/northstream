<?php
declare(strict_types=1);

/**
 * NorthStream — read-only public API v1 (plan §4.3, §9.2, §14).
 *
 * Endpoints:
 *   GET /api/v1/channels — channels with at least one approved+active stream
 *   GET /api/v1/sources  — sources that are enabled AND approved (Phase 3)
 *   GET /api/v1/version  — the app_versions row where is_current = 1
 *
 * Rules (plan §14):
 * - READ-ONLY. There are no write endpoints in v1, and none are added here.
 * - Auth: read-only token from config, as `Authorization: Bearer <token>`
 *   or `?token=`. Missing/wrong token → 401 JSON. The token is treated as
 *   PUBLIC KNOWLEDGE — it grants nothing beyond read-only public data.
 * - The admin path never accepts the app token, and this API never
 *   touches admin code paths (no Auth/Csrf/session use here).
 * - Rate limiting (per-IP token bucket) is the real protection;
 *   rate-limit hits are logged to the logs table.
 * - All SQL via PDO prepared statements.
 * - No data is faked: with no approved streams the channels endpoint
 *   honestly returns an empty array; with no published version the
 *   version endpoint honestly returns {"current": null, ...} with HTTP 200.
 */
final class Api
{
    public static function handle(string $path): void
    {
        $pdo = Db::pdo();

        // Rate limit first, before any auth or DB work beyond the connection.
        $ip = Auth::clientIp();
        if (!RateLimiter::allow($ip)) {
            try {
                Logger::log($pdo, 'warning', 'api.rate_limited', [
                    'ip' => $ip, 'path' => $path,
                ]);
            } catch (Throwable) {
                // Logging must never break the response.
            }
            self::json(429, ['error' => 'Rate limit exceeded. Try again shortly.']);
            return;
        }

        // Token auth (Bearer header or ?token=). Empty configured token = 401.
        $configured = Config::apiToken();
        $provided = self::providedToken();
        if ($configured === '' || $provided === null || !hash_equals($configured, $provided)) {
            self::json(401, ['error' => 'Unauthorized. A valid API token is required.']);
            return;
        }

        if ($path === '/api/v1/channels') {
            self::channels($pdo);
            return;
        }

        if ($path === '/api/v1/sources') {
            self::sources($pdo);
            return;
        }

        if ($path === '/api/v1/version') {
            self::version($pdo);
            return;
        }

        self::json(404, ['error' => 'Not found.']);
    }

    private static function providedToken(): ?string
    {
        $header = (string) ($_SERVER['HTTP_AUTHORIZATION'] ?? '');
        if (str_starts_with($header, 'Bearer ')) {
            $token = trim(substr($header, 7));
            return $token === '' ? null : $token;
        }
        $query = (string) ($_GET['token'] ?? '');
        return $query === '' ? null : $query;
    }

    /**
     * Channels joined to streams where approval_status='approved'
     * AND status='active'. Channels with no such stream are not listed.
     */
    private static function channels(PDO $pdo): void
    {
        $stmt = $pdo->prepare(
            'SELECT c.id, c.iptv_org_id, c.name, c.network, c.country,'
            . ' c.categories, c.languages, c.website,'
            . ' s.id AS stream_id, s.title AS stream_title, s.url AS stream_url,'
            . ' s.quality AS stream_quality, s.referrer AS stream_referrer,'
            . ' s.user_agent AS stream_user_agent,'
            . ' s.source_id AS stream_source_id, src.name AS stream_source_name'
            . ' FROM channels c'
            . ' JOIN streams s ON s.channel_id = c.id'
            . ' LEFT JOIN sources src ON src.id = s.source_id'
            . " WHERE s.approval_status = 'approved' AND s.status = 'active'"
            . " AND c.status = 'active'"
            . ' ORDER BY c.name ASC, s.id ASC'
        );
        $stmt->execute();

        $channels = [];
        foreach ($stmt->fetchAll() as $row) {
            $cid = (int) $row['id'];
            if (!isset($channels[$cid])) {
                $channels[$cid] = [
                    'id'          => $cid,
                    'iptv_org_id' => $row['iptv_org_id'],
                    'name'        => $row['name'],
                    'network'     => $row['network'],
                    'country'     => $row['country'],
                    'categories'  => self::decodeJson((string) ($row['categories'] ?? '')),
                    'languages'   => self::decodeJson((string) ($row['languages'] ?? '')),
                    'website'     => $row['website'],
                    'streams'     => [],
                ];
            }
            $channels[$cid]['streams'][] = [
                'id'         => (int) $row['stream_id'],
                'title'      => $row['stream_title'],
                'url'        => $row['stream_url'],
                'quality'    => $row['stream_quality'],
                'referrer'   => $row['stream_referrer'],
                'user_agent' => $row['stream_user_agent'],
                'source_id'  => $row['stream_source_id'] !== null ? (int) $row['stream_source_id'] : null,
                'source_name' => $row['stream_source_name'],
            ];
        }

        // Empty array when nothing is approved — honest, never faked.
        self::json(200, ['channels' => array_values($channels)]);
    }

    /**
     * Sources the app may show (Phase 3, fixed contract).
     * Only sources that are BOTH enabled AND approved. Approving a
     * source never approves its streams — those need their own
     * stream_approvals decision before the channels endpoint serves them.
     */
    private static function sources(PDO $pdo): void
    {
        $stmt = $pdo->prepare(
            'SELECT id, name, type, attribution FROM sources'
            . " WHERE enabled = 1 AND approval_status = 'approved'"
            . ' ORDER BY name ASC'
        );
        $stmt->execute();

        $sources = [];
        foreach ($stmt->fetchAll() as $row) {
            $sources[] = [
                'id'          => (int) $row['id'],
                'name'        => $row['name'],
                'type'        => $row['type'],
                'attribution' => $row['attribution'],
            ];
        }

        self::json(200, ['sources' => $sources]);
    }

    /** Version manifest (§9.2). One row where is_current = 1. */
    private static function version(PDO $pdo): void
    {
        $stmt = $pdo->prepare(
            'SELECT version_name, version_code, apk_url, sha256,'
            . ' signer_cert_sha256, changelog, min_version_code, released_at'
            . ' FROM app_versions WHERE is_current = 1'
            . ' ORDER BY version_code DESC LIMIT 1'
        );
        $stmt->execute();
        $row = $stmt->fetch();

        if ($row === false) {
            self::json(200, [
                'current' => null,
                'message' => 'No version published yet',
            ]);
            return;
        }

        self::json(200, [
            'version_name'       => $row['version_name'],
            'version_code'       => (int) $row['version_code'],
            'apk_url'            => $row['apk_url'],
            'sha256'             => $row['sha256'],
            'signer_cert_sha256' => $row['signer_cert_sha256'],
            'changelog'          => $row['changelog'],
            'min_version_code'   => (int) ($row['min_version_code'] ?? 0),
            'released_at'        => $row['released_at'],
        ]);
    }

    /** @return mixed decoded JSON, or null when the column is empty/invalid */
    private static function decodeJson(string $raw): mixed
    {
        if ($raw === '') {
            return null;
        }
        $decoded = json_decode($raw, true);
        return json_last_error() === JSON_ERROR_NONE ? $decoded : null;
    }

    /** @param array<string,mixed> $payload */
    private static function json(int $status, array $payload): void
    {
        http_response_code($status);
        header('Content-Type: application/json; charset=utf-8');
        echo json_encode($payload, JSON_UNESCAPED_SLASHES);
    }
}
