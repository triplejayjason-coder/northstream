<?php
declare(strict_types=1);

/**
 * NorthStream — Premium licence + cloud sync API (v0.8.0, plan §6.4
 * follow-on; see PREMIUM-PLAN.md).
 *
 * Endpoints (all JSON; all rate-limited per IP like the public API):
 *   GET  /api/v1/licence/config
 *        → {"checkout_url": "<Square checkout URL or ''>"}
 *        Public, no auth. The app shows "checkout link not set up yet"
 *        while the URL is empty.
 *   POST /api/v1/licence/validate
 *        {"licence_key", "device_id", "device_label"?}
 *        → {"valid", "plan", "status", "devices_used", "device_limit",
 *           "expires_at", "devices": [...], "checkout_url", "reason"?}
 *        Authenticated by the licence key itself (the one exception to
 *        the public API's app-token rule). A first-seen device is
 *        registered here while a slot is free; a full licence refuses
 *        new devices honestly instead of silently dropping them.
 *   POST /api/v1/sync/upload
 *        {"licence_key", "device_id", "data_type", "updated_at", "payload"}
 *        → {"applied", "server_updated_at"}
 *        Last-write-wins: applied only when updated_at is NEWER than the
 *        stored row. A stale upload is refused with applied=false and
 *        the server timestamp, so the client downloads instead.
 *   POST /api/v1/sync/download
 *        {"licence_key", "device_id", "data_type"}
 *        → {"data_type", "updated_at", "payload"}
 *        updated_at/payload are null when the licence has never synced
 *        this type. POST (not GET) so the licence key never lands in a
 *        URL or a server log.
 *
 * Data types: 'favourites' (channel prefs: favourite/hidden/rename/
 * order), 'playlists' (playlist names, order, type, M3U URL only),
 * 'settings' (non-sensitive prefs snapshot), 'vod_positions'
 * (continue-watching positions). Reminders are NOT synced in v1.
 *
 * Hard rules (enforced here, not just documented):
 * - The licence key itself is NEVER stored — only its SHA-256 hash.
 * - No playlist password, PIN hash, or other credential is ever
 *   accepted: the server stores exactly the payload the app sends,
 *   and the app never sends credentials (see the :pro module).
 * - HTTPS is forced by the front controller; licence keys travel in
 *   POST bodies only, never in URLs.
 * - All SQL via PDO prepared statements. No data is faked: an unknown
 *   key is valid=false, a never-synced type is null payload.
 */
final class LicenceApi
{
    /** Licence key shape: NSP-XXXX-XXXX-XXXX-XXXX (no I/L/O/0/1). */
    private const KEY_PATTERN = '/^NSP-[A-Z0-9]{4}-[A-Z0-9]{4}-[A-Z0-9]{4}-[A-Z0-9]{4}$/';

    /** Key alphabet: unambiguous capitals + digits (no I, L, O, 0, 1). */
    private const KEY_ALPHABET = 'ABCDEFGHJKMNPQRSTUVWXYZ23456789';

    /** Data types the sync endpoints accept. */
    private const SYNC_TYPES = ['favourites', 'playlists', 'settings', 'vod_positions'];

    /** Max raw POST body accepted (sync payloads are small). */
    private const MAX_BODY_BYTES = 512 * 1024;

    public static function handle(string $path): void
    {
        $pdo = Db::pdo();

        $ip = Auth::clientIp();
        if (!RateLimiter::allow($ip)) {
            try {
                Logger::log($pdo, 'warning', 'licence.rate_limited', [
                    'ip' => $ip, 'path' => $path,
                ]);
            } catch (Throwable) {
                // Logging must never break the response.
            }
            self::json(429, ['error' => 'Rate limit exceeded. Try again shortly.']);
            return;
        }

        if ($path === '/api/v1/licence/config') {
            self::json(200, ['checkout_url' => Config::squareCheckoutUrl()]);
            return;
        }

        if ($path === '/api/v1/licence/validate') {
            self::validate($pdo);
            return;
        }

        if ($path === '/api/v1/sync/upload') {
            self::upload($pdo);
            return;
        }

        if ($path === '/api/v1/sync/download') {
            self::download($pdo);
            return;
        }

        self::json(404, ['error' => 'Not found.']);
    }

    /**
     * Generate a new licence key (NSP-XXXX-XXXX-XXXX-XXXX). The key is
     * returned to the caller ONCE — whoever issues it must deliver it
     * to the buyer (the webhook emails it); it is never stored and
     * never logged.
     */
    public static function generateKey(): string
    {
        $alphabet = self::KEY_ALPHABET;
        $len = strlen($alphabet);
        $groups = [];
        for ($g = 0; $g < 4; $g++) {
            $group = '';
            for ($i = 0; $i < 4; $i++) {
                $group .= $alphabet[random_int(0, $len - 1)];
            }
            $groups[] = $group;
        }
        return 'NSP-' . implode('-', $groups);
    }

    /** SHA-256 hex of a licence key — the only form ever stored. */
    public static function hashKey(string $key): string
    {
        return hash('sha256', $key);
    }

    // ------------------------------------------------------------ validate

    private static function validate(PDO $pdo): void
    {
        if ($_SERVER['REQUEST_METHOD'] !== 'POST') {
            self::json(405, ['error' => 'Method not allowed.']);
            return;
        }
        $body = self::readJsonBody();
        if ($body === null) {
            self::json(400, ['error' => 'Invalid JSON body.']);
            return;
        }
        $key = (string) ($body['licence_key'] ?? '');
        $deviceId = (string) ($body['device_id'] ?? '');
        $deviceLabel = (string) ($body['device_label'] ?? '');
        if (!preg_match(self::KEY_PATTERN, $key)) {
            self::json(200, [
                'valid' => false, 'reason' => 'unknown_key',
                'checkout_url' => Config::squareCheckoutUrl(),
            ]);
            return;
        }
        if ($deviceId === '' || strlen($deviceId) > 64) {
            self::json(400, ['error' => 'device_id is required (max 64 characters).']);
            return;
        }

        $licence = self::findLicence($pdo, $key);
        if ($licence === null) {
            self::json(200, [
                'valid' => false, 'reason' => 'unknown_key',
                'checkout_url' => Config::squareCheckoutUrl(),
            ]);
            return;
        }

        $status = self::licenceStatus($pdo, $licence, $deviceId, $deviceLabel);
        $status['checkout_url'] = Config::squareCheckoutUrl();
        self::json(200, $status);
    }

    /**
     * Licence status + device registration, shared by validate and the
     * sync endpoints. Registers a first-seen device while a slot is
     * free; refuses new devices on a full licence. Returns the same
     * shape validate() serves (minus checkout_url).
     *
     * @param array<string,mixed> $licence
     * @return array<string,mixed>
     */
    private static function licenceStatus(
        PDO $pdo,
        array $licence,
        string $deviceId,
        string $deviceLabel
    ): array {
        $licenceId = (int) $licence['id'];
        $now = time();
        $expiresAt = $licence['expires_at'] !== null
            ? (int) strtotime((string) $licence['expires_at'] . ' UTC') : null;
        $plan = (string) $licence['plan'];
        $status = (string) $licence['status'];

        $base = [
            'valid' => false,
            'plan' => $plan,
            'status' => $status,
            'devices_used' => 0,
            'device_limit' => (int) $licence['device_limit'],
            'expires_at' => $expiresAt,
            'devices' => [],
        ];

        if ($status === 'revoked') {
            $base['reason'] = 'revoked';
            return $base;
        }
        if ($status === 'expired' || ($expiresAt !== null && $expiresAt <= $now)) {
            // A yearly licence whose paid period ended is expired even
            // if nobody flipped the status row yet.
            $base['reason'] = 'expired';
            return $base;
        }
        if ($status !== 'active' && $status !== 'cancelled') {
            $base['reason'] = 'unknown_key';
            return $base;
        }
        // Cancelled honours to the end of the paid period; after that
        // it is expired (handled above).
        $base['valid'] = true;

        // Device registration (first-seen device takes a free slot).
        $devices = self::listDevices($pdo, $licenceId);
        $known = false;
        foreach ($devices as $device) {
            if ($device['device_id'] === $deviceId) {
                $known = true;
                break;
            }
        }
        if (!$known) {
            if (count($devices) >= (int) $licence['device_limit']) {
                $base['valid'] = false;
                $base['reason'] = 'device_limit';
                $base['devices_used'] = count($devices);
                $base['devices'] = self::deviceSummaries($devices);
                return $base;
            }
            $ins = $pdo->prepare(
                'INSERT INTO licence_devices (licence_id, device_id, device_label)'
                . ' VALUES (?, ?, ?)'
            );
            $ins->execute([
                $licenceId, $deviceId,
                $deviceLabel !== '' ? $deviceLabel : null,
            ]);
            $devices = self::listDevices($pdo, $licenceId);
        } else {
            // Touch last_seen on every validation.
            $touch = $pdo->prepare(
                'UPDATE licence_devices SET last_seen = NOW()'
                . ' WHERE licence_id = ? AND device_id = ?'
            );
            $touch->execute([$licenceId, $deviceId]);
            $devices = self::listDevices($pdo, $licenceId);
        }

        $base['devices_used'] = count($devices);
        $base['devices'] = self::deviceSummaries($devices);
        return $base;
    }

    /** Devices for a licence, most recently seen first. */
    private static function listDevices(PDO $pdo, int $licenceId): array
    {
        $stmt = $pdo->prepare(
            'SELECT device_id, device_label, last_seen FROM licence_devices'
            . ' WHERE licence_id = ? ORDER BY last_seen DESC'
        );
        $stmt->execute([$licenceId]);
        return $stmt->fetchAll();
    }

    /** Display-safe device summaries (short id, label, last seen). */
    private static function deviceSummaries(array $devices): array
    {
        $out = [];
        foreach ($devices as $device) {
            $out[] = [
                'device_short' => substr((string) $device['device_id'], 0, 8),
                'device_label' => $device['device_label'] !== null
                    ? (string) $device['device_label'] : null,
                'last_seen' => $device['last_seen'] !== null
                    ? (int) strtotime((string) $device['last_seen'] . ' UTC') : null,
            ];
        }
        return $out;
    }

    // ------------------------------------------------------------ sync

    private static function upload(PDO $pdo): void
    {
        if ($_SERVER['REQUEST_METHOD'] !== 'POST') {
            self::json(405, ['error' => 'Method not allowed.']);
            return;
        }
        $body = self::readJsonBody();
        if ($body === null) {
            self::json(400, ['error' => 'Invalid JSON body.']);
            return;
        }
        $auth = self::requireLicence($pdo, $body);
        if ($auth === null) {
            return; // requireLicence already answered.
        }
        [$licence] = $auth;

        $dataType = (string) ($body['data_type'] ?? '');
        if (!in_array($dataType, self::SYNC_TYPES, true)) {
            self::json(400, ['error' => 'Unknown data_type.']);
            return;
        }
        $updatedAt = $body['updated_at'] ?? null;
        if (!is_int($updatedAt) && !preg_match('/^\d+$/', (string) $updatedAt)) {
            self::json(400, ['error' => 'updated_at must be Unix milliseconds.']);
            return;
        }
        $updatedAt = (int) $updatedAt;
        if ($updatedAt <= 0) {
            self::json(400, ['error' => 'updated_at must be Unix milliseconds.']);
            return;
        }
        $payload = $body['payload'] ?? null;
        if (!is_array($payload)) {
            self::json(400, ['error' => 'payload must be a JSON object.']);
            return;
        }
        $payloadJson = json_encode($payload, JSON_UNESCAPED_SLASHES);
        if ($payloadJson === false || strlen($payloadJson) > self::MAX_BODY_BYTES) {
            self::json(413, ['error' => 'payload too large.']);
            return;
        }

        $licenceId = (int) $licence['id'];
        $row = Db::fetchOne(
            'SELECT updated_at FROM sync_data WHERE licence_id = ? AND data_type = ?',
            [$licenceId, $dataType]
        );
        $serverUpdatedAt = $row !== null ? (int) $row['updated_at'] : 0;

        if ($updatedAt <= $serverUpdatedAt) {
            // Stale upload: refuse, and tell the client the server
            // timestamp so it downloads instead. Last-write-wins.
            self::json(200, [
                'applied' => false,
                'server_updated_at' => $serverUpdatedAt,
            ]);
            return;
        }

        Db::exec(
            'INSERT INTO sync_data (licence_id, data_type, payload, updated_at)'
            . ' VALUES (?, ?, ?, ?)'
            . ' ON DUPLICATE KEY UPDATE payload = VALUES(payload),'
            . ' updated_at = VALUES(updated_at)',
            [$licenceId, $dataType, $payloadJson, $updatedAt]
        );
        self::json(200, ['applied' => true, 'server_updated_at' => $updatedAt]);
    }

    private static function download(PDO $pdo): void
    {
        if ($_SERVER['REQUEST_METHOD'] !== 'POST') {
            self::json(405, ['error' => 'Method not allowed.']);
            return;
        }
        $body = self::readJsonBody();
        if ($body === null) {
            self::json(400, ['error' => 'Invalid JSON body.']);
            return;
        }
        $auth = self::requireLicence($pdo, $body);
        if ($auth === null) {
            return; // requireLicence already answered.
        }
        [$licence] = $auth;

        $dataType = (string) ($body['data_type'] ?? '');
        if (!in_array($dataType, self::SYNC_TYPES, true)) {
            self::json(400, ['error' => 'Unknown data_type.']);
            return;
        }

        $row = Db::fetchOne(
            'SELECT payload, updated_at FROM sync_data'
            . ' WHERE licence_id = ? AND data_type = ?',
            [(int) $licence['id'], $dataType]
        );
        if ($row === null) {
            self::json(200, [
                'data_type' => $dataType,
                'updated_at' => null,
                'payload' => null,
            ]);
            return;
        }
        $payload = json_decode((string) $row['payload'], true);
        self::json(200, [
            'data_type' => $dataType,
            'updated_at' => (int) $row['updated_at'],
            'payload' => is_array($payload) ? $payload : null,
        ]);
    }

    /**
     * Licence check shared by the sync endpoints. Answers 200
     * {valid:false, reason} itself when the licence is not usable;
     * returns [licence, status] on success, null when it answered.
     *
     * @param array<string,mixed> $body
     * @return array{0:array<string,mixed>,1:array<string,mixed>}|null
     */
    private static function requireLicence(PDO $pdo, array $body): ?array
    {
        $key = (string) ($body['licence_key'] ?? '');
        $deviceId = (string) ($body['device_id'] ?? '');
        $deviceLabel = (string) ($body['device_label'] ?? '');
        if (!preg_match(self::KEY_PATTERN, $key) || $deviceId === '') {
            self::json(200, ['valid' => false, 'reason' => 'unknown_key']);
            return null;
        }
        $licence = self::findLicence($pdo, $key);
        if ($licence === null) {
            self::json(200, ['valid' => false, 'reason' => 'unknown_key']);
            return null;
        }
        $status = self::licenceStatus($pdo, $licence, $deviceId, $deviceLabel);
        if (!$status['valid']) {
            self::json(200, [
                'valid' => false,
                'reason' => $status['reason'] ?? 'unknown_key',
            ]);
            return null;
        }
        return [$licence, $status];
    }

    /** @return array<string,mixed>|null */
    private static function findLicence(PDO $pdo, string $key): ?array
    {
        $stmt = $pdo->prepare(
            'SELECT id, plan, status, device_limit, expires_at FROM licences'
            . ' WHERE key_hash = ? LIMIT 1'
        );
        $stmt->execute([self::hashKey($key)]);
        $row = $stmt->fetch();
        return $row === false ? null : $row;
    }

    /** Read + decode the raw POST body, or null when it is not valid JSON. */
    private static function readJsonBody(): ?array
    {
        $raw = file_get_contents('php://input');
        if ($raw === false || $raw === '' || strlen($raw) > self::MAX_BODY_BYTES) {
            return null;
        }
        $decoded = json_decode($raw, true);
        return is_array($decoded) ? $decoded : null;
    }

    /** @param array<string,mixed> $payload */
    private static function json(int $status, array $payload): void
    {
        http_response_code($status);
        header('Content-Type: application/json; charset=utf-8');
        echo json_encode($payload, JSON_UNESCAPED_SLASHES);
    }
}
