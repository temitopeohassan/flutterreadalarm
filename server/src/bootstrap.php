<?php
// Loads the server's code and its config.php.

declare(strict_types=1);

require __DIR__ . '/Db.php';
require __DIR__ . '/Schedule.php';
require __DIR__ . '/Api.php';
require __DIR__ . '/Store.php';
require __DIR__ . '/Fcm.php';
require __DIR__ . '/Sender.php';

function readalarm_config(): array
{
    static $config = null;
    if ($config === null) {
        $file = dirname(__DIR__) . '/config.php';
        if (!is_file($file)) throw new RuntimeException('config.php is missing: copy config.sample.php');
        $config = require $file;
    }
    return $config;
}

function readalarm_now_ms(): int
{
    return (int)floor(microtime(true) * 1000);
}

/** The server's logs folder (next to src/, outside the web). */
function readalarm_logs_dir(): string
{
    return dirname(__DIR__) . '/logs';
}

/** Seconds since the cron job last ran, or null if it never has. */
function readalarm_cron_age(): ?int
{
    $file = readalarm_logs_dir() . '/last_run';
    if (!is_file($file)) return null;
    $at = (int)trim((string)@file_get_contents($file));
    return $at > 0 ? max(0, time() - $at) : null;
}
