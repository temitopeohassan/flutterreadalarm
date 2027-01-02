# ReadAlarm landing page

The readalarm.net home page: `index.php` (all CSS inline, no build step) and `images/`.

## Uploading

Replace `public_html/index.php` with this `index.php`, and upload `privacy.html`, `terms.html` and the `images/` folder into `public_html/` with cPanel File Manager. Leave `public_html/api/` alone; the app's push server lives there.

Browsers get the landing page. The app never calls this file: it only uses `/api/v1/`. A program that asks for JSON (`/?format=json`, or an `Accept: application/json` header) still gets the old `{"service": "ReadAlarm API", ...}` notice.

## Before going live

- `hello@readalarm.net` is used for "Contact" and "Tell me when it launches". Create that mailbox in cPanel, or change the address in `index.php`.
- `privacy.html` is the privacy policy. Upload it next to `index.php`; its address, https://readalarm.net/privacy.html, goes in Play Console under App content → Privacy policy. Update it if the app starts handling information differently.
- `terms.html` is the terms of service, linked from the footers. It names Nigerian law and a ₦5,000 liability cap; have both checked before launch.
- When the app is on Google Play, point the "Get ReadAlarm for Android" and "Get the app" buttons and the bottom section at the Play Store link.

## Screenshots

The images are resized WebP copies (540 px wide) of `screenshots/` at the repo root, which come from the app's screenshot tests. To replace one with a real phone capture:

    convert capture.png -resize 540x -quality 82 landing-page/images/home.webp
