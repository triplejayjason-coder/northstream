<?php
declare(strict_types=1);

/**
 * NorthStream — Square webhook (v0.8.0 Premium).
 *
 * POST /api/v1/square/webhook — Square calls this when a Premium payment
 * or subscription changes. No Square products, payment links or
 * subscriptions are created anywhere in this repo: Square setup is a
 * separate step, and this endpoint only REACTS to what Square reports.
 *
 * Signature (Square's documented scheme): the
 * `x-square-hmacsha256-signature` header must equal
 * base64(HMAC-SHA256(webhook_signature_key, notification_url + body)),
 * where notification_url is the full URL Square was told
 * (https://northstream.goat-tees.ca/api/v1/square/webhook). The key
 * lives in the host config as `square_webhook_secret` (never in the
 * repo, never logged). A missing key or a bad signature is refused
 * before any body is parsed — Square retries, which is the correct
 * behaviour for a refused delivery.
 *
 * Events handled:
 *   invoice.payment_made
 *     - With a subscription_id: first payment creates a 'yearly'
 *       licence (expires_at = now + 1 year); a renewal extends
 *       expires_at by 1 year from the current value (or from now
 *       when it already passed). The buyer email comes from
 *       invoice.primary_recipient.email_address.
 *     - Without a subscription_id (one-time payment): creates a
 *       'lifetime' licence (expires_at NULL).
 *     - Duplicate deliveries are ignored: the last processed invoice
 *       id is stored on the licence row, and a repeat of it is a
 *       no-op 200.
 *     - The licence key is emailed to the buyer ONCE, at creation.
 *       The key itself is never stored and never logged — only its
 *       SHA-256 hash. If Square supplied no buyer email, the licence
 *       is still created and the failure is logged (without the key);
 *       the owner reissues a key by hand (see DEPLOY.md).
 *   subscription.updated / subscription.canceled
 *     - status CANCELED → licence 'cancelled', honoured to the stored
 *       expires_at (end of the paid period). status ACTIVE again
 *       (resumed) → licence back to 'active'.
 *
 * Everything else is acknowledged (200, ignored) so Square stops
 * retrying events this endpoint does not need.
 *
 * Email uses PHP mail() — the host must be able to send mail (WHC
 * hosting can; verify at deploy with a test payment, DEPLOY.md).
 * A failed mail() is logged; the licence still exists and the owner
 * can reissue the key.
 */
final class SquareWebhook
{
    public static function handle(): void
    {
        $pdo = Db::pdo();

        $secret = Config::squareWebhookSecret();
        if ($secret === '') {
            try {
                Logger::log($pdo, 'warning', 'square.webhook_no_secret', []);
            } catch (Throwable) {
                // Logging must never break the response.
            }
            http_response_code(500);
            header('Content-Type: application/json; charset=utf-8');
            echo json_encode(['error' => 'Webhook not configured.']);
            return;
        }

        $raw = file_get_contents('php://input');
        if ($raw === false || $raw === '') {
            http_response_code(400);
            header('Content-Type: application/json; charset=utf-8');
            echo json_encode(['error' => 'Empty body.']);
            return;
        }

        $signature = (string) ($_SERVER['HTTP_X_SQUARE_HMACSHA256_SIGNATURE'] ?? '');
        $url = 'https://' . (string) ($_SERVER['HTTP_HOST'] ?? '')
            . '/api/v1/square/webhook';
        $expected = base64_encode(
            hash_hmac('sha256', $url . $raw, $secret, true)
        );
        if ($signature === '' || !hash_equals($expected, $signature)) {
            try {
                Logger::log($pdo, 'warning', 'square.webhook_bad_signature', []);
            } catch (Throwable) {
            }
            http_response_code(401);
            header('Content-Type: application/json; charset=utf-8');
            echo json_encode(['error' => 'Invalid signature.']);
            return;
        }

        $event = json_decode($raw, true);
        if (!is_array($event) || !isset($event['type'])) {
            http_response_code(400);
            header('Content-Type: application/json; charset=utf-8');
            echo json_encode(['error' => 'Invalid event.']);
            return;
        }

        $type = (string) $event['type'];
        $data = is_array($event['data'] ?? null) ? $event['data'] : [];
        $object = is_array($data['object'] ?? null) ? $data['object'] : [];

        try {
            if ($type === 'invoice.payment_made') {
                self::invoicePaymentMade($pdo, $object);
            } elseif ($type === 'subscription.updated' || $type === 'subscription.canceled') {
                self::subscriptionChanged($pdo, $object);
            }
            // Every other event type: acknowledged, ignored.
        } catch (Throwable $e) {
            try {
                Logger::log($pdo, 'warning', 'square.webhook_error', [
                    'type' => $type, 'error' => $e->getMessage(),
                ]);
            } catch (Throwable) {
            }
            // 500 so Square retries a delivery that failed mid-write.
            http_response_code(500);
            header('Content-Type: application/json; charset=utf-8');
            echo json_encode(['error' => 'Internal server error.']);
            return;
        }

        http_response_code(200);
        header('Content-Type: application/json; charset=utf-8');
        echo json_encode(['received' => true]);
    }

    /** @param array<string,mixed> $invoice */
    private static function invoicePaymentMade(PDO $pdo, array $invoice): void
    {
        $invoiceId = (string) ($invoice['id'] ?? '');
        if ($invoiceId === '') {
            return; // Nothing to dedupe on; ignore.
        }
        $subscriptionId = isset($invoice['subscription_id'])
            && $invoice['subscription_id'] !== ''
            ? (string) $invoice['subscription_id'] : null;
        $customerId = isset($invoice['customer_id']) && $invoice['customer_id'] !== ''
            ? (string) $invoice['customer_id'] : null;
        $email = null;
        $recipient = $invoice['primary_recipient'] ?? null;
        if (is_array($recipient) && isset($recipient['email_address'])) {
            $email = (string) $recipient['email_address'];
        }
        if ($email === '' || $email === null) {
            $email = null;
        }

        // Duplicate delivery guard: the same invoice twice must not
        // create a second licence or email a second key.
        $existing = null;
        if ($subscriptionId !== null) {
            $existing = Db::fetchOne(
                'SELECT id, square_invoice_id FROM licences'
                . ' WHERE square_subscription_id = ? LIMIT 1',
                [$subscriptionId]
            );
        }
        if ($existing === null) {
            $existing = Db::fetchOne(
                'SELECT id, square_invoice_id FROM licences'
                . ' WHERE square_invoice_id = ? LIMIT 1',
                [$invoiceId]
            );
        }
        if ($existing !== null && $existing['square_invoice_id'] === $invoiceId) {
            return;
        }

        $now = time();
        if ($subscriptionId !== null) {
            if ($existing !== null) {
                // Renewal: extend the paid period by 1 year from the
                // current expiry (or from now when it already passed).
                $row = Db::fetchOne(
                    'SELECT expires_at FROM licences WHERE id = ?',
                    [(int) $existing['id']]
                );
                $currentExpiry = $row !== null && $row['expires_at'] !== null
                    ? (int) strtotime((string) $row['expires_at'] . ' UTC') : 0;
                $base = max($currentExpiry, $now);
                $newExpiry = gmdate('Y-m-d H:i:s', $base + 365 * 86400);
                Db::exec(
                    'UPDATE licences SET status = ?, expires_at = ?,'
                    . ' square_invoice_id = ? WHERE id = ?',
                    ['active', $newExpiry, $invoiceId, (int) $existing['id']]
                );
                try {
                    Logger::log($pdo, 'info', 'square.licence_renewed', [
                        'licence_id' => (int) $existing['id'],
                    ]);
                } catch (Throwable) {
                }
                return;
            }
            // First payment on a subscription: new yearly licence.
            self::createLicence(
                $pdo, 'yearly', $email, $customerId, $subscriptionId,
                $invoiceId, gmdate('Y-m-d H:i:s', $now + 365 * 86400)
            );
            return;
        }

        // One-time payment, no subscription: lifetime licence.
        self::createLicence(
            $pdo, 'lifetime', $email, $customerId, null, $invoiceId, null
        );
    }

    /**
     * Create a licence, email the key to the buyer once, and log the
     * outcome (never the key). Returns the licence id, or null when
     * the insert failed.
     */
    private static function createLicence(
        PDO $pdo,
        string $plan,
        ?string $email,
        ?string $customerId,
        ?string $subscriptionId,
        string $invoiceId,
        ?string $expiresAt
    ): ?int {
        $key = LicenceApi::generateKey();
        $stmt = $pdo->prepare(
            'INSERT INTO licences (key_hash, key_hint, plan, status,'
            . ' device_limit, buyer_email, square_customer_id,'
            . ' square_subscription_id, square_invoice_id, expires_at)'
            . ' VALUES (?, ?, ?, ?, 5, ?, ?, ?, ?, ?)'
        );
        $stmt->execute([
            LicenceApi::hashKey($key),
            substr($key, -4),
            $plan,
            'active',
            $email,
            $customerId,
            $subscriptionId,
            $invoiceId,
            $expiresAt,
        ]);
        $licenceId = (int) $pdo->lastInsertId();

        if ($email !== null) {
            $subject = 'Your North Streams Premium licence key';
            $body = "Thank you for supporting North Streams.\n\n"
                . "Your Premium licence key is:\n\n    {$key}\n\n"
                . "Enter it in the app under Settings → Premium. "
                . "One licence covers up to 5 devices.\n\n"
                . 'North Streams, by Triplejay Marketing Solutions, '
                . "a Goat-tees.ca open source project.\n";
            $sent = mail(
                $email, $subject, $body,
                "From: North Streams <info@goat-tees.ca>\r\n"
                . "Content-Type: text/plain; charset=utf-8\r\n"
            );
            try {
                Logger::log($pdo, $sent ? 'info' : 'warning',
                    $sent ? 'square.licence_issued' : 'square.licence_email_failed',
                    ['licence_id' => $licenceId, 'plan' => $plan]);
            } catch (Throwable) {
            }
        } else {
            // Licence exists, but the key cannot be delivered: Square
            // supplied no buyer email. The owner reissues a key by
            // hand (DEPLOY.md) — the key itself is NOT in this log.
            try {
                Logger::log($pdo, 'warning', 'square.licence_no_email', [
                    'licence_id' => $licenceId, 'plan' => $plan,
                ]);
            } catch (Throwable) {
            }
        }
        return $licenceId;
    }

    /** @param array<string,mixed> $subscription */
    private static function subscriptionChanged(PDO $pdo, array $subscription): void
    {
        $subscriptionId = (string) ($subscription['id'] ?? '');
        if ($subscriptionId === '') {
            return;
        }
        $status = strtoupper((string) ($subscription['status'] ?? ''));
        if ($status === 'CANCELED' || $status === 'CANCELLED') {
            // Honoured to the stored expires_at (end of the paid period).
            Db::exec(
                "UPDATE licences SET status = 'cancelled'"
                . ' WHERE square_subscription_id = ?',
                [$subscriptionId]
            );
            try {
                Logger::log($pdo, 'info', 'square.subscription_cancelled', [
                    'subscription_id' => $subscriptionId,
                ]);
            } catch (Throwable) {
            }
            return;
        }
        if ($status === 'ACTIVE') {
            Db::exec(
                "UPDATE licences SET status = 'active'"
                . ' WHERE square_subscription_id = ? AND status = ?',
                [$subscriptionId, 'cancelled']
            );
        }
    }
}
