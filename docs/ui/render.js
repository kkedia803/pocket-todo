const { chromium } = require('playwright');
(async () => {
  const browser = await chromium.launch();
  const page = await browser.newPage({ deviceScaleFactor: 2, viewport: { width: 600, height: 600 } });
  for (const name of ['home', 'screens']) {
    await page.goto(`file://${__dirname}/${name}.html`);
    await page.screenshot({ path: `${__dirname}/${name}.png`, fullPage: true });
  }
  await browser.close();
})();
