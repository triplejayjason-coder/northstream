<?php
declare(strict_types=1);

/**
 * NorthStream — tiny shared admin layout (header/footer + escaping).
 * Used by the admin pages, which are included through the front
 * controller (public/index.php). All admin-rendered values are escaped.
 */
final class AdminView
{
    public static function esc(?string $value): string
    {
        return htmlspecialchars((string) $value, ENT_QUOTES, 'UTF-8');
    }

    public static function header(string $title): void
    {
        $user = Auth::currentUsername();
        echo '<!DOCTYPE html><html lang="en"><head><meta charset="utf-8">'
            . '<meta name="viewport" content="width=device-width, initial-scale=1">'
            . '<title>' . self::esc($title) . ' — NorthStream Admin</title>'
            . '<style>'
            . 'body{font-family:system-ui,sans-serif;background:#0a0a0a;color:#eee;'
            . 'margin:0;padding:0} a{color:#e30613} '
            . 'header{background:#111;padding:14px 20px;display:flex;gap:18px;align-items:center}'
            . 'header b{color:#fff} header span{color:#999} '
            . 'main{max-width:900px;margin:0 auto;padding:24px 16px} '
            . 'table{border-collapse:collapse;width:100%;margin:12px 0} '
            . 'td,th{border:1px solid #333;padding:8px 10px;text-align:left} '
            . 'th{background:#1a1a1a} input[type=text],input[type=password]{'
            . 'width:100%;padding:9px;background:#1a1a1a;color:#eee;border:1px solid #444}'
            . 'select,textarea{padding:9px;background:#1a1a1a;color:#eee;border:1px solid #444}'
            . 'textarea{width:100%} '
            . 'button{padding:9px 18px;background:#e30613;color:#fff;border:0;cursor:pointer}'
            . '.error{background:#3a0d0d;padding:10px;margin:12px 0} '
            . '.ok{background:#0d3a1a;padding:10px;margin:12px 0} '
            . '.muted{color:#999} .cards{display:flex;gap:12px;flex-wrap:wrap}'
            . '.card{background:#1a1a1a;padding:14px 18px;min-width:140px} '
            . '.card b{font-size:28px;display:block}'
            . '</style></head><body>'
            . '<header><b>NorthStream Admin</b><span>northstream.goat-tees.ca</span>'
            . '<span style="margin-left:auto">';
        if ($user !== null) {
            echo 'Signed in as ' . self::esc($user)
                . ' &middot; <a href="/admin/">Dashboard</a>'
                . ' &middot; <a href="/admin/sources">Sources</a>'
                . ' &middot; <a href="/admin/channels">Channels</a>'
                . ' &middot; <a href="/admin/duplicates">Duplicates</a>'
                . ' &middot; <a href="/admin/epg">EPG</a>'
                . ' &middot; <a href="/admin/settings">Settings</a>'
                . ' &middot; <a href="/admin/logout">Log out</a>';
        }
        echo '</span></header><main>';
    }

    public static function footer(): void
    {
        echo '</main></body></html>';
    }
}
