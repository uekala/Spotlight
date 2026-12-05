// Macht aus der aufgenommenen Einrichtungsseite (einrichtung.html aus aufnehmen.sh) ein Bild
// in Handy-Breite fürs README. Braucht Playwright mit Chromium.
//   node tools/bilder/einrichtung-foto.js bilder-aus/einrichtung.html docs/bilder/einrichtung-im-browser.png
const { chromium } = require('playwright');
const path = require('path');
(async () => {
  const [ein, aus] = process.argv.slice(2);
  const browser = await chromium.launch();
  const seite = await browser.newPage({ viewport: { width: 390, height: 844 }, deviceScaleFactor: 2 });
  await seite.goto('file://' + path.resolve(ein));
  await seite.screenshot({ path: aus, fullPage: false });
  await browser.close();
})();
