# ReadAlarm landing page

The readalarm.net home page: `index.php` (all CSS inline, no build step) and `images/`.

## Uploading

Replace `public_html/index.php` with this `index.php`, and upload the `images/` folder into `public_html/` with cPanel File Manager. Leave `public_html/api/` alone; the app's push server lives there.

Browsers get the landing page. The app never calls this file: it only uses `/api/v1/`. A program that asks for JSON (`/?format=json`, or an `Accept: application/json` header) still gets the old `{"service": "ReadAlarm API", ...}` notice.

## Before going live

- `hello@readalarm.net` is used for "Contact" and "Tell me when it launches". Create that mailbox in cPanel, or change the address in `index.php`.
- The footer links to `privacy.html`. Google Play requires a privacy policy, so add that page next to `index.php`.
- When the app is on Google Play, point the "Get ReadAlarm for Android" and "Get the app" buttons and the bottom section at the Play Store link.

## Screenshots

The images are resized WebP copies (540 px wide) of `screenshots/` at the repo root, which come from the app's screenshot tests. To replace one with a real phone capture:

    convert capture.png -resize 540x -quality 82 landing-page/images/home.webp
