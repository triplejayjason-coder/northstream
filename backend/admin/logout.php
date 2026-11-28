<?php
declare(strict_types=1);

/**
 * NorthStream admin — logout.
 * Included only through the front controller (public/index.php).
 */
if (!defined('NS_BOOT')) {
    http_response_code(403);
    exit('Forbidden');
}

Auth::logout();
header('Location: /admin/login');
exit;
