<?php
declare(strict_types=1);

/**
 * NorthStream — structured logging to the `logs` table (plan §5/§14).
 * Every admin action and job run is logged with user, action and result.
 * Logging failures are swallowed: a log write must never break a request.
 */
final class Logger
{
    /**
     * @param array<string,mixed> $context JSON-encoded into logs.context
     */
    public static function log(PDO $pdo, string $level, string $message, array $context = []): void
    {
        try {
            $stmt = $pdo->prepare(
                'INSERT INTO logs (level, message, context) VALUES (?, ?, ?)'
            );
            $stmt->execute([
                $level,
                $message,
                $context === [] ? null : json_encode($context, JSON_UNESCAPED_SLASHES),
            ]);
        } catch (Throwable) {
            // Never let logging break the request it is recording.
        }
    }
}
