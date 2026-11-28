<?php
declare(strict_types=1);

/**
 * NorthStream — CSRF protection (plan §14).
 * A token is required on every state-changing admin form/action.
 */
final class Csrf
{
    private const SESSION_KEY = 'ns_csrf_token';

    public static function token(): string
    {
        Auth::startSession();
        if (empty($_SESSION[self::SESSION_KEY])) {
            $_SESSION[self::SESSION_KEY] = bin2hex(random_bytes(32));
        }
        return (string) $_SESSION[self::SESSION_KEY];
    }

    public static function field(): string
    {
        return '<input type="hidden" name="csrf_token" value="'
            . htmlspecialchars(self::token(), ENT_QUOTES, 'UTF-8') . '">';
    }

    /** Validate the token submitted with a POST request. */
    public static function validate(): bool
    {
        Auth::startSession();
        $submitted = (string) ($_POST['csrf_token'] ?? '');
        $stored = (string) ($_SESSION[self::SESSION_KEY] ?? '');
        if ($submitted === '' || $stored === '') {
            return false;
        }
        return hash_equals($stored, $submitted);
    }
}
