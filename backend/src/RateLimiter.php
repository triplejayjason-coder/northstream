<?php
declare(strict_types=1);

/**
 * NorthStream — per-IP rate limiting for the public API (plan §14).
 *
 * File-based token bucket with flock. Generous by design: 120 requests
 * burst, refilling at 2 tokens/second (≈120/minute sustained per IP).
 * Per plan §14, rate limiting — not token secrecy — is the real
 * protection for the public API, so hits are logged (see Api.php).
 *
 * State lives in a JSON file in the system temp directory (non-web).
 * No database table is needed, so limiting still works if the DB is down.
 */
final class RateLimiter
{
    private const CAPACITY = 120.0;   // burst size
    private const REFILL_PER_SECOND = 2.0;

    public static function allow(string $ip): bool
    {
        $file = rtrim(sys_get_temp_dir(), DIRECTORY_SEPARATOR)
            . DIRECTORY_SEPARATOR . 'northstream_rate_limits.json';

        $fh = fopen($file, 'c+');
        if ($fh === false) {
            // If we cannot track state, fail open rather than block the API.
            return true;
        }

        $allowed = true;
        if (flock($fh, LOCK_EX)) {
            $raw = stream_get_contents($fh);
            $data = ($raw === false || $raw === '') ? [] : json_decode($raw, true);
            if (!is_array($data)) {
                $data = [];
            }

            $now = microtime(true);
            $entry = $data[$ip] ?? ['tokens' => self::CAPACITY, 'updated' => $now];
            $tokens = (float) $entry['tokens']
                + ($now - (float) $entry['updated']) * self::REFILL_PER_SECOND;
            if ($tokens > self::CAPACITY) {
                $tokens = self::CAPACITY;
            }

            if ($tokens >= 1.0) {
                $tokens -= 1.0;
                $allowed = true;
            } else {
                $allowed = false;
            }

            $data[$ip] = ['tokens' => $tokens, 'updated' => $now];

            ftruncate($fh, 0);
            rewind($fh);
            fwrite($fh, (string) json_encode($data));
            fflush($fh);
            flock($fh, LOCK_UN);
        }
        fclose($fh);

        return $allowed;
    }
}
