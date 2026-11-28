# NorthStream — Backend Deploy Notes (Phase 2, M2)

Skeleton deploy. No code runs on this VM and nothing here is applied
automatically — each step is done by hand on the host, in order.

## Prerequisites

- Subdomain `northstream.goat-tees.ca` exists, docroot
  `/home/xdhb2564/northstream.goat-tees.ca/` (already created, SSL verified).
- Database `xdhb2564_northstream` + dedicated user exist (already created).
- Host config exists at `/home/xdhb2564/northstream-config/config.php`
  (outside the web root, 0600). It was written before this skeleton, so its
  exact array keys must be verified — see step (b).
- This VM has NO PHP binary, so `php -l` syntax checks run on the host
  (step g), not here.

## Steps

### (a) Import the schema

In phpMyAdmin, open the `xdhb2564_northstream` database → Import tab →
choose `backend/schema.sql` → Go. It creates all 17 tables from plan §5
(all InnoDB, utf8mb4). The file is applied by phpMyAdmin import only;
**no script applies the schema**. Re-importing is safe (`IF NOT EXISTS`).

Verify afterwards: 17 tables listed, and `streams` has
`approval_status` default `'unapproved'` and `status` default `'disabled'`.

### (b) Verify the host config keys

Open `/home/xdhb2564/northstream-config/config.php` on the host and check
its array keys against the canonical keys in `backend/config.example.php`:

| Canonical key | Aliases the loader also accepts |
|---|---|
| `db_host`   | `host` |
| `db_name`   | `database`, `db` |
| `db_user`   | `username`, `user` |
| `db_pass`   | `password`, `pass` |
| `api_token` | `token` |

- If the host file uses one of the aliases, the loader
  (`src/Config.php`) normalises it — no change needed.
- If it uses a key NOT in either column, either rename the key in the
  host file to the canonical name, or add the alias to `Config::normalise()`.
  Do this check before testing the API — a mismatched key is the most
  likely first-deploy failure.
- The host file must also gain an `api_token` value (any long random
  string) before the app can call the API; see step (f).

### (c) Create the one admin user (one-time, on the host)

Run this snippet once via cPanel Terminal / CLI PHP on the host, with a
password **chosen by the owner at deploy time**. Never commit the
password, and delete the snippet file afterwards.

```php
<?php
// /tmp/ns-create-admin.php — DELETE AFTER RUNNING. Never commit.
$config = require '/home/xdhb2564/northstream-config/config.php';
$pdo = new PDO(
    'mysql:host=' . ($config['db_host'] ?? $config['host']) . ';dbname='
        . ($config['db_name'] ?? $config['database']) . ';charset=utf8mb4',
    $config['db_user'] ?? $config['username'],
    $config['db_pass'] ?? $config['password'],
    [PDO::ATTR_ERRMODE => PDO::ERRMODE_EXCEPTION]
);
$username = readline('Admin username: ');
$password = readline('Admin password (owner-chosen, not echoed in logs): ');
$stmt = $pdo->prepare(
    'INSERT INTO users (username, password_hash, role) VALUES (?, ?, ?)'
);
$stmt->execute([$username, password_hash($password, PASSWORD_DEFAULT), 'admin']);
echo "Admin user created: {$username}\n";
```

Run: `/usr/local/bin/php /tmp/ns-create-admin.php`, then
`rm /tmp/ns-create-admin.php`. There is no self-registration and no
second admin is created by any other route.

### (d) Copy the files

```text
backend/public/*  →  /home/xdhb2564/northstream.goat-tees.ca/   (docroot)
backend/src/      →  /home/xdhb2564/northstream-src/            (outside web root)
backend/admin/    →  /home/xdhb2564/northstream-admin/          (outside web root)
```

The front controller (`public/index.php`) expects `src/` and `admin/` as
siblings of the docroot (`../src`, `../admin`). If you place them under
different directory names, update the two paths in `public/index.php`
(`__DIR__ . '/../src/bootstrap.php'` and `$adminDir`) to match. Do NOT
copy `src/` or `admin/` into the docroot, and do NOT copy any
`config.php` into the repo or the docroot — the only live config is the
host file from step (b).

### (e) Rename the admin path

The admin lives at `/admin/` in this skeleton. Per plan §14 the admin
must sit on a **non-obvious path**: at deploy time, rename the route —
e.g. in `public/index.php` change the `/admin`, `/admin/login`,
`/admin/logout`, `/admin/settings` route keys (and the matching
redirects in `src/Auth.php` and `admin/login.php`) to something
unguessable, and do not link the admin from any public page.

### (f) Set the API token

Add `api_token` to the host config file (step b) — a long random string.
Until it is set, the API returns 401 for every request, honestly, and
the app cannot fetch channels. Per plan §14 the token is treated as
public knowledge (it is embedded in the APK); it grants read-only access
to public data only, and per-IP rate limiting is the real protection.
Rotate it by changing the value in the host config (and in the app).

### (g) Syntax check on the host

This VM has no PHP binary, so syntax was NOT verified here. On the host,
run `php -l` on every deployed PHP file before going live:

```sh
/usr/local/bin/php -l /home/xdhb2564/northstream.goat-tees.ca/index.php
for f in /home/xdhb2564/northstream-src/*.php /home/xdhb2564/northstream-admin/*.php; do
  /usr/local/bin/php -l "$f"
done
```

Fix any parse error before testing further.

## Smoke tests (after deploy)

1. `https://northstream.goat-tees.ca/` → `{"service":"NorthStream","api":"/api/v1/"}`.
2. `GET /api/v1/channels` with no token → 401 JSON.
3. `GET /api/v1/channels?token=<api_token>` → `{"channels":[]}` (empty and
   honest — nothing is approved yet).
4. `GET /api/v1/version?token=<api_token>` →
   `{"current":null,"message":"No version published yet"}` with HTTP 200.
5. `GET /admin/login` (or the renamed path) → login form; log in with the
   user from step (c); dashboard shows real counts (zeros at first).
6. Wrong password 5 times → 15-minute lock; correct login after the lock
   clears works and the session regenerates.
