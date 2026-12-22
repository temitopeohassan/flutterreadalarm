<?php
// GET /api/v1/health.php: is the API up, the database reachable, and is the
// cron job that sends pushes actually running? "push" is true only when
// the Firebase key file is a usable service account key AND the job ran in
// the last 3 minutes. "firebase_key_problem" says what's wrong with the key.
require __DIR__ . '/../../app.php';

Api::run('GET', function (array $body, PDO $db, array $config) {
    $db->query('SELECT COUNT(*) FROM devices')->fetchColumn();
    $keyFile = (string)($config['firebase_service_account'] ?? '');
    $problem = Fcm::keyProblem($keyFile);
    $key = $problem === null;
    $age = readalarm_cron_age();
    $cron = $age !== null && $age <= 180;
    return [
        'service' => 'readalarm',
        'time' => readalarm_now_ms(),
        'push' => $key && $cron,
        'firebase_key' => $key,
        'firebase_key_problem' => $problem,
        'firebase_project' => Fcm::keyProject($keyFile),
        'cron_ok' => $cron,
        'cron_last_run_seconds_ago' => $age,
    ];
});
