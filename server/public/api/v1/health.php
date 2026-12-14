<?php
// GET /api/v1/health.php: is the API up, the database reachable, and is the
// cron job that sends pushes actually running? "push" is true only when
// the Firebase key is in place AND the job ran in the last 3 minutes.
require __DIR__ . '/../../app.php';

Api::run('GET', function (array $body, PDO $db, array $config) {
    $db->query('SELECT COUNT(*) FROM devices')->fetchColumn();
    $key = is_file((string)($config['firebase_service_account'] ?? ''));
    $age = readalarm_cron_age();
    $cron = $age !== null && $age <= 180;
    return [
        'service' => 'readalarm',
        'time' => readalarm_now_ms(),
        'push' => $key && $cron,
        'firebase_key' => $key,
        'cron_ok' => $cron,
        'cron_last_run_seconds_ago' => $age,
    ];
});
