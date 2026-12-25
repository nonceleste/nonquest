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
    task: 'WATCH_VIDEO', target: 40, progress: 10, startsAt: 0, enrolledAt: Date.parse('2026-01-01T00:00:00Z'), expiresAt: Date.parse('2099-01-01T00:00:00Z'), claimUntil: 0, claimedAt: 0,
    enrolled: true, completed: false, claimed: false
  });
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

test('the page script marks Discord\'s buttons but never presses them', () => {
  assert.doesNotMatch(OUTPUTS['layout.js']() + OUTPUTS['engine.js'](), /\.click\(|dispatchEvent|claim-reward/);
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
  page.state.user = { id: '43', username: 'other' };
  discord.listeners.CONNECTION_OPEN();
  await settle();
  assert.equal(discord.actions.length, 2);
});
