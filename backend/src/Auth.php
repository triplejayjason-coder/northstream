<?php
declare(strict_types=1);

/**
 * NorthStream — session admin authentication (plan §14).
 *
 * - password_hash() / password_verify() (bcrypt/argon2 via PASSWORD_DEFAULT)
 * - httponly + secure (when HTTPS) cookies, SameSite=Lax
 * - session ID regenerated on login
 * - 30-minute idle timeout
 * - failed-login throttling: 5 attempts, then a 15-minute lock, per IP.
 *   Attempts are tracked in a JSON file in a non-web directory
 *   (sys temp dir) with flock — no extra database table (schema is §5 only).
 * - The app (public API) token is NEVER accepted here.
 */
final class Auth
{
    private const IDLE_TIMEOUT_SECONDS = 1800; // 30 minutes
    private const MAX_ATTEMPTS = 5;
    private const LOCK_SECONDS = 900;          // 15 minutes

    public static function startSession(): void
    {
        if (session_status() === PHP_SESSION_ACTIVE) {
            return;
        }

        $isHttps = (!empty($_SERVER['HTTPS']) && $_SERVER['HTTPS'] !== 'off')
            || (!empty($_SERVER['HTTP_X_FORWARDED_PROTO']) && $_SERVER['HTTP_X_FORWARDED_PROTO'] === 'https');

        session_set_cookie_params([
            'lifetime' => 0,
            'path'     => '/',
            'domain'   => '',
            'secure'   => $isHttps,
            'httponly' => true,
            'samesite' => 'Lax',
        ]);
        session_start();
    }

    /** Attempt a login. Returns true on success. */
    public static function login(string $username, string $password): bool
    {
        self::startSession();
        $ip = self::clientIp();

        if (self::isLocked($ip)) {
            return false;
        }

        $user = Db::fetchOne(
            'SELECT id, username, password_hash, role FROM users WHERE username = ? LIMIT 1',
            [$username]
        );

        $ok = $user !== null && password_verify($password, (string) $user['password_hash']);

        if (!$ok) {
            self::recordFailedAttempt($ip);
            return false;
        }

        // Re-hash if the algorithm/cost has moved on since the hash was made.
        if (password_needs_rehash((string) $user['password_hash'], PASSWORD_DEFAULT)) {
            Db::exec(
                'UPDATE users SET password_hash = ? WHERE id = ?',
                [password_hash($password, PASSWORD_DEFAULT), (int) $user['id']]
            );
        }

        session_regenerate_id(true);
        $_SESSION['ns_user_id']      = (int) $user['id'];
        $_SESSION['ns_username']     = (string) $user['username'];
        $_SESSION['ns_role']         = (string) $user['role'];
        $_SESSION['ns_last_activity'] = time();
        self::clearAttempts($ip);

        Logger::log(Db::pdo(), 'info', 'admin.login', [
            'username' => (string) $user['username'],
        ]);
        return true;
    }

    public static function logout(): void
    {
        self::startSession();
        $username = $_SESSION['ns_username'] ?? null;
        $_SESSION = [];
        if (ini_get('session.use_cookies')) {
            $params = session_get_cookie_params();
            setcookie(
                session_name(), '', time() - 42000,
                $params['path'], $params['domain'],
                (bool) $params['secure'], (bool) $params['httponly']
            );
        }
        session_destroy();
        if ($username !== null) {
            try {
                Logger::log(Db::pdo(), 'info', 'admin.logout', ['username' => (string) $username]);
            } catch (Throwable) {
                // Logging must never break logout.
            }
        }
    }

    public static function isLoggedIn(): bool
    {
        self::startSession();
        if (empty($_SESSION['ns_user_id'])) {
            return false;
        }
        $last = (int) ($_SESSION['ns_last_activity'] ?? 0);
        if ($last === 0 || (time() - $last) > self::IDLE_TIMEOUT_SECONDS) {
            self::logout();
            return false;
        }
        $_SESSION['ns_last_activity'] = time();
        return true;
    }

    /** Redirect to the login page unless logged in. Call at the top of admin pages. */
    public static function requireLogin(): void
    {
        if (!self::isLoggedIn()) {
            header('Location: /admin/login');
            exit;
        }
    }

    public static function currentUsername(): ?string
    {
        self::startSession();
        return isset($_SESSION['ns_username']) ? (string) $_SESSION['ns_username'] : null;
    }

    /** Seconds remaining on the current IP lock, or 0 if not locked. */
    public static function lockRemainingSeconds(): int
    {
        $data = self::readAttempts();
        $ip = self::clientIp();
        $lockedUntil = (int) ($data[$ip]['locked_until'] ?? 0);
        return max(0, $lockedUntil - time());
    }

    public static function isLocked(string $ip): bool
    {
        return self::lockRemainingSecondsFor($ip) > 0;
    }

    public static function clientIp(): string
    {
        // Shared hosting: REMOTE_ADDR is the client as seen by the server.
        // X-Forwarded-For is not trusted here (no trusted proxy is configured).
        return (string) ($_SERVER['REMOTE_ADDR'] ?? 'unknown');
    }

    // -- failed-login tracking (file-based, flock-protected) -----------------

    private static function attemptsFile(): string
    {
        return rtrim(sys_get_temp_dir(), DIRECTORY_SEPARATOR)
            . DIRECTORY_SEPARATOR . 'northstream_login_attempts.json';
    }

    /** @return array<string,array{count:int,locked_until:int}> */
    private static function readAttempts(): array
    {
        $file = self::attemptsFile();
        if (!is_file($file)) {
            return [];
        }
        $raw = @file_get_contents($file);
        if ($raw === false || $raw === '') {
            return [];
        }
        $data = json_decode($raw, true);
        return is_array($data) ? $data : [];
    }

    /** @param array<string,array{count:int,locked_until:int}> $data */
    private static function writeAttempts(array $data): void
    {
        $file = self::attemptsFile();
        $fh = fopen($file, 'c+');
        if ($fh === false) {
            return;
        }
        if (flock($fh, LOCK_EX)) {
            ftruncate($fh, 0);
            rewind($fh);
            fwrite($fh, (string) json_encode($data));
            fflush($fh);
            flock($fh, LOCK_UN);
        }
        fclose($fh);
    }

    private static function recordFailedAttempt(string $ip): void
    {
        $data = self::readAttempts();
        $entry = $data[$ip] ?? ['count' => 0, 'locked_until' => 0];
        $entry['count']++;
        if ($entry['count'] >= self::MAX_ATTEMPTS) {
            $entry['locked_until'] = time() + self::LOCK_SECONDS;
            $entry['count'] = 0; // reset the counter once the lock is set
        }
        $data[$ip] = $entry;
        self::writeAttempts($data);

        try {
            Logger::log(Db::pdo(), 'warning', 'admin.login_failed', ['ip' => $ip]);
        } catch (Throwable) {
            // Logging must never break login.
        }
    }

    private static function clearAttempts(string $ip): void
    {
        $data = self::readAttempts();
        if (isset($data[$ip])) {
            unset($data[$ip]);
            self::writeAttempts($data);
        }
    }

    private static function lockRemainingSecondsFor(string $ip): int
    {
        $data = self::readAttempts();
        $lockedUntil = (int) ($data[$ip]['locked_until'] ?? 0);
        return max(0, $lockedUntil - time());
    }
}
