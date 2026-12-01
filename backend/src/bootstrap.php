<?php
declare(strict_types=1);

/**
 * NorthStream — shared bootstrap for the front controller and admin pages.
 * Defines NS_BOOT, turns display_errors off (errors are logged, not shown),
 * and loads the src/ classes. No output is produced here.
 */

define('NS_BOOT', true);

ini_set('display_errors', '0');
ini_set('log_errors', '1');
error_reporting(E_ALL);
date_default_timezone_set('UTC');

$srcDir = __DIR__;

require_once $srcDir . '/Config.php';
require_once $srcDir . '/Db.php';
require_once $srcDir . '/Logger.php';
require_once $srcDir . '/Auth.php';
require_once $srcDir . '/Csrf.php';
require_once $srcDir . '/RateLimiter.php';
require_once $srcDir . '/Api.php';
require_once $srcDir . '/LicenceApi.php';
require_once $srcDir . '/SquareWebhook.php';
require_once $srcDir . '/AdminView.php';
require_once $srcDir . '/DuplicateDetector.php';
require_once $srcDir . '/EpgParser.php';
