<?php
declare(strict_types=1);

/**
 * NorthStream admin — login.
 * Included only through the front controller (public/index.php).
 * Direct access is refused.
 */
if (!defined('NS_BOOT')) {
    http_response_code(403);
    exit('Forbidden');
}

Auth::startSession();

if (Auth::isLoggedIn()) {
    header('Location: /admin/');
    exit;
}

$error = '';
$lockedSeconds = Auth::lockRemainingSeconds();

if ($_SERVER['REQUEST_METHOD'] === 'POST') {
    if (!Csrf::validate()) {
        $error = 'Invalid request. Please try again.';
    } elseif ($lockedSeconds > 0) {
        $error = 'Too many failed attempts. Try again in '
            . (int) ceil($lockedSeconds / 60) . ' minute(s).';
    } else {
        $username = trim((string) ($_POST['username'] ?? ''));
        $password = (string) ($_POST['password'] ?? '');
        if ($username === '' || $password === '') {
            $error = 'Enter a username and password.';
        } elseif (Auth::login($username, $password)) {
            header('Location: /admin/');
            exit;
        } else {
            $lockedSeconds = Auth::lockRemainingSeconds();
            $error = $lockedSeconds > 0
                ? 'Too many failed attempts. Try again in '
                    . (int) ceil($lockedSeconds / 60) . ' minute(s).'
                : 'Invalid username or password.';
        }
    }
}

AdminView::header('Log in');
?>
<h1>Log in</h1>
<p class="muted">NorthStream administration. One admin account; no self-registration.</p>
<?php if ($error !== ''): ?>
<p class="error"><?php echo AdminView::esc($error); ?></p>
<?php endif; ?>
<form method="post" action="/admin/login" autocomplete="off">
    <?php echo Csrf::field(); ?>
    <p><label>Username<br><input type="text" name="username" required autofocus></label></p>
    <p><label>Password<br><input type="password" name="password" required></label></p>
    <p><button type="submit">Log in</button></p>
</form>
<?php
AdminView::footer();
