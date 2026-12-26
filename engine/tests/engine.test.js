const { test } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const vm = require('node:vm');
const { OUTPUTS, outputPath } = require('../build');

const build = OUTPUTS['engine.js'];
const { normalizeQuest, normalizeQuests } = require('../src/quests');

const raw = (overrides = {}) => ({
  id: '123',
  config: {
    messages: { quest_name: 'Harbor', game_title: 'Harbor Kings', game_publisher: 'Harbor Inc' },
    assets: { game_tile: 'tile.png', hero: 'quests/9/hero.jpg', quest_bar_hero: 'bar.mp4', logotype: 'PLACEHOLDER', logotype_dark: 'logo.png' },
    rewards_config: { rewards: [{ type: 4, orb_quantity: 1200, premium_orb_quantity: 1440 }] },
    task_config_v2: { tasks: { WATCH_VIDEO: { target: 40 } } },
    expires_at: '2099-01-01T00:00:00Z'
  },
  user_status: { enrolled_at: '2026-01-01T00:00:00Z', progress: { WATCH_VIDEO: { value: 10 } } },
  ...overrides
});

function runPage({ path = '/channels/@me', user = { id: '42', username: 'tester' }, get, post = () => {}, changed = false, channels = [], sharing = true }) {
  const messages = [];
  const state = { user };
  const discord = { actions: [], shown: [], listeners: {} };
  const dispatcher = {
    async dispatch(action) {
      discord.actions.push(action);
      if (sharing) discord.shown = action.activity ? [action.activity] : [];
    },
    subscribe(name, run) { discord.listeners[name] = run; }
  };
  const users = { getCurrentUser: () => state.user, getUser() {}, _dispatcher: dispatcher };
  const api = { get, post, put() {}, patch() {}, del() {} };
  const modules = {
    trap: { get exports() { throw new Error('module trap'); } },
    guarded: { exports: { __proxyGuard: true, get, getCurrentUser() {}, getUser() {} } },
    superagent: { exports: { ...api, get: () => assert.fail('wrong client'), Request() {}, agent() {} } },
    users: { exports: { A: users } },
    api: { exports: { Bo: api } },
    presence: { exports: { A: { getLocalPresence: () => ({ activities: discord.shown }) } } },
    channels: { exports: { A: { getSortedPrivateChannels: () => channels } } }
  };
  const window = {
    nonquestBridge: { postMessage: (value) => messages.push(JSON.parse(value)) },
    webpackChunkdiscord_app: { push: ([, , run]) => { for (const c of changed ? [{}] : [{}, modules, { decoy: { exports: {} } }]) run({ c }); }, pop() {} }
  };
  const timers = [];
  const page = { now: 0, location: { pathname: path }, get next() { return timers.at(-1) || null; }, timers, state };
  const clock = class extends Date { static now() { return page.now; } };
  const context = vm.createContext({ window, location: page.location, setTimeout: (run) => { timers.push(run); }, Date: clock, JSON, BigInt });
  vm.runInContext(build(), context);
  return { messages, page, discord, engine: window.__nonquestEngine };
}

const settle = () => new Promise((resolve) => setTimeout(resolve, 5));

test('built assets match the source', () => {
  for (const [name, make] of Object.entries(OUTPUTS)) assert.equal(fs.readFileSync(outputPath(name), 'utf8').replace(/\r\n/g, '\n'), make());
});

test('normalizes a quest', () => {
  assert.deepEqual(normalizeQuest(raw()), {
    id: '123', name: 'Harbor', game: 'Harbor Kings', rewardKinds: ['orbs'], reward: '', rewardImage: '', decoration: '', orbs: 1200, premiumOrbs: 1440,
    image: 'https://cdn.discordapp.com/quests/123/tile.png?format=webp&width=160&height=160',
    cover: 'https://cdn.discordapp.com/quests/9/hero.jpg?format=webp&width=960&height=540',
    hero: 'https://cdn.discordapp.com/quests/9/hero.jpg?format=webp&width=1320&height=370',
    logo: 'https://cdn.discordapp.com/quests/123/logo.png?format=webp&quality=lossless&width=480', publisher: 'Harbor Inc',
    task: 'WATCH_VIDEO', appId: '', target: 40, progress: 10, startsAt: 0, enrolledAt: Date.parse('2026-01-01T00:00:00Z'), expiresAt: Date.parse('2099-01-01T00:00:00Z'), claimUntil: 0, claimedAt: 0,
    enrolled: true, completed: false, claimed: false
  });
});

test('names the application of a quest', () => {
  const tasks = { ACHIEVEMENT_IN_ACTIVITY: { target: 5, applications: [{ id: '222' }] } };
  const config = { ...raw().config, application: { id: '111' } };
  assert.equal(normalizeQuest(raw({ config })).appId, '111');
  assert.equal(normalizeQuest(raw({ config: { ...config, task_config_v2: { tasks } } })).appId, '222');
});

test('reads deadlines and the progress of a console', () => {
  const quest = normalizeQuest(raw({
    config: {
      ...raw().config,
      rewards_config: { rewards_expire_at: '2099-02-01T00:00:00Z', rewards: [] },
      task_config_v2: { tasks: { PLAY_ON_DESKTOP: { target: 900 }, PLAY_ON_XBOX: { target: 900 }, PLAY_ON_PLAYSTATION: { target: 900 } } }
    },
    user_status: { claimed_at: '2026-02-01T00:00:00Z', progress: { PLAY_ON_DESKTOP: { value: 0 }, PLAY_ON_PLAYSTATION: { value: 300 } } }
  }));
  assert.deepEqual([quest.task, quest.target, quest.progress], ['PLAY_ON_DESKTOP', 900, 300]);
  assert.equal(quest.claimUntil, Date.parse('2099-02-01T00:00:00Z'));
  assert.equal(quest.claimedAt, Date.parse('2026-02-01T00:00:00Z'));
});

test('a refresh during a refresh is not lost', async () => {
  let status = {};
  const { messages, engine } = runPage({ get: async ({ url }) => ({ body: url === '/quests/@me' ? { quests: [raw({ user_status: status })] } : {} }) });
  status = { claimed_at: '2026-01-01T00:00:00Z' };
  engine.sync();
  await settle();
  await settle();
  assert.equal(messages.filter((message) => message.type === 'quests').length, 2);
  assert.equal(engine.claimed('123'), true);
  assert.equal(engine.claimed('999'), false);
});

test('a sign out after the first read is reported', async () => {
  const { messages, page, engine } = runPage({ get: async ({ url }) => ({ body: url === '/quests/@me' ? { quests: [] } : {} }) });
  await settle();
  page.state.user = null;
  page.location.pathname = '/login';
  engine.sync();
  engine.sync();
  assert.deepEqual(messages.slice(-1), [{ type: 'session', state: 'signed_out' }]);
  assert.equal(messages.filter((message) => message.state === 'signed_out').length, 1);
});

test('a request that never ends does not block the next refresh', async () => {
  let hang = true;
  const { messages, page, engine } = runPage({ get: ({ url }) => (hang ? new Promise(() => {}) : Promise.resolve({ body: url === '/quests/@me' ? { quests: [] } : {} })) });
  page.next();
  await settle();
  assert.deepEqual(messages.at(-1), { type: 'error', status: 0 });
  hang = false;
  engine.sync();
  await settle();
  assert.equal(messages.at(-1).type, 'quests');
});

test('drops malformed quests and rejects a malformed response', () => {
  assert.equal(normalizeQuests({ quests: [null, {}, raw({ id: '../x' }), raw()] }).length, 1);
  assert.equal(normalizeQuests({ message: 'nope' }), null);
});

test('reports a signed out page without looking for modules', () => {
  const { messages } = runPage({ path: '/login', get: () => assert.fail('must not request') });
  assert.deepEqual(messages, [{ type: 'session', state: 'signed_out' }]);
});

test('reports signed_out when a signed-in page navigates to /login', async () => {
  const { messages, page } = runPage({ get: async ({ url }) => (url === '/quests/@me' ? { body: { quests: [] } } : { body: { balance: 0 } }) });
  await settle();
  assert.equal(messages[0].state, 'signed_in');
  page.location.pathname = '/login';
  const watch = page.timers[0];
  watch();
  const pollNext = page.timers.at(-1);
  pollNext();
  assert.equal(messages.filter((m) => m.state === 'signed_out').length, 1);
});

test('reads the account and quests once signed in', async () => {
  const { messages } = runPage({ get: async ({ url }) => (url === '/quests/@me' ? { body: { quests: [raw()], quest_enrollment_blocked_until: '2099-01-01T00:00:00Z' } } : { body: { balance: 68300 } }) });
  await settle();
  assert.equal(messages[0].state, 'signed_in');
  assert.equal(messages[1].quests.length, 1);
  assert.equal(messages[1].orbs, 68300);
  assert.equal(messages[1].enrollBlockedUntil, Date.parse('2099-01-01T00:00:00Z'));
  assert.doesNotMatch(JSON.stringify(messages), /token/i);
});

test('reports the status of a failed request', async () => {
  const { messages } = runPage({ get: async () => { throw { status: 429 }; } });
  await settle();
  assert.deepEqual(messages.at(-1), { type: 'error', status: 429 });
});

test('a slow sign in does not count as an unsupported page', async () => {
  const { messages, page } = runPage({ path: '/login', user: null, get: async () => ({ body: { quests: [] } }) });
  page.now = 600000;
  page.next();
  page.location.pathname = '/channels/@me';
  page.next();
  assert.ok(messages.every((message) => message.state === 'signed_out'));
  page.state.user = { id: '42', username: 'tester' };
  page.next();
  await settle();
  assert.deepEqual(messages.slice(-2).map((message) => message.type), ['session', 'quests']);
});

test('a slow or missing connection is not called an unsupported page', async () => {
  const { messages, page } = runPage({ user: null, get: async () => ({ body: { quests: [] } }) });
  page.now = 25000;
  page.next();
  assert.equal(messages.at(-1).state, 'waiting');
  page.now = 200000;
  page.next();
  assert.equal(messages.at(-1).state, 'waiting');
  page.state.user = { id: '42', username: 'tester' };
  page.next();
  await settle();
  assert.equal(messages.filter((message) => message.type === 'session').at(-1).state, 'signed_in');
});

test('reports an unsupported page after waiting', () => {
  const { messages, page } = runPage({ changed: true, get: async () => ({}) });
  page.now = 90001;
  page.next();
  assert.equal(messages.at(-1).state, 'unsupported');
});

test('names a decoration and keeps its picture', () => {
  const quest = normalizeQuest(raw({ config: { ...raw().config, rewards_config: { rewards: [{ type: 3, asset: 'quests/1/deco.png', messages: { name: 'Avatar Decoration' } }] } } }));
  assert.equal(quest.reward, 'Avatar Decoration');
  assert.deepEqual(quest.rewardKinds, ['decoration']);
  assert.equal(quest.orbs, 0);
  assert.match(quest.rewardImage, /^https:\/\/cdn\.discordapp\.com\/quests\/1\/deco\.png\?/);
});

test('sends one quest request per call and answers with one reply', async () => {
  const posts = [];
  const answers = [
    { status: 200, body: { completed_at: null, progress: { WATCH_VIDEO: { value: 15 } } } },
    { status: 200, body: { user_status: { completed_at: '2026-01-01T00:00:00Z' } } }
  ];
  const { messages, engine } = runPage({
    get: async () => ({ body: { quests: [raw()] } }),
    post: async (request) => { posts.push(request); if (answers.length) return answers.shift(); throw { status: 400, body: { captcha_key: ['x'], message: 'Captcha', retry_after: 2.2 } }; }
  });
  await settle();
  await settle();
  assert.equal(engine.call(1, 'watch', '123', { timestamp: 15 }), true);
  await settle();
  assert.equal(engine.call(2, 'watch', '123', { timestamp: 20 }), true);
  await settle();
  assert.equal(engine.call(3, 'enroll', '123', {}), true);
  await settle();
  assert.equal(engine.call(4, 'watch', '999', {}), false);
  assert.equal(engine.call(4, 'claim', '123', {}), false);
  assert.equal(engine.call(5, 'toString', '123', {}) === true, false);
  assert.deepEqual(posts.map((post) => post.url), ['/quests/123/video-progress', '/quests/123/video-progress', '/quests/123/enroll']);
  assert.equal(posts[1].body.timestamp, 20);
  const replies = messages.filter((message) => message.type === 'reply');
  assert.deepEqual(replies.map(({ request, value, completed, captcha, retryAfter }) => [request, value, completed, captcha, retryAfter]), [
    [1, 15, false, false, 0], [2, 0, true, false, 0], [3, 0, false, true, 3]
  ]);
});

test('a heartbeat names the game or a channel, whichever the task needs', async () => {
  const posts = [];
  const task = (id, name) => raw({ id, config: { ...raw().config, application: { id: '555' }, task_config_v2: { tasks: { [name]: { target: 900 } } } }, user_status: {} });
  const quests = [task('1', 'PLAY_ON_DESKTOP'), task('2', 'PLAY_ACTIVITY'), task('3', 'STREAM_ON_DESKTOP')];
  const options = {
    get: async () => ({ body: { quests } }),
    post: async (request) => { posts.push(request); return { status: 200, body: { progress: { PLAY_ACTIVITY: { value: 20 } } } }; }
  };
  const { messages, engine } = runPage({ ...options, channels: [{ id: '777' }] });
  await settle();
  await settle();
  for (const [number, id] of ['1', '2', '3'].entries()) assert.equal(engine.call(number, 'beat', id, { terminal: number === 2 }), true);
  await settle();
  assert.deepEqual(JSON.parse(JSON.stringify(posts)), [
    { url: '/quests/1/heartbeat', body: { stream_key: posts[0].body.stream_key, application_id: '555', terminal: false } },
    { url: '/quests/2/heartbeat', body: { stream_key: 'call:777:42', application_id: '555', terminal: false } },
    { url: '/quests/3/heartbeat', body: { stream_key: posts[2].body.stream_key, application_id: '555', terminal: true } }
  ]);
  assert.match(posts[0].body.stream_key, /^call:\d{4,5}:42$/);
  assert.match(posts[2].body.stream_key, /^call:\d{4,5}:42$/);
  assert.equal(messages.filter((message) => message.type === 'reply')[1].value, 20);

  const alone = runPage(options);
  await settle();
  await settle();
  assert.equal(alone.engine.call(9, 'beat', '2', { terminal: false }), true);
  assert.equal(alone.messages.at(-1).status, 404);
  assert.equal(posts.length, 3);
});

test('the page script marks Discord\'s claim button but never presses it', () => {
  assert.doesNotMatch(OUTPUTS['layout.js']() + OUTPUTS['engine.js'](), /dispatchEvent|claim-reward/);
  assert.doesNotMatch(OUTPUTS['engine.js'](), /\.click\(/);
  assert.equal(OUTPUTS['layout.js']().split('.click(').length, 2);
  const { page, showQuest, closeDialog } = runLayout([{ id: 'quest-tile-123', top: 1500 }]);
  page.dialog = true;
  for (let i = 0; i < 3; i++) {
    closeDialog();
    showQuest('123');
    page.tick(60);
  }
  assert.equal(page.tiles[0].button.clicks, 0);
});

test('the next reward closes only the dialog of Discord', () => {
  const { page, closeDialog } = runLayout([{ id: 'quest-tile-123', top: 900 }]);
  closeDialog();
  assert.equal(page.closed, 0);
  page.dialog = true;
  closeDialog();
  assert.equal(page.closed, 1);
  assert.equal(page.tiles[0].button.clicks, 0);
});

function runLayout(tiles) {
  const messages = [];
  const listeners = {};
  const timers = new Map();
  const clock = class extends Date { static now() { return page.now; } };
  const matches = (tile, selector) => selector.split(',').some((part) => {
    const [, how, value] = part.match(/^\s*article\[id(\^?)="([^"]+)"\]$/) || [];
    return value && (how ? tile.id.startsWith(value) : tile.id === value);
  });
  const make = ({ id, top, height = 280 }) => {
    const button = { textContent: 'Claim Reward', isConnected: true, clicks: 0, click() { button.clicks++; }, getAttribute: () => null, contains: (other) => other === button, addEventListener() {}, getBoundingClientRect: () => ({ left: 0, top: tile.top + height - 50, width: 100, height: 40 }) };
    const scroll = (target) => (options) => { assert.equal(options.block, 'center'); page.scrolled.push(target); tile.top = 200; };
    const tile = { id, top, attributes: new Set(), querySelector: () => button, setAttribute: (name) => tile.attributes.add(name), removeAttribute: (name) => tile.attributes.delete(name), getBoundingClientRect: () => ({ height }), scrollIntoView: scroll('tile') };
    button.scrollIntoView = scroll('button');
    return Object.assign(tile, { button });
  };
  const all = tiles.map(make);
  const document = {
    documentElement: { toggleAttribute() {}, hasAttribute: () => false }, adoptedStyleSheets: [],
    addEventListener(name, run) { listeners[name] = run; }, removeEventListener(name) { delete listeners[name]; },
    querySelector: (selector) => /closeButton_/.test(selector) && page.dialog ? { click() { page.closed++; } } : null, getElementById: () => null, elementFromPoint: () => all.find((tile) => tile.top === 200)?.button,
    querySelectorAll: (selector) => all.filter((tile) => matches(tile, selector))
  };
  const page = { now: 0, closed: 0, dialog: false, tiles: all, messages, listeners, scrolled: [], tick(times = 1) { for (let i = 0; i < times; i++) { page.now += 250; [...timers.values()].forEach((run) => run()); } } };
  let count = 0;
  const window = { innerHeight: 650, nonquestBridge: { postMessage: (value) => messages.push(JSON.parse(value)) } };
  vm.runInNewContext(OUTPUTS['layout.js'](), {
    window, document, location: { pathname: '/quest-home' }, Date: clock, JSON, Element: class {}, CSSStyleSheet: class { replaceSync() {} },
    setInterval: (run) => { timers.set(++count, run); return count; }, clearInterval: (id) => timers.delete(id)
  });
  return { page, ...window.__nonquestLayout };
}

test('finds a quest by the plain name of its tile and prefers the joined one', () => {
  const plain = runLayout([{ id: 'quest-tile-1234', top: 900 }, { id: 'quest-tile-123', top: 1500 }]);
  plain.showQuest('123');
  plain.page.tick();
  assert.deepEqual(plain.page.messages, [{ type: 'claim', id: '123', step: 'marked' }]);
  assert.deepEqual(plain.page.tiles.map((tile) => tile.attributes.size), [0, 1]);
  const sections = runLayout([{ id: 'quest-tile-123-all', top: 900 }, { id: 'quest-tile-123-in-progress', top: 1500 }]);
  sections.showQuest('123');
  sections.page.tick();
  assert.deepEqual(sections.page.tiles.map((tile) => tile.attributes.size), [0, 1]);
});

test('keeps the marked quest in the middle until the user touches the page', () => {
  const { page, showQuest } = runLayout([{ id: 'quest-tile-123', top: 1500 }]);
  showQuest('123');
  page.tick();
  page.tiles[0].top = 640;
  page.tick(2);
  assert.equal(page.tiles[0].top, 200);
  page.listeners.touchstart();
  page.tiles[0].top = 640;
  page.tick(4);
  assert.equal(page.tiles[0].top, 640);
  showQuest('123');
  page.tick(2);
  assert.equal(page.tiles[0].top, 200);
});

test('centers the button when the tile is taller than the screen', () => {
  const { page, showQuest } = runLayout([{ id: 'quest-tile-123', top: 1500, height: 600 }]);
  showQuest('123');
  page.tick();
  assert.deepEqual(page.scrolled, ['button']);
});

test('sends the picture and decoration Discord shows for the account', async () => {
  const session = async (extra) => {
    const { messages } = runPage({ user: { id: '175928847299117063', username: 'tester', ...extra }, get: async () => ({ body: { quests: [] } }) });
    await settle();
    return messages[0];
  };
  const own = await session({ avatar: 'a_1f', avatarDecorationData: { asset: 'a_2c' } });
  assert.equal(own.avatar, 'https://cdn.discordapp.com/avatars/175928847299117063/a_1f.webp?size=256');
  assert.equal(own.decoration, 'https://cdn.discordapp.com/avatar-decoration-presets/a_2c.webp?size=320&animated=true');
  const plain = await session({ avatar: null, avatarDecorationData: null });
  assert.equal(plain.avatar, `https://cdn.discordapp.com/embed/avatars/${41944705796n % 6n}.png`);
  assert.equal(plain.decoration, '');
  const odd = await session({ avatar: '../x', avatarDecorationData: { asset: '../y' } });
  assert.match(odd.avatar, /embed\/avatars\/\d\.png$/);
  assert.equal(odd.decoration, '');
});

const wantedStatus = (extra = {}) => ({ applicationId: '123456789012345678', type: 0, name: 'Harbor Kings', details: 'Chapter 2', state: 'x', start: 1000, ...extra });
const plain = (value) => JSON.parse(JSON.stringify(value));
const statusPage = async (options = {}) => {
  const page = runPage({ get: async () => ({ body: { quests: [] } }), ...options });
  await settle();
  return page;
};

test('shows a status through Discord\'s own activities and takes it away again', async () => {
  const { messages, discord, engine } = await statusPage();
  assert.equal(engine.status(wantedStatus({ buttons: [{ label: 'Open', url: 'https://example.com/a' }, { label: 'More', url: 'https://example.com/b' }] })), true);
  await settle();
  assert.deepEqual(plain(discord.actions), [{
    type: 'LOCAL_ACTIVITY_UPDATE', socketId: 'nonquest', applicationId: '123456789012345678',
    activity: {
      application_id: '123456789012345678', type: 0, name: 'Harbor Kings', details: 'Chapter 2', state: 'x\u200b', timestamps: { start: 1000 },
      buttons: ['Open', 'More'], metadata: { button_urls: ['https://example.com/a', 'https://example.com/b'] }
    }
  }]);
  assert.deepEqual(messages.at(-1), { type: 'status', state: 'shown', imageRefused: false });
  assert.equal(engine.status(null), true);
  assert.equal(discord.actions.at(-1).activity, null);
  engine.status(null);
  assert.equal(discord.actions.length, 2);
});

test('a status waits for the sign in and refuses what Discord cannot take', async () => {
  const out = runPage({ user: null, get: async () => ({}) });
  assert.equal(out.engine.status(wantedStatus()), false);
  assert.equal(out.engine.status(null), true);
  const { messages, discord, engine } = await statusPage();
  for (const wrong of [{ applicationId: 'abc' }, { type: 1 }, { name: ' ' }]) {
    engine.status(wantedStatus(wrong));
    assert.equal(messages.at(-1).state, 'failed');
  }
  assert.equal(discord.actions.length, 0);
});

test('says when Discord keeps the status hidden', async () => {
  const { messages, engine } = await statusPage({ sharing: false });
  engine.status(wantedStatus());
  await settle();
  assert.equal(messages.at(-1).state, 'hidden');
});

test('gives Discord the address of a picture once and goes on without a refused one', async () => {
  const posts = [];
  const post = async (request) => {
    posts.push(plain(request));
    if (request.body.urls[0].includes('bad')) throw { status: 400 };
    return { body: [{ url: request.body.urls[0], external_asset_path: 'external/abc/https/example.com/a.png' }] };
  };
  const { messages, discord, engine } = await statusPage({ post });
  for (const state of ['one', 'two']) {
    engine.status(wantedStatus({ image: 'https://example.com/a.png', imageText: 'Cover', state }));
    await settle();
  }
  assert.deepEqual(posts, [{ url: '/applications/123456789012345678/external-assets', body: { urls: ['https://example.com/a.png'] } }]);
  assert.deepEqual(plain(discord.shown[0].assets), { large_image: 'mp:external/abc/https/example.com/a.png', large_text: 'Cover' });
  engine.status(wantedStatus({ image: 'https://example.com/bad.png' }));
  await settle();
  assert.equal(discord.shown[0].assets, undefined);
  assert.deepEqual(messages.at(-1), { type: 'status', state: 'shown', imageRefused: true });
});

test('a slow picture never brings back an old status', async () => {
  let answer;
  const { discord, engine } = await statusPage({ post: () => new Promise((resolve) => { answer = resolve; }) });
  engine.status(wantedStatus({ image: 'https://example.com/a.png' }));
  engine.status(null);
  answer({ body: [{ external_asset_path: 'external/a' }] });
  await settle();
  assert.deepEqual(discord.shown, []);
});

test('a new connection gets the status again, but another account does not', async () => {
  const { page, discord, engine } = await statusPage();
  engine.status(wantedStatus());
  await settle();
  discord.listeners.CONNECTION_OPEN();
  await settle();
  assert.equal(discord.actions.length, 2);
  discord.listeners.CONNECTION_RESUMED();
  await settle();
  assert.equal(discord.actions.length, 3);
  page.state.user = { id: '43', username: 'other' };
  discord.listeners.CONNECTION_OPEN();
  await settle();
  assert.equal(discord.actions.length, 3);
});

test('a stale image failure on reconnect never overwrites a newer status', async () => {
  const pending = [];
  const { messages, discord, engine } = await statusPage({
    post: () => new Promise((resolve, reject) => { pending.push({ resolve, reject }); })
  });
  engine.status(wantedStatus({ image: 'https://example.com/cover.png' }));
  await settle();
  discord.listeners.CONNECTION_RESUMED();
  await settle();
  assert.equal(pending.length, 2);
  pending[1].resolve({ body: [{ external_asset_path: 'external/ok.png' }] });
  await settle();
  assert.equal(discord.shown[0].assets.large_image, 'mp:external/ok.png');
  assert.deepEqual(messages.at(-1), { type: 'status', state: 'shown', imageRefused: false });
  pending[0].reject({ status: 0 });
  await settle();
  assert.equal(discord.shown[0].assets.large_image, 'mp:external/ok.png');
  assert.deepEqual(messages.at(-1), { type: 'status', state: 'shown', imageRefused: false });
});

test('heartbeat falls back to DM channels, merges task_config, and reports missing game ID clearly', async () => {
  const posts = [];
  const activity = raw({
    id: '21',
    config: {
      ...raw().config,
      task_config: { tasks: { PLAY_ACTIVITY: { target: 600, applications: [{ id: '888' }] } } },
      task_config_v2: { tasks: { PLAY_ACTIVITY: { target: 600 } } }
    },
    user_status: {}
  });
  const noApp = raw({ id: '22', config: { ...raw().config, application: undefined, task_config_v2: { tasks: { PLAY_ON_DESKTOP: { target: 600 } } } }, user_status: {} });
  const { messages, engine } = runPage({
    get: async () => ({ body: { quests: [activity, noApp] } }),
    post: async (req) => { posts.push(plain(req)); return { status: 200, body: { userStatus: { progress: { PLAY_ACTIVITY: { value: 40 } }, completedAt: '2026-01-01T00:00:00Z' } } }; }
  });
  await settle();
  await settle();
  assert.equal(engine.call(1, 'beat', '22', { terminal: false }), true);
  assert.equal(messages.at(-1).status, 404);
  assert.match(messages.at(-1).message, /game ID/i);
  assert.equal(engine.call(2, 'beat', '21', { terminal: false }), true);
  assert.equal(messages.at(-1).status, 404);
  assert.match(messages.at(-1).message, /voice channel|direct message/i);

  const vmDm = runPage({
    get: async () => ({ body: { quests: [activity] } }),
    post: async (req) => { posts.push(plain(req)); return { status: 200, body: { userStatus: { progress: { PLAY_ACTIVITY: { value: 40 } }, completedAt: '2026-01-01T00:00:00Z' } } }; },
    channels: []
  });
  await settle();
  await settle();
  assert.equal(vmDm.engine.call(3, 'beat', '21', { terminal: false }), true);
  assert.equal(posts.length, 0);

  const dmMessages = [];
  const dmPosts = [];
  const dmModules = {
    users: { exports: { A: { getCurrentUser: () => ({ id: '42', username: 'tester' }), getUser() {} } } },
    api: { exports: { Bo: {
      get: async () => ({ body: { quests: [activity] } }),
      post: async (req) => { dmPosts.push(plain(req)); return { status: 200, body: { userStatus: { progress: { PLAY_ACTIVITY: { value: 40 } }, completedAt: '2026-01-01T00:00:00Z' } } }; },
      put() {}, patch() {}, del() {}
    } } },
    channels: { exports: { A: { getDMChannelIds: () => ['999'] } } }
  };
  const dmWin = {
    nonquestBridge: { postMessage: (v) => dmMessages.push(JSON.parse(v)) },
    webpackChunkdiscord_app: { push: ([, , run]) => run({ c: dmModules }), pop() {} }
  };
  vm.runInContext(build(), vm.createContext({ window: dmWin, location: { pathname: '/channels/@me' }, setTimeout: () => {}, Date, JSON, BigInt }));
  await settle();
  await settle();
  assert.equal(dmWin.__nonquestEngine.call(4, 'beat', '21', { terminal: false }), true);
  await settle();
  assert.deepEqual(dmPosts[0], { url: '/quests/21/heartbeat', body: { stream_key: 'call:999:42', application_id: '888', terminal: false } });
  const dmReply = dmMessages.find((m) => m.type === 'reply' && m.request === 4);
  assert.equal(dmReply.value, 40);
  assert.equal(dmReply.completed, true);
});

test('a hung quest POST times out cleanly with status 0', async () => {
  const { messages, page, engine } = runPage({
    get: async () => ({ body: { quests: [raw()] } }),
    post: () => new Promise(() => {})
  });
  await settle();
  await settle();
  assert.equal(engine.call(7, 'watch', '123', { timestamp: 5 }), true);
  page.next();
  await settle();
  const reply = messages.filter((m) => m.type === 'reply').at(-1);
  assert.deepEqual([reply.request, reply.status], [7, 0]);
});

test('oauth snapshot, start, and revoke never expose Discord user token and verify cleanup', async () => {
  const calls = [];
  let tokens = [{ id: '11', application: { id: '123456789012345678' }, secret: 'never-leak' }];
  const messages = [];
  const state = { user: { id: '42', username: 'tester' } };
  const api = {
    get: async ({ url }) => {
      calls.push(`GET ${url}`);
      return { status: 200, body: { tokens: [...tokens] } };
    },
    post: async ({ url }) => {
      calls.push(`POST ${url}`);
      if (url.startsWith('/oauth2/authorize')) {
        tokens.push({ id: '22', application: { id: '123456789012345678' } });
        return { status: 200, body: { location: 'https://discord.com/cb?code=abc123' } };
      }
      if (url.endsWith('/proxy-tickets')) return { status: 200, body: { ticket: 'tkt_xyz' } };
      return { status: 200, body: {} };
    },
    put() {},
    patch() {},
    del: async ({ url }) => {
      calls.push(`DELETE ${url}`);
      tokens = tokens.filter((entry) => `/oauth2/tokens/${entry.id}` !== url);
      return { status: 204, body: {} };
    }
  };
  const modules = {
    users: { exports: { A: { getCurrentUser: () => state.user, getUser() {} } } },
    api: { exports: { Bo: api } }
  };
  const window = {
    nonquestBridge: { postMessage: (v) => messages.push(JSON.parse(v)) },
    webpackChunkdiscord_app: { push: ([, , run]) => run({ c: modules }), pop() {} }
  };
  const context = vm.createContext({ window, location: { pathname: '/channels/@me' }, setTimeout: () => {}, Date, JSON, BigInt, URL });
  vm.runInContext(build(), context);
  await settle();
  const appId = '123456789012345678';
  assert.equal(window.__nonquestEngine.oauthSnapshot(1, 'bad'), false);
  assert.equal(window.__nonquestEngine.oauthSnapshot(1, appId), true);
  await settle();
  assert.deepEqual(messages.find((m) => m.type === 'oauth' && m.request === 1), { type: 'oauth', request: 1, ok: true, status: 200, ids: ['11'] });
  assert.equal(window.__nonquestEngine.oauthStart(2, appId), true);
  await settle();
  assert.deepEqual(messages.find((m) => m.type === 'oauth' && m.request === 2), { type: 'oauth', request: 2, ok: true, status: 200, code: 'abc123', ticket: 'tkt_xyz' });
  assert.equal(window.__nonquestEngine.oauthRevoke(3, appId, ['11']), true);
  await settle();
  assert.deepEqual(messages.find((m) => m.type === 'oauth' && m.request === 3), { type: 'oauth', request: 3, ok: true, status: 200, revoked: 1, remaining: 0, message: '' });
  assert.ok(calls.includes('DELETE /oauth2/tokens/22'));
  assert.ok(!calls.includes('DELETE /oauth2/tokens/11'));
  assert.doesNotMatch(JSON.stringify(messages), /never-leak/);

  const badMsgs = [];
  const badApi = {
    get: async ({ url }) => (url === '/oauth2/tokens' ? { status: 500, body: {} } : { status: 200, body: {} }),
    post: async () => ({ status: 200, body: {} }), put() {}, patch() {}, del: async () => ({ status: 204, body: {} })
  };
  const badWin = {
    nonquestBridge: { postMessage: (v) => badMsgs.push(JSON.parse(v)) },
    webpackChunkdiscord_app: { push: ([, , run]) => run({ c: {
      users: { exports: { A: { getCurrentUser: () => ({ id: '42', username: 'tester' }), getUser() {} } } },
      api: { exports: { Bo: badApi } }
    } }), pop() {} }
  };
  vm.runInContext(build(), vm.createContext({ window: badWin, location: { pathname: '/channels/@me' }, setTimeout: () => {}, Date, JSON, BigInt, URL }));
  await settle();
  badWin.__nonquestEngine.oauthSnapshot(10, appId);
  badWin.__nonquestEngine.oauthRevoke(11, appId, []);
  await settle();
  assert.equal(badMsgs.find((m) => m.type === 'oauth' && m.request === 10).ok, false);
  assert.equal(badMsgs.find((m) => m.type === 'oauth' && m.request === 11).ok, false);

  const nonNumMsgs = [];
  const nonNumApi = {
    get: async ({ url }) => (url === '/oauth2/tokens' ? { status: 200, body: { tokens: [{ id: 'abc-row', application: { id: appId } }] } } : { status: 200, body: {} }),
    post: async () => ({ status: 200, body: {} }), put() {}, patch() {}, del: async () => ({ status: 204, body: {} })
  };
  const nonNumWin = {
    nonquestBridge: { postMessage: (v) => nonNumMsgs.push(JSON.parse(v)) },
    webpackChunkdiscord_app: { push: ([, , run]) => run({ c: {
      users: { exports: { A: { getCurrentUser: () => ({ id: '42', username: 'tester' }), getUser() {} } } },
      api: { exports: { Bo: nonNumApi } }
    } }), pop() {} }
  };
  vm.runInContext(build(), vm.createContext({ window: nonNumWin, location: { pathname: '/channels/@me' }, setTimeout: () => {}, Date, JSON, BigInt, URL }));
  await settle();
  nonNumWin.__nonquestEngine.oauthRevoke(12, appId, []);
  await settle();
  const nonNumReply = nonNumMsgs.find((m) => m.type === 'oauth' && m.request === 12);
  assert.equal(nonNumReply.ok, false);
  assert.equal(nonNumReply.remaining, 1);
});

test('guild voice channel wins over an earlier DM module', async () => {
  const posts = [];
  const activity = raw({ id: '31', config: { ...raw().config, application: { id: '555' }, task_config_v2: { tasks: { PLAY_ACTIVITY: { target: 600 } } } }, user_status: {} });
  const modules = {
    dm: { exports: { A: { getDMChannelIds: () => ['111'] } } },
    users: { exports: { A: { getCurrentUser: () => ({ id: '42', username: 'tester' }), getUser() {} } } },
    api: { exports: { Bo: {
      get: async () => ({ body: { quests: [activity] } }),
      post: async (req) => { posts.push(plain(req)); return { status: 200, body: {} }; },
      put() {}, patch() {}, del() {}
    } } },
    guilds: { exports: { A: { getAllGuilds: () => ({ g1: { id: '222', VOCAL: [{ channel: { id: '333' } }] } }) } } }
  };
  const win = {
    nonquestBridge: { postMessage() {} },
    webpackChunkdiscord_app: { push: ([, , run]) => run({ c: modules }), pop() {} }
  };
  vm.runInContext(build(), vm.createContext({ window: win, location: { pathname: '/channels/@me' }, setTimeout: () => {}, Date, JSON, BigInt }));
  await settle();
  await settle();
  assert.equal(win.__nonquestEngine.call(1, 'beat', '31', { terminal: false }), true);
  await settle();
  assert.equal(posts[0].body.stream_key, 'guild:222:333:42');
});
