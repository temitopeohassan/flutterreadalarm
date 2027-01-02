<?php
// readalarm.net home page. The app's API lives in /api/v1/ and never
// calls this file. Programs that ask for JSON (?format=json, or an
// Accept header without text/html) still get the old API notice.
$accept = $_SERVER['HTTP_ACCEPT'] ?? '';
if (($_GET['format'] ?? '') === 'json'
    || (stripos($accept, 'application/json') !== false && stripos($accept, 'text/html') === false)) {
    header('Content-Type: application/json');
    echo json_encode(['service' => 'ReadAlarm API', 'docs' => 'https://github.com/temitopeohassan/flutterreadalarm/tree/main/server']);
    exit;
}
header('Content-Type: text/html; charset=utf-8');
?>
<!DOCTYPE html>
<html lang="en">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>ReadAlarm – Wake up to your book</title>
<meta name="description" content="ReadAlarm is an Android alarm that reads your own PDF and EPUB books aloud, picking up where you left off, so every morning starts with a few pages.">
<meta property="og:title" content="ReadAlarm – Wake up to your book">
<meta property="og:description" content="An Android alarm that reads your books aloud. Start every day with a few pages.">
<meta property="og:image" content="images/onboarding_welcome.webp">
<meta name="theme-color" content="#1C2A55">
<link rel="icon" type="image/svg+xml" href="images/icon.svg">
<style>
  :root {
    --navy: #1C2A55;
    --orange: #EF7A3B;
    --orange-dark: #D9652A;
    --peach: #FDE8DA;
    --peach-border: #F7D2BC;
    --cream: #FBF7F3;
    --text: #1A2342;
    --text-2: #5B6275;
    --muted: #A7ABB7;
    --white: #FFFFFF;
    --radius: 20px;
  }
  * { box-sizing: border-box; }
  html { scroll-behavior: smooth; }
  body {
    margin: 0;
    font-family: system-ui, -apple-system, "Segoe UI", Roboto, "Helvetica Neue", Arial, sans-serif;
    color: var(--text);
    background: var(--cream);
    line-height: 1.6;
    -webkit-font-smoothing: antialiased;
  }
  img { max-width: 100%; display: block; }
  a { color: var(--orange-dark); }
  .wrap { max-width: 1120px; margin: 0 auto; padding: 0 20px; }

  /* Header */
  header {
    position: sticky; top: 0; z-index: 10;
    background: rgba(251, 247, 243, 0.92);
    backdrop-filter: blur(8px);
    border-bottom: 1px solid rgba(28, 42, 85, 0.06);
  }
  .nav { display: flex; align-items: center; justify-content: space-between; height: 64px; }
  .brand { display: flex; align-items: center; gap: 10px; font-weight: 800; font-size: 20px; color: var(--navy); text-decoration: none; }
  .brand img { width: 36px; height: 36px; border-radius: 10px; }
  .nav-links { display: flex; gap: 24px; align-items: center; }
  .nav-links a { color: var(--text-2); text-decoration: none; font-weight: 500; font-size: 15px; }
  .nav-links a:hover { color: var(--navy); }
  @media (max-width: 720px) { .nav-links a:not(.btn) { display: none; } }

  .btn {
    display: inline-block; padding: 14px 26px; border-radius: 999px;
    background: var(--orange); color: var(--white) !important; text-decoration: none;
    font-weight: 700; font-size: 16px; border: 0; cursor: pointer;
    box-shadow: 0 8px 20px rgba(239, 122, 59, 0.28);
    transition: background .15s, transform .15s;
  }
  .btn:hover { background: var(--orange-dark); transform: translateY(-1px); }
  .btn.small { padding: 9px 18px; font-size: 14px; box-shadow: none; }
  .btn.ghost { background: transparent; color: var(--navy) !important; border: 2px solid var(--navy); box-shadow: none; }
  .btn.ghost:hover { background: var(--navy); color: var(--white) !important; }

  /* Hero */
  .hero { padding: 64px 0 40px; overflow: hidden; }
  .hero-grid { display: grid; grid-template-columns: 1.1fr 0.9fr; gap: 48px; align-items: center; }
  .eyebrow {
    display: inline-block; background: var(--peach); border: 1px solid var(--peach-border);
    color: var(--orange-dark); font-weight: 700; font-size: 13px; letter-spacing: .04em;
    text-transform: uppercase; padding: 6px 14px; border-radius: 999px; margin-bottom: 18px;
  }
  h1 { font-size: clamp(38px, 6vw, 62px); line-height: 1.05; margin: 0 0 20px; color: var(--navy); letter-spacing: -0.02em; }
  h1 span { color: var(--orange); }
  .lead { font-size: 19px; color: var(--text-2); margin: 0 0 30px; max-width: 540px; }
  .cta-row { display: flex; gap: 14px; flex-wrap: wrap; align-items: center; }
  .note { font-size: 14px; color: var(--muted); margin-top: 14px; }
  .hero-phones { position: relative; display: flex; justify-content: center; min-height: 620px; }
  .hero-phones .phone { position: absolute; width: 250px; }
  .hero-phones .phone.back { transform: translateX(-90px) rotate(-6deg); top: 30px; opacity: .95; }
  .hero-phones .phone.front { transform: translateX(80px) rotate(4deg); top: 0; }
  @media (max-width: 880px) {
    .hero-grid { grid-template-columns: 1fr; text-align: center; }
    .lead { margin-left: auto; margin-right: auto; }
    .cta-row { justify-content: center; }
    .hero-phones { min-height: 520px; }
    .hero-phones .phone { width: 210px; }
    .hero-phones .phone.back { transform: translateX(-70px) rotate(-6deg); }
    .hero-phones .phone.front { transform: translateX(70px) rotate(4deg); }
  }

  /* Phone frame */
  .phone {
    border-radius: 34px; padding: 9px; background: var(--navy);
    box-shadow: 0 30px 60px rgba(28, 42, 85, 0.25), 0 8px 18px rgba(28, 42, 85, 0.12);
  }
  .phone img { border-radius: 26px; width: 100%; height: auto; aspect-ratio: 9 / 20; object-fit: cover; background: var(--white); }

  /* Sections */
  section { padding: 72px 0; }
  .section-head { text-align: center; max-width: 640px; margin: 0 auto 44px; }
  h2 { font-size: clamp(28px, 4vw, 40px); line-height: 1.15; margin: 0 0 14px; color: var(--navy); letter-spacing: -0.01em; }
  .section-head p { color: var(--text-2); font-size: 18px; margin: 0; }

  /* Steps */
  .steps { display: grid; grid-template-columns: repeat(3, 1fr); gap: 22px; counter-reset: step; }
  .step {
    background: var(--white); border-radius: var(--radius); padding: 28px;
    border: 1px solid rgba(28, 42, 85, 0.06); position: relative;
  }
  .step::before {
    counter-increment: step; content: counter(step);
    display: grid; place-items: center; width: 40px; height: 40px; border-radius: 12px;
    background: var(--peach); color: var(--orange-dark); font-weight: 800; margin-bottom: 16px;
  }
  .step h3 { margin: 0 0 8px; font-size: 20px; color: var(--navy); }
  .step p { margin: 0; color: var(--text-2); }
  @media (max-width: 820px) { .steps { grid-template-columns: 1fr; } }

  /* Features */
  .features-bg { background: var(--white); }
  .features { display: grid; grid-template-columns: repeat(3, 1fr); gap: 22px; }
  .feature { padding: 26px; border-radius: var(--radius); background: var(--cream); }
  .feature .ico {
    width: 48px; height: 48px; border-radius: 14px; background: var(--orange);
    display: grid; place-items: center; margin-bottom: 16px;
  }
  .feature .ico svg { width: 26px; height: 26px; stroke: var(--white); fill: none; stroke-width: 2; stroke-linecap: round; stroke-linejoin: round; }
  .feature h3 { margin: 0 0 8px; font-size: 19px; color: var(--navy); }
  .feature p { margin: 0; color: var(--text-2); font-size: 16px; }
  @media (max-width: 900px) { .features { grid-template-columns: repeat(2, 1fr); } }
  @media (max-width: 600px) { .features { grid-template-columns: 1fr; } }

  /* Gallery */
  .gallery {
    display: grid; grid-auto-flow: column; grid-auto-columns: 230px; gap: 26px;
    overflow-x: auto; padding: 10px 20px 34px; scroll-snap-type: x mandatory;
    scrollbar-width: thin; scrollbar-color: var(--peach-border) transparent;
  }
  .gallery figure { margin: 0; scroll-snap-align: center; }
  .gallery figcaption { text-align: center; margin-top: 16px; font-weight: 600; color: var(--navy); font-size: 15px; }
  .gallery figcaption small { display: block; font-weight: 400; color: var(--text-2); font-size: 14px; }
  @media (min-width: 1180px) { .gallery { justify-content: start; } }
  .gallery-hint { text-align: center; color: var(--muted); font-size: 14px; margin-top: -10px; }

  /* Pricing */
  .plans { display: grid; grid-template-columns: 1fr 1fr; gap: 24px; max-width: 860px; margin: 0 auto; }
  .plan { background: var(--white); border-radius: var(--radius); padding: 32px; border: 1px solid rgba(28, 42, 85, 0.08); }
  .plan.premium { background: var(--navy); color: var(--white); border: 0; position: relative; }
  .plan.premium h3, .plan.premium .price { color: var(--white); }
  .plan .tag {
    position: absolute; top: -13px; right: 24px; background: var(--orange); color: var(--white);
    font-size: 13px; font-weight: 700; padding: 5px 14px; border-radius: 999px;
  }
  .plan h3 { margin: 0 0 6px; font-size: 22px; color: var(--navy); }
  .price { font-size: 32px; font-weight: 800; color: var(--navy); margin: 6px 0 4px; }
  .price small { font-size: 16px; font-weight: 500; opacity: .75; }
  .plan .sub { margin: 0 0 20px; font-size: 15px; color: var(--text-2); }
  .plan.premium .sub { color: rgba(255,255,255,.72); }
  .plan ul { list-style: none; padding: 0; margin: 0; }
  .plan li { padding: 8px 0 8px 30px; position: relative; font-size: 16px; }
  .plan li::before {
    content: ""; position: absolute; left: 0; top: 13px; width: 18px; height: 18px; border-radius: 50%;
    background: var(--peach) url("data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' viewBox='0 0 24 24' fill='none' stroke='%23D9652A' stroke-width='3.5' stroke-linecap='round' stroke-linejoin='round'%3E%3Cpath d='M5 12l5 5L20 7'/%3E%3C/svg%3E") center / 12px no-repeat;
  }
  .plan.premium li::before { background-color: var(--orange); background-image: url("data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' viewBox='0 0 24 24' fill='none' stroke='white' stroke-width='3.5' stroke-linecap='round' stroke-linejoin='round'%3E%3Cpath d='M5 12l5 5L20 7'/%3E%3C/svg%3E"); }
  @media (max-width: 720px) { .plans { grid-template-columns: 1fr; } }

  /* FAQ */
  .faq { max-width: 760px; margin: 0 auto; }
  details { background: var(--white); border-radius: 16px; padding: 18px 22px; margin-bottom: 12px; border: 1px solid rgba(28, 42, 85, 0.06); }
  summary { cursor: pointer; font-weight: 700; color: var(--navy); font-size: 17px; list-style: none; position: relative; padding-right: 28px; }
  summary::-webkit-details-marker { display: none; }
  summary::after { content: "+"; position: absolute; right: 0; top: -2px; font-size: 24px; color: var(--orange); font-weight: 400; }
  details[open] summary::after { content: "–"; }
  details p { margin: 12px 0 0; color: var(--text-2); }

  /* Final CTA */
  .final { background: var(--peach); border-top: 1px solid var(--peach-border); text-align: center; }
  .final p { color: var(--text-2); font-size: 18px; max-width: 560px; margin: 0 auto 28px; }

  footer { background: var(--navy); color: rgba(255,255,255,.72); padding: 36px 0; font-size: 14px; }
  .foot { display: flex; justify-content: space-between; align-items: center; gap: 18px; flex-wrap: wrap; }
  footer a { color: var(--white); text-decoration: none; margin-left: 20px; }
  footer a:first-child { margin-left: 0; }
  footer a:hover { text-decoration: underline; }
</style>
</head>
<body>

<header>
  <div class="wrap nav">
    <a class="brand" href="#top"><img src="images/icon.svg" alt="" width="36" height="36">ReadAlarm</a>
    <nav class="nav-links">
      <a href="#how">How it works</a>
      <a href="#features">Features</a>
      <a href="#screens">Screenshots</a>
      <a href="#pricing">Pricing</a>
      <a class="btn small" href="#download">Get the app</a>
    </nav>
  </div>
</header>

<main id="top">

  <!-- Hero -->
  <section class="hero">
    <div class="wrap hero-grid">
      <div>
        <span class="eyebrow">Alarm clock + audiobook reader</span>
        <h1>Wake up to <span>your book.</span></h1>
        <p class="lead">ReadAlarm is an Android alarm that reads your own books out loud. Choose a PDF or EPUB, set a time, and each morning it picks up right where you stopped. A few pages a day add up to whole books.</p>
        <div class="cta-row">
          <a class="btn" href="#download">Get ReadAlarm for Android</a>
          <a class="btn ghost" href="#how">See how it works</a>
        </div>
        <p class="note">Free to use · Upgrade to Premium any time</p>
      </div>
      <div class="hero-phones" aria-hidden="true">
        <div class="phone back"><img src="images/home.webp" alt="" width="540" height="1200"></div>
        <div class="phone front"><img src="images/now_playing.webp" alt="" width="540" height="1200"></div>
      </div>
    </div>
  </section>

  <!-- How it works -->
  <section id="how">
    <div class="wrap">
      <div class="section-head">
        <h2>Reading, built into your routine</h2>
        <p>No new habit to remember. Your alarm already goes off every morning, so let it read to you.</p>
      </div>
      <div class="steps">
        <div class="step">
          <h3>Add a book</h3>
          <p>Import any PDF or EPUB from your phone. ReadAlarm pulls out the text and keeps it ready, even offline.</p>
        </div>
        <div class="step">
          <h3>Set your alarm</h3>
          <p>Pick a time, the days of the week, a book and how long you want to listen: 15, 30 or 60 minutes.</p>
        </div>
        <div class="step">
          <h3>Wake up and listen</h3>
          <p>When the alarm rings, ReadAlarm reads aloud from your last page. Pause, skip or stop from the lock screen.</p>
        </div>
      </div>
    </div>
  </section>

  <!-- Features -->
  <section id="features" class="features-bg">
    <div class="wrap">
      <div class="section-head">
        <h2>Everything you need to read more</h2>
        <p>Designed for busy people who want to finish more books without finding extra time.</p>
      </div>
      <div class="features">
        <div class="feature">
          <div class="ico"><svg viewBox="0 0 24 24"><circle cx="12" cy="13" r="8"/><path d="M12 9v4l2 2M5 3L2 6M22 6l-3-3"/></svg></div>
          <h3>An alarm that reads</h3>
          <p>Your alarm rings, then your book starts playing in a clear, natural voice. Snooze if you need to.</p>
        </div>
        <div class="feature">
          <div class="ico"><svg viewBox="0 0 24 24"><path d="M4 19.5A2.5 2.5 0 0 1 6.5 17H20V3H6.5A2.5 2.5 0 0 0 4 5.5v14z"/><path d="M6.5 17A2.5 2.5 0 0 0 4 19.5 2.5 2.5 0 0 0 6.5 22H20v-5"/></svg></div>
          <h3>Your own books</h3>
          <p>Bring the PDFs and EPUBs you already have. No store, no extra purchase, no account needed.</p>
        </div>
        <div class="feature">
          <div class="ico"><svg viewBox="0 0 24 24"><path d="M19 21l-7-5-7 5V5a2 2 0 0 1 2-2h10a2 2 0 0 1 2 2z"/></svg></div>
          <h3>Picks up where you stopped</h3>
          <p>ReadAlarm remembers your place in every book, so each session carries straight on.</p>
        </div>
        <div class="feature">
          <div class="ico"><svg viewBox="0 0 24 24"><path d="M11 5L6 9H2v6h4l5 4V5z"/><path d="M15.5 8.5a5 5 0 0 1 0 7M19 5a10 10 0 0 1 0 14"/></svg></div>
          <h3>Voice, speed and pitch</h3>
          <p>Choose the voice you like and set the reading speed that suits you, from slow and calm to brisk.</p>
        </div>
        <div class="feature">
          <div class="ico"><svg viewBox="0 0 24 24"><path d="M3 3v18h18"/><path d="M7 15l4-4 3 3 5-6"/></svg></div>
          <h3>Streaks and stats</h3>
          <p>See your minutes for the week, keep your daily streak going and track every book you finish.</p>
        </div>
        <div class="feature">
          <div class="ico"><svg viewBox="0 0 24 24"><path d="M12 22s8-4 8-10V5l-8-3-8 3v7c0 6 8 10 8 10z"/><path d="M9 12l2 2 4-4"/></svg></div>
          <h3>Built to ring</h3>
          <p>Several layers of backup make sure your alarm goes off, even on phones that are strict about closing apps in the background.</p>
        </div>
      </div>
    </div>
  </section>

  <!-- Screenshots -->
  <section id="screens">
    <div class="wrap">
      <div class="section-head">
        <h2>Take a look inside</h2>
        <p>A calm, simple app that gets out of your way.</p>
      </div>
    </div>
    <div class="wrap">
      <div class="gallery" tabindex="0" aria-label="App screenshots">
        <figure>
          <div class="phone"><img src="images/onboarding_welcome.webp" alt="ReadAlarm welcome screen: Wake up to your book" width="540" height="1200" loading="lazy"></div>
          <figcaption>Welcome<small>Set up in under a minute</small></figcaption>
        </figure>
        <figure>
          <div class="phone"><img src="images/home.webp" alt="Home screen showing the next reading alarm" width="540" height="1200" loading="lazy"></div>
          <figcaption>Your alarms<small>See what's next at a glance</small></figcaption>
        </figure>
        <figure>
          <div class="phone"><img src="images/set_alarm.webp" alt="Edit alarm screen with time, days, book and session length" width="540" height="1200" loading="lazy"></div>
          <figcaption>Set an alarm<small>Time, days, book and length</small></figcaption>
        </figure>
        <figure>
          <div class="phone"><img src="images/reading_reminder.webp" alt="Alarm ringing with the book ready to read" width="540" height="1200" loading="lazy"></div>
          <figcaption>Time to read<small>The alarm that opens your book</small></figcaption>
        </figure>
        <figure>
          <div class="phone"><img src="images/now_playing.webp" alt="Reading session player with pause and skip controls" width="540" height="1200" loading="lazy"></div>
          <figcaption>Listening<small>Pause, skip and adjust speed</small></figcaption>
        </figure>
        <figure>
          <div class="phone"><img src="images/library.webp" alt="Library of imported books with progress" width="540" height="1200" loading="lazy"></div>
          <figcaption>Library<small>Your PDFs and EPUBs</small></figcaption>
        </figure>
        <figure>
          <div class="phone"><img src="images/stats.webp" alt="Stats screen with weekly minutes and streak" width="540" height="1200" loading="lazy"></div>
          <figcaption>Stats<small>Minutes, streaks and history</small></figcaption>
        </figure>
        <figure>
          <div class="phone"><img src="images/session_complete.webp" alt="Session complete summary" width="540" height="1200" loading="lazy"></div>
          <figcaption>Session complete<small>Another few pages done</small></figcaption>
        </figure>
      </div>
      <p class="gallery-hint">Swipe or scroll to see more →</p>
    </div>
  </section>

  <!-- Pricing -->
  <section id="pricing" class="features-bg">
    <div class="wrap">
      <div class="section-head">
        <h2>Start free, upgrade when you're ready</h2>
        <p>The free plan gives you a daily reading habit. Premium removes every limit.</p>
      </div>
      <div class="plans">
        <div class="plan">
          <h3>Free</h3>
          <div class="price">₦0</div>
          <p class="sub">Everything you need to get started</p>
          <ul>
            <li>1 reading alarm</li>
            <li>Up to 3 books</li>
            <li>15 minutes of reading a day</li>
            <li>Streaks and the last 7 days of stats</li>
            <li>Supported by ads</li>
          </ul>
        </div>
        <div class="plan premium">
          <span class="tag">No limits</span>
          <h3>Premium</h3>
          <div class="price">₦1,500 <small>/ month</small></div>
          <p class="sub">or ₦12,000 a year, the best value</p>
          <ul>
            <li>Unlimited alarms and books</li>
            <li>Unlimited reading every day</li>
            <li>Sessions up to 60 minutes</li>
            <li>Every voice, plus pitch control</li>
            <li>Full reading history</li>
            <li>No ads, anywhere</li>
          </ul>
        </div>
      </div>
    </div>
  </section>

  <!-- FAQ -->
  <section id="faq">
    <div class="wrap">
      <div class="section-head">
        <h2>Questions</h2>
      </div>
      <div class="faq">
        <details>
          <summary>Which books can I use?</summary>
          <p>Any PDF or EPUB file on your phone that contains text. Scanned books that are only pictures of pages can't be read aloud.</p>
        </details>
        <details>
          <summary>Do I need an internet connection?</summary>
          <p>No. Once a book is imported, ReadAlarm reads it using your phone's built-in text-to-speech voices, so it works offline.</p>
        </details>
        <details>
          <summary>Which phones does it work on?</summary>
          <p>Android phones running Android 7.0 or newer. On first launch ReadAlarm walks you through the few permissions it needs so alarms ring on time.</p>
        </details>
        <details>
          <summary>How does Premium work?</summary>
          <p>Premium is a monthly or yearly subscription handled by Google Play. You can cancel any time from your Play Store account, and you keep the free plan.</p>
        </details>
      </div>
    </div>
  </section>

  <!-- Final CTA -->
  <section id="download" class="final">
    <div class="wrap">
      <h2>Make tomorrow morning a reading morning</h2>
      <p>ReadAlarm is coming soon to Google Play. Check back here for the download link.</p>
      <a class="btn" href="mailto:hello@readalarm.net?subject=ReadAlarm%20launch">Tell me when it launches</a>
    </div>
  </section>

</main>

<footer>
  <div class="wrap foot">
    <div>© <span id="year"><?= date("Y") ?></span> ReadAlarm</div>
    <div>
      <a href="privacy.html">Privacy policy</a>
      <a href="terms.html">Terms of service</a>
      <a href="mailto:hello@readalarm.net">Contact</a>
    </div>
  </div>
</footer>

</body>
</html>
