# ReadAlarm landing page

A single static page for readalarm.net: `index.html` (all CSS inline, no build step) and `images/`.

## Uploading

Upload `index.html` and the `images/` folder into `public_html/` with cPanel File Manager. Leave `public_html/api/` alone; the app's push server lives there.

If `public_html/` also has the API's `index.php` (it only prints a JSON message), the server may show that instead of the page. Rename it to `index.php.bak` or delete it. The app doesn't use it.

## Before going live

- `hello@readalarm.net` is used for "Contact" and "Tell me when it launches". Create that mailbox in cPanel, or change the address in `index.html`.
- The footer links to `privacy.html`. Google Play requires a privacy policy, so add that page next to `index.html`.
- When the app is on Google Play, point the "Get ReadAlarm for Android" and "Get the app" buttons and the bottom section at the Play Store link.

## Screenshots

The images are resized WebP copies (540 px wide) of `screenshots/` at the repo root, which come from the app's screenshot tests. To replace one with a real phone capture:

    convert capture.png -resize 540x -quality 82 landing-page/images/home.webp
