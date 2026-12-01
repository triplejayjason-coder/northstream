<?php
declare(strict_types=1);

/**
 * NorthStream — read-only public API v1 (plan §4.3, §9.2, §14).
 *
 * Endpoints:
 *   GET /api/v1/channels — channels with at least one approved+active stream
 *   GET /api/v1/sources  — sources that are enabled AND approved (Phase 3)
 *   GET /api/v1/version  — the app_versions row where is_current = 1
 *   GET /api/v1/guide    — EPG payload (Phase 5; frozen contract, see below)
 *   GET /api/v1/guide.xml — subset XMLTV export, gzipped (Phase 5)
 *
 * Rules (plan §14):
 * - READ-ONLY. There are no write endpoints in v1, and none are added here.
 *   (The v0.8.0 Premium write endpoints — licence validation, sync
 *   upload, Square webhook — live in LicenceApi.php / SquareWebhook.php
 *   and are routed separately in public/index.php; they are the
 *   documented exceptions, authenticated by licence key / Square
 *   signature instead of the app token.)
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

        if ($path === '/api/v1/guide') {
            self::guide($pdo);
            return;
        }

        if ($path === '/api/v1/guide.xml') {
            self::guideXml($pdo);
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
            . ' c.categories, c.languages, c.website, c.access_class,'
            . ' s.id AS stream_id, s.title AS stream_title, s.url AS stream_url,'
            . ' s.quality AS stream_quality, s.referrer AS stream_referrer,'
            . ' s.user_agent AS stream_user_agent,'
            . ' s.playback_method AS stream_playback_method,'
            . ' s.source_id AS stream_source_id, src.name AS stream_source_name'
            . ' FROM channels c'
            . ' JOIN streams s ON s.channel_id = c.id'
            . ' LEFT JOIN sources src ON src.id = s.source_id'
            . " WHERE s.approval_status = 'approved' AND s.status = 'active'"
            . " AND c.status = 'active'"
            . ' ORDER BY c.name ASC, s.id ASC'
        );
        $stmt->execute();

        // First in_use logo per channel (one query, first row wins).
        $logos = [];
        $logoStmt = $pdo->prepare(
            'SELECT channel_id, url FROM logos WHERE in_use = 1 AND channel_id IS NOT NULL ORDER BY id ASC'
        );
        $logoStmt->execute();
        foreach ($logoStmt->fetchAll() as $logoRow) {
            $lid = (int) $logoRow['channel_id'];
            if (!isset($logos[$lid])) {
                $logos[$lid] = (string) $logoRow['url'];
            }
        }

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
                    // Additive (migration 004, plan §6.4): access class
                    // ('free' for every existing row). Old app versions
                    // ignore unknown keys.
                    'access_class' => $row['access_class'],
                    // Additive (Phase 5): first in_use logo URL, or null.
                    // Old app versions ignore unknown keys.
                    'logo'        => $logos[$cid] ?? null,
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
                // Additive (migration 004, plan §6.4): playback method
                // ('hls-direct' / 'dash' / 'official-app' /
                // 'authenticated'; null = not stated). Old app versions
                // ignore unknown keys.
                'playback_method' => $row['stream_playback_method'],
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

    /**
     * GUIDE CONTRACT (Phase 5 — FROZEN; the app is built against this
     * shape, do not change it):
     *   GET /api/v1/guide?from=<unix>&to=<unix>&channel_ids=<csv>
     *   from/to are Unix seconds UTC; defaults from=now-2h, to=now+24h;
     *   the window is clamped to max 7 days; to must be > from else 400.
     *   channel_ids is an optional CSV of channel ids; absent = all
     *   channels with guide data in the window.
     *   200: {"generated_at": "<ISO-8601 UTC>", "from": <unix>,
     *         "to": <unix>, "truncated": bool,
     *         "channels": [{"channel_id": int, "name": string,
     *           "logo": string|null,
     *           "programmes": [{"title": string, "description": string|null,
     *             "start": <unix>, "stop": <unix>, "icon": string|null,
     *             "categories": [string]}]}]}
     *   Programmes ordered by start ASC, channels by name ASC, only
     *   programmes overlapping [from, to). Capped at 10,000 programmes
     *   total; truncated=true when capped. No guide data honestly
     *   returns {"channels": []}.
     */
    private static function guide(PDO $pdo): void
    {
        $now = time();
        $from = self::queryInt('from', $now - 2 * 3600);
        $to = self::queryInt('to', $now + 24 * 3600);
        if ($from === null || $to === null) {
            self::json(400, ['error' => 'from and to must be Unix timestamps (seconds).']);
            return;
        }
        if ($to <= $from) {
            self::json(400, ['error' => 'to must be after from.']);
            return;
        }
        // Clamp the window to max 7 days (clamp, not error).
        $maxWindow = 7 * 86400;
        if ($to - $from > $maxWindow) {
            $to = $from + $maxWindow;
        }

        $channelIds = self::queryChannelIds('channel_ids');
        $fromDt = gmdate('Y-m-d H:i:s', $from);
        $toDt = gmdate('Y-m-d H:i:s', $to);

        // One row per programme, channels by name ASC, programmes by
        // start ASC. LIMIT 10001 detects the 10,000-programme cap.
        $sql = 'SELECT c.id AS channel_id, c.name AS channel_name,'
            . ' p.title AS title, p.description AS description,'
            . ' p.start_at AS start_at, p.end_at AS end_at,'
            . ' p.icon_url AS icon_url, p.categories AS categories'
            . ' FROM programmes p JOIN channels c ON c.id = p.channel_id'
            . " WHERE p.start_at < ? AND p.end_at > ?";
        $params = [$toDt, $fromDt];
        if ($channelIds !== null) {
            $placeholders = implode(',', array_fill(0, count($channelIds), '?'));
            $sql .= ' AND p.channel_id IN (' . $placeholders . ')';
            $params = array_merge($params, $channelIds);
        }
        $sql .= ' ORDER BY c.name ASC, p.start_at ASC LIMIT 10001';
        $stmt = $pdo->prepare($sql);
        $stmt->execute($params);
        $rows = $stmt->fetchAll();

        $truncated = count($rows) > 10000;
        if ($truncated) {
            array_pop($rows);
        }

        // First in_use logo per channel in this result set.
        $logos = [];
        if ($rows !== []) {
            $ids = array_values(array_unique(array_map(
                static fn (array $r): int => (int) $r['channel_id'],
                $rows
            )));
            $placeholders = implode(',', array_fill(0, count($ids), '?'));
            $logoStmt = $pdo->prepare(
                'SELECT channel_id, url FROM logos WHERE in_use = 1 AND channel_id IN ('
                . $placeholders . ') ORDER BY id ASC'
            );
            $logoStmt->execute($ids);
            foreach ($logoStmt->fetchAll() as $logoRow) {
                $lid = (int) $logoRow['channel_id'];
                if (!isset($logos[$lid])) {
                    $logos[$lid] = (string) $logoRow['url'];
                }
            }
        }

        $channels = [];
        foreach ($rows as $row) {
            $cid = (int) $row['channel_id'];
            if (!isset($channels[$cid])) {
                $channels[$cid] = [
                    'channel_id' => $cid,
                    'name' => (string) $row['channel_name'],
                    'logo' => $logos[$cid] ?? null,
                    'programmes' => [],
                ];
            }
            $cats = self::decodeJson((string) ($row['categories'] ?? ''));
            $channels[$cid]['programmes'][] = [
                'title' => (string) $row['title'],
                'description' => $row['description'] !== null ? (string) $row['description'] : null,
                'start' => self::utcTimestamp((string) $row['start_at']),
                'stop' => self::utcTimestamp((string) $row['end_at']),
                'icon' => $row['icon_url'] !== null ? (string) $row['icon_url'] : null,
                'categories' => is_array($cats) ? array_values(array_map('strval', $cats)) : [],
            ];
        }

        self::json(200, [
            'generated_at' => gmdate('c', $now),
            'from' => $from,
            'to' => $to,
            'truncated' => $truncated,
            'channels' => array_values($channels),
        ]);
    }

    /**
     * GET /api/v1/guide.xml — streams the combined subset guide.xml.gz
     * written by the importer (Content-Type: application/gzip).
     * 404 JSON {"error": "Guide export not generated yet"} when the file
     * does not exist yet. Nothing is generated on a client request.
     */
    private static function guideXml(PDO $pdo): void
    {
        $dir = is_dir('/home/xdhb2564/northstream-cache/epg')
            ? '/home/xdhb2564/northstream-cache/epg'
            : rtrim(sys_get_temp_dir(), DIRECTORY_SEPARATOR) . '/northstream-epg';
        $file = $dir . '/guide.xml.gz';
        if (!is_file($file) || !is_readable($file)) {
            self::json(404, ['error' => 'Guide export not generated yet']);
            return;
        }
        $size = filesize($file);
        if ($size === false) {
            self::json(404, ['error' => 'Guide export not generated yet']);
            return;
        }
        $fh = fopen($file, 'rb');
        if ($fh === false) {
            self::json(500, ['error' => 'Internal server error.']);
            return;
        }
        http_response_code(200);
        header('Content-Type: application/gzip');
        header('Content-Disposition: attachment; filename="guide.xml.gz"');
        header('Content-Length: ' . $size);
        header('Cache-Control: no-cache');
        fpassthru($fh);
        fclose($fh);
    }

    /** @return int|null integer query param, or null when not a valid integer */
    private static function queryInt(string $key, int $default): ?int
    {
        $raw = $_GET[$key] ?? null;
        if ($raw === null || $raw === '') {
            return $default;
        }
        if (!preg_match('/^-?\d+$/', (string) $raw)) {
            return null;
        }
        return (int) $raw;
    }

    /**
     * DATETIME stored in UTC → Unix timestamp. The ' UTC' suffix makes
     * the parse independent of the host PHP default timezone (the
     * WHC server time is not UTC, so a bare strtotime() would shift
     * every programme by hours).
     */
    private static function utcTimestamp(string $datetime): int
    {
        $ts = strtotime($datetime . ' UTC');
        return $ts === false ? 0 : $ts;
    }

    /**
     * Parse ?channel_ids=1,2,3 into a list of ints.
     * @return int[]|null null when the param is absent (all channels);
     *   an empty array when present but with no valid ids (matches none).
     */
    private static function queryChannelIds(string $key): ?array
    {
        $raw = $_GET[$key] ?? null;
        if ($raw === null || trim((string) $raw) === '') {
            return null;
        }
        $ids = [];
        foreach (explode(',', (string) $raw) as $part) {
            $part = trim($part);
            if (preg_match('/^\d+$/', $part)) {
                $ids[] = (int) $part;
            }
        }
        return array_values(array_unique($ids));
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
