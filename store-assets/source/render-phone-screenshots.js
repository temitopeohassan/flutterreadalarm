const { chromium } = require('playwright');
const fs = require('fs');
const root = '/home/user/flutterreadalarm/';
const tpl = fs.readFileSync(root + 'store-assets/source/phone-screenshot.html', 'utf8');
const shots = [
  ['01_onboarding_welcome', 'phone-1-wake-up', 'Wake up to <em>your book</em>', 'An alarm clock that reads your books aloud'],
  ['13_home', 'phone-2-alarm', 'Set a <em>reading alarm</em>', 'Pick a time, the days and how long to listen'],
  ['14_library', 'phone-3-library', 'Bring <em>your own books</em>', 'Import any PDF or EPUB from your phone'],
];
(async () => {
  const b = await chromium.launch();
  const p = await b.newPage({ viewport: { width: 1080, height: 1920 }, deviceScaleFactor: 1 });
  for (const [src, out, title, sub] of shots) {
    const html = tpl.replace('TITLE', title).replace('SUB', sub).replace('SHOT', 'file://' + root + 'screenshots/' + src + '.png');
    fs.writeFileSync('/tmp/claude-0/s/538455522031/scratchpad/shot.html', html);
    await p.goto('file:///tmp/claude-0/s/538455522031/scratchpad/shot.html');
    await p.waitForLoadState('networkidle');
    await p.screenshot({ path: `/tmp/claude-0/s/538455522031/scratchpad/${out}.png` });
  }
  await b.close();
})();
