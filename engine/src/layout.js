(function nonquestLayout() {
  if (window.__nonquestLayout) return;
  const root = document.documentElement;
  if (!root) return;

  const MENU = 'data-nonquest-menu';
  const MARK = 'data-nonquest-quest';
  const QR = 'data-nonquest-qr';
  const FIND_MS = 40000;
  const CLAIM_MS = 300000;
  const CHECK_EVERY = 30;
  const HOLD_MS = 20000;
  const DRIFT_PX = 12;
  const LOGO = __LOGO__;
  let path = '';
  let railTap = false;
  let finding = 0;
  let claiming = 0;
  let holding = 0;

  const sheet = new CSSStyleSheet();
  sheet.replaceSync(__CSS__);
  document.adoptedStyleSheets = [...document.adoptedStyleSheets, sheet];

  const setMenu = (open) => root.toggleAttribute(MENU, open);
  const rail = () => document.querySelector('nav[class*="guilds_"]');

  function svg(name, attributes) {
    const node = document.createElementNS('http://www.w3.org/2000/svg', name);
    for (const [key, value] of Object.entries(attributes)) node.setAttribute(key, value);
    return node;
  }

  function createEntry() {
    const entry = document.createElement('div');
    entry.id = 'nonquest-entry';
    const button = document.createElement('button');
    button.type = 'button';
    button.setAttribute('aria-label', 'Open nonquest');
    const mark = svg('svg', { viewBox: '150 130 760 760', width: '32', height: '32', 'aria-hidden': 'true' });
    LOGO.forEach((part) => mark.append(svg('path', part)));
    button.append(mark);
    button.addEventListener('click', (event) => {
      event.stopPropagation();
      window.nonquestBridge?.postMessage(JSON.stringify({ type: 'open_panel' }));
    });
    entry.append(button);
    return entry;
  }

  function placeEntry() {
    if (document.getElementById('nonquest-entry')) return;
    const home = rail()?.querySelector('[data-list-item-id*="home"]');
    const scroller = home?.closest('[class*="scroller_"]');
    if (!scroller) return;
    let row = home;
    while (row.parentElement !== scroller) row = row.parentElement;
    row.after(createEntry());
  }

  // Discord offers passkeys here although WebView has none, because only its own app may use them. That link does nothing.
  // It is the only button that stands both by the password and by the QR code, which tells it apart in every language.
  function hideDeadPasskey() {
    if (window.PublicKeyCredential) return;
    const [main, code] = ['mainLoginContainer_', 'qrLogin_'].map((name) => [...document.querySelectorAll(`[class*="${name}"] button`)]);
    for (const button of main) {
      const twin = button.textContent && code.find((other) => other.textContent === button.textContent);
      if (twin) button.style.display = twin.style.display = 'none';
    }
  }

  // Discord hides its QR code on narrow screens. It is ready all the same.
  const showQr = (on) => root.toggleAttribute(QR, on);

  // A page with its own content closes the menu. Picking a server keeps it open, because its channels come next.
  function followPath() {
    if (location.pathname === path) return;
    path = location.pathname;
    if (path !== '/login') showQr(false);
    setMenu(/^\/channels\/@me\/?$/.test(path) || railTap);
    railTap = false;
  }

  document.addEventListener('click', (event) => {
    const target = event.target;
    if (!(target instanceof Element)) return;
    railTap = !!rail()?.contains(target);
    const frame = rail()?.parentElement?.parentElement;
    if (target === frame) setMenu(false);
    else if (!railTap && target.closest('a[href^="/"]') && rail()?.parentElement.contains(target)) setMenu(false);
  }, true);

  // Discord names a tile by its quest, and at times adds the section it stands in. Of several tiles, the one of the joined quests has the claim button.
  function questTile(id) {
    const tiles = [...document.querySelectorAll(`article[id="quest-tile-${id}"], article[id^="quest-tile-${id}-"]`)];
    return tiles.find((tile) => tile.id.endsWith('-in-progress')) || tiles[0] || null;
  }

  const mainButton = (tile) => tile.querySelector('button[class*="primary_"]:not([disabled])');

  const report = (id, step) => window.nonquestBridge?.postMessage(JSON.stringify({ type: 'claim', id, step }));

  // Brings the quest to the middle and marks Discord's own button. The user presses it, never this script.
  function showQuest(id) {
    if (!/^\d+$/.test(id)) return;
    clearInterval(finding);
    clearInterval(claiming);
    clearInterval(holding);
    document.querySelector(`[${MARK}]`)?.removeAttribute(MARK);
    const giveUpAt = Date.now() + FIND_MS;
    finding = setInterval(() => {
      const tile = questTile(id);
      const button = tile && mainButton(tile);
      if (button) {
        setMenu(false);
        center(tile, button);
      }
      if (!(button && canPress(button)) && Date.now() < giveUpAt) return;
      clearInterval(finding);
      if (button) markQuest(id, tile, button);
      else report(id, 'missing');
    }, 250);
  }

  // A tile that is taller than the screen would hide its button, so then the button goes to the middle.
  function center(tile, button) {
    const target = tile.getBoundingClientRect().height < window.innerHeight * 0.6 ? tile : button;
    target.scrollIntoView({ block: 'center', inline: 'center', behavior: 'instant' });
  }

  // Pictures above the quest load late and push it away. It is brought back until the user touches the page.
  function holdInPlace(tile, button) {
    clearInterval(holding);
    const stop = () => {
      clearInterval(holding);
      for (const name of ['touchstart', 'wheel', 'keydown']) document.removeEventListener(name, stop, true);
    };
    for (const name of ['touchstart', 'wheel', 'keydown']) document.addEventListener(name, stop, true);
    const giveUpAt = Date.now() + HOLD_MS;
    let place = button.getBoundingClientRect().top;
    holding = setInterval(() => {
      if (Date.now() > giveUpAt || !button.isConnected) return stop();
      if (Math.abs(button.getBoundingClientRect().top - place) <= DRIFT_PX) return;
      center(tile, button);
      place = button.getBoundingClientRect().top;
    }, 250);
  }

  // Discord's loading screen covers the page for a while after the quests are already there.
  function canPress(button) {
    const { left, top, width, height } = button.getBoundingClientRect();
    return button.contains(document.elementFromPoint(left + width / 2, top + height / 2));
  }

  // Discord covers the page with what was won. The way to the next reward puts that away. This is the only thing a script presses.
  function closeDialog() {
    document.querySelector('[role="dialog"][aria-modal="true"] [class*="closeButton_"] button')?.click();
  }

  function markQuest(id, tile, button) {
    tile.setAttribute(MARK, '');
    report(id, 'marked');
    holdInPlace(tile, button);
    const before = buttonState(id);
    button.addEventListener('click', () => {
      tile.removeAttribute(MARK);
      report(id, 'pressed');
      followClaim(id, before);
    }, { once: true });
  }

  function buttonState(id) {
    const tile = questTile(id);
    const button = tile && mainButton(tile);
    return button ? `${button.textContent} ${button.getAttribute('aria-busy') === 'true'}` : '';
  }

  // Discord's button is busy while a claim runs, and it says something else once the reward is through.
  // When it goes back to what it said before, nothing was claimed and the user may press it again.
  function followClaim(id, before) {
    clearInterval(claiming);
    const giveUpAt = Date.now() + CLAIM_MS;
    let last = before;
    let checks = 0;
    claiming = setInterval(() => {
      const engine = window.__nonquestEngine;
      const now = buttonState(id);
      const back = last !== before && now === before;
      const over = Date.now() > giveUpAt;
      const claimed = engine?.claimed(id);
      if (claimed || back || over) clearInterval(claiming);
      if (now !== last || ++checks % CHECK_EVERY === 0) engine?.sync();
      last = now;
      if (!claimed && (back || over)) showQuest(id);
    }, 500);
  }

  window.__nonquestLayout = { toggle: () => setMenu(!root.hasAttribute(MENU)), showQuest, closeDialog, showQr };
  setInterval(() => { placeEntry(); followPath(); if (path === '/login') hideDeadPasskey(); }, 250);
})();
