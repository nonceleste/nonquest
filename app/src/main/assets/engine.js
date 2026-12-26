(function nonquestEngine() {
  if (window.__nonquestEngine) {
    window.__nonquestEngine.sync();
    return;
  }
  const bridge = window.nonquestBridge;
  if (!bridge) return;

  const TASKS = [
  'WATCH_VIDEO', 'WATCH_VIDEO_ON_MOBILE', 'PLAY_ON_DESKTOP', 'PLAY_ACTIVITY', 'STREAM_ON_DESKTOP',
  'PLAY_ON_XBOX', 'PLAY_ON_PLAYSTATION', 'ACHIEVEMENT_IN_GAME', 'ACHIEVEMENT_IN_ACTIVITY'
];
const TILE_KEYS = ['game_tile_dark', 'game_tile', 'game_tile_light', 'quest_bar_hero', 'hero'];
const COVER_KEYS = ['quest_bar_hero', 'hero'];
const HERO_KEYS = ['hero', 'quest_bar_hero'];
const LOGO_KEYS = ['logotype_dark', 'logotype', 'logotype_light'];

function text(value, max = 120) {
  return typeof value === 'string' ? value.slice(0, max) : '';
}

function positive(value) {
  const number = Number(value);
  return Number.isFinite(number) && number > 0 ? number : 0;
}

function imageUrl(id, assets = {}, keys, size) {
  const file = keys.map((key) => assets[key]).find((name) => typeof name === 'string' && /\.(png|jpe?g|webp)$/i.test(name));
  if (!file) return '';
  const path = /^(quests|assets)\//.test(file) ? file : `quests/${id}/${file}`;
  return `https://cdn.discordapp.com/${path}?format=webp&${size}`;
}

function orbCount(reward) {
  return positive(reward?.orb_quantity ?? reward?.amount);
}

// Orbs come first, then the first other reward. Members with Nitro get premiumOrbs in place of orbs.
function readReward(rewards) {
  const list = Array.isArray(rewards) ? rewards.filter((reward) => reward && typeof reward === 'object') : [];
  const orb = list.find((reward) => reward.type === 4 || orbCount(reward));
  const other = list.find((reward) => reward !== orb);
  // Decorations come as a video, and Discord's picture server turns its first frame into a picture.
  const image = typeof other?.asset === 'string' && /^[\w/.-]+\.(png|jpe?g|webp|mp4|webm)$/i.test(other.asset) ? other.asset : '';
  const decoration = other?.type === 3 && /^\d{1,24}$/.test(String(other.sku_id)) ? String(other.sku_id) : '';
  const kinds = list.map((reward) => {
    if (reward.type === 4 || orbCount(reward)) return 'orbs';
    if (reward.profile_effect || reward.profile_effect_id) return 'effect';
    return reward.type === 3 || reward.avatar_decoration ? 'decoration' : 'ingame';
  });
  return {
    rewardKinds: [...new Set(kinds)],
    reward: text(other?.messages?.name) || (orb ? '' : 'Reward'),
    rewardImage: image && `https://cdn.discordapp.com/${image}?format=webp&width=240&height=240`,
    decoration: decoration && `https://cdn.discordapp.com/media/v1/collectibles-shop/${decoration}/static`,
    orbs: orbCount(orb),
    premiumOrbs: positive(orb?.premium_orb_quantity)
  };
}

function questTasks(config) {
  return { ...config?.task_config?.tasks, ...config?.task_config_v2?.tasks };
}

function mainTask(config) {
  const tasks = questTasks(config);
  return TASKS.find((name) => tasks[name]) || '';
}

// A game quest often counts on a computer or a console, and Discord keeps each of them apart.
function bestProgress(tasks, task, done) {
  const target = positive(tasks[task]?.target);
  const shares = Object.keys(tasks)
    .filter((name) => /^PLAY_ON_/.test(task) ? /^PLAY_ON_/.test(name) : name === task)
    .map((name) => positive(done?.[name]?.value) / (positive(tasks[name]?.target) || Infinity));
  return Math.round(Math.max(0, ...shares) * target * 100) / 100;
}

function taskApplication(config, task) {
  const sources = [config?.task_config_v2?.tasks, config?.task_config?.tasks];
  for (const map of sources) {
    if (map?.[task]?.applications?.[0]?.id) return String(map[task].applications[0].id);
  }
  for (const map of sources) {
    const found = Object.values(map || {}).find((entry) => entry?.applications?.[0]?.id)?.applications[0].id;
    if (found) return String(found);
  }
  return String(config?.application?.id || '');
}

function videoId(config) {
  const url = questTasks(config)[mainTask(config)]?.assets?.video?.url || config?.assets?.video?.url;
  return typeof url === 'string' ? url.match(/\/(\d+)_/)?.[1] : undefined;
}

function normalizeQuest(raw) {
  const config = raw?.config;
  if (!config || !/^\d{1,24}$/.test(String(raw.id))) return null;
  const id = String(raw.id);
  const tasks = questTasks(config);
  const task = mainTask(config);
  const status = raw.user_status || {};
  return {
    id,
    name: text(config.messages?.quest_name) || text(config.application?.name) || 'Quest',
    game: text(config.messages?.game_title) || text(config.application?.name),
    ...readReward(config.rewards_config?.rewards),
    image: imageUrl(id, config.assets, TILE_KEYS, 'width=160&height=160'),
    cover: imageUrl(id, config.assets, COVER_KEYS, 'width=960&height=540'),
    hero: imageUrl(id, config.assets, HERO_KEYS, 'width=1320&height=370'),
    logo: imageUrl(id, config.assets, LOGO_KEYS, 'quality=lossless&width=480'),
    publisher: text(config.messages?.game_publisher, 60),
    task,
    appId: taskApplication(config, task),
    target: positive(tasks[task]?.target),
    progress: bestProgress(tasks, task, status.progress),
    startsAt: Date.parse(config.starts_at) || 0,
    enrolledAt: Date.parse(status.enrolled_at) || 0,
    expiresAt: Date.parse(config.expires_at) || 0,
    claimUntil: Date.parse(config.rewards_config?.rewards_expire_at) || 0,
    claimedAt: Date.parse(status.claimed_at) || 0,
    enrolled: !!status.enrolled_at,
    completed: !!status.completed_at,
    claimed: !!status.claimed_at
  };
}

function normalizeQuests(body) {
  const list = Array.isArray(body) ? body : body?.quests;
  if (!Array.isArray(list)) return null;
  return list.map(normalizeQuest).filter(Boolean);
}

  const POLL_MS = 1500;
  const UNSUPPORTED_AFTER_MS = 90000;
  const SLOW_AFTER_MS = 20000;
  const ANSWER_MS = 15000;
  let waitingSince = Date.now();
  let discord = null;
  let syncing = false;
  let syncAgain = false;
  let polling = true;
  const rawQuests = new Map();
  const processes = new Map();

  const send = (message) => bridge.postMessage(JSON.stringify(message));
  const signedOutPage = () => /^\/(login|register|reset|verify)/.test(location.pathname);

  function moduleValues(module) {
    const exports = module?.exports;
    if (!exports || (typeof exports !== 'object' && typeof exports !== 'function')) return [];
    return [exports, ...['default', 'A', 'Ay', 'Z', 'ZP', 'Bo', 'tn'].map((key) => exports[key])]
      .filter((value) => value && (typeof value === 'object' || typeof value === 'function') && value.__proxyGuard === undefined);
  }

  // superagent has the same methods, but it does not know Discord's API address or session.
  function isDiscordApi(value) {
    return ['get', 'post', 'put', 'patch', 'del'].every((name) => typeof value[name] === 'function') && !value.Request && !value.agent;
  }

  // Discord's page runs several loaders on one chunk list, and only one of them holds the app.
  function loadedModules() {
    const chunk = window.webpackChunkdiscord_app;
    if (!chunk || chunk.push === Array.prototype.push) return [];
    const loaders = [];
    chunk.push([[Symbol()], {}, (loader) => { loaders.push(loader); }]);
    chunk.pop();
    return loaders.map((loader) => Object.values(loader?.c || {}));
  }

  // Any channel of the account names the stream of an activity. Voice channels of a server come first.
  function activityCall() {
    let fallbackDm = '';
    for (const modules of loadedModules()) {
      for (const module of modules) {
        try {
          for (const value of moduleValues(module)) {
            for (const entry of Object.values(value.getAllGuilds?.() || {})) {
              const channel = /^\d+$/.test(entry?.id) && Array.isArray(entry?.VOCAL)
                ? entry.VOCAL.find((item) => /^\d+$/.test(item?.channel?.id))?.channel
                : null;
              if (channel) return `guild:${entry.id}:${channel.id}`;
            }
            if (!fallbackDm) {
              const dm = value.getSortedPrivateChannels?.()?.find((entry) => /^\d+$/.test(entry?.id))?.id
                || value.getDMChannelIds?.()?.find((entry) => /^\d+$/.test(entry))
                || Object.values(value.getPrivateChannels?.() || {}).find((entry) => /^\d+$/.test(entry?.id))?.id;
              if (dm) fallbackDm = `call:${dm}`;
            }
          }
        } catch {}
      }
    }
    return fallbackDm;
  }

  const gameProcess = (id) => processes.get(id) ?? processes.set(id, 1000 + Math.floor(Math.random() * 30000)).get(id);

  function heartbeatTarget(id, quest) {
    const task = mainTask(quest.config);
    const application = taskApplication(quest.config, task);
    if (!application) return { error: 'This quest has no game ID.' };
    const call = /^(PLAY|STREAM)_ON_/.test(task) ? `call:${gameProcess(id)}` : activityCall();
    if (!call) return { error: 'This quest needs a voice channel or a direct message on your account.' };
    return { stream_key: `${call}:${discord.users.getCurrentUser().id}`, application_id: application };
  }

  function findIn(modules) {
    let api = null;
    let users = null;
    for (const module of modules) {
      try {
        for (const value of moduleValues(module)) {
          if (!api && isDiscordApi(value)) api = value;
          if (!users && typeof value.getCurrentUser === 'function' && typeof value.getUser === 'function') users = value;
        }
      } catch {}
      if (api && users) return { api, users };
    }
    return null;
  }

  function findDiscord() {
    for (const modules of loadedModules()) {
      const found = findIn(modules);
      if (found) return found;
    }
    return null;
  }

  // Without this, one request that never ends would block every later refresh.
  function answerInTime(request) {
    return Promise.race([request, new Promise((_, reject) => setTimeout(() => reject({ status: 0 }), ANSWER_MS))]);
  }

  async function readOrbs() {
    try {
      const response = await answerInTime(discord.api.get({ url: '/users/@me/virtual-currency/balance' }));
      const raw = response?.body?.totalBalance ?? response?.body?.total_balance ?? response?.body?.balance;
      const value = Number(raw);
      return raw != null && Number.isFinite(value) ? value : -1;
    } catch {
      return -1;
    }
  }

  // An account without a picture there has a plain color, the way Discord shows it.
  async function readBanner(id) {
    try {
      const { body } = await answerInTime(discord.api.get({ url: '/users/@me' }));
      const hash = /^\w+$/.test(body?.banner || '') ? body.banner : '';
      return {
        banner: hash && `${CDN}/banners/${id}/${hash}.webp?size=1024${hash.startsWith('a_') ? '&animated=true' : ''}`,
        bannerColor: /^#[0-9a-f]{6}$/i.test(body?.banner_color || '') ? body.banner_color : ''
      };
    } catch {
      return {};
    }
  }

  async function sync() {
    if (syncing) syncAgain = true;
    if (syncing || !discord) return;
    const user = discord.users.getCurrentUser();
    if (!user || signedOutPage()) {
      // Signed out meanwhile. The poll says so, and reads the quests after the next sign-in.
      if (!polling) {
        polling = true;
        waitingSince = Date.now();
        poll();
      }
      return;
    }
    syncing = true;
    try {
      send({ type: 'session', state: 'signed_in', userId: String(user.id), userName: String(user.globalName || user.username || '').slice(0, 80), handle: String(user.username || '').slice(0, 80), avatar: avatarOf(user), decoration: decorationOf(user), nitro: Number(user.premiumType) >= 2 });
      const response = await answerInTime(discord.api.get({ url: '/quests/@me' }));
      const quests = normalizeQuests(response?.body);
      if (!quests) {
        send({ type: 'error', status: 0 });
        return;
      }
      const list = Array.isArray(response.body) ? response.body : response.body.quests;
      rawQuests.clear();
      list.forEach((quest) => rawQuests.set(String(quest?.id), quest));
      const [orbs, banner] = await Promise.all([readOrbs(), readBanner(user.id)]);
      send({
        type: 'quests',
        quests,
        orbs,
        ...banner,
        enrollBlockedUntil: Date.parse(response.body.quest_enrollment_blocked_until) || 0,
        suspendedUntil: Date.parse(response.body.quest_access_suspended_until) || 0
      });
    } catch (error) {
      send({ type: 'error', status: Number(error?.status) || 0 });
    } finally {
      syncing = false;
      if (syncAgain) {
        syncAgain = false;
        sync();
      }
    }
  }

  const claimed = (id) => !!rawQuests.get(id)?.user_status?.claimed_at;

  const CDN = 'https://cdn.discordapp.com';

  // Accounts without a picture get the same default one as on Discord.
  function avatarOf(user) {
    const id = String(user.id);
    if (!/^\d+$/.test(id)) return '';
    return /^\w+$/.test(user.avatar || '') ? `${CDN}/avatars/${id}/${user.avatar}.webp?size=256` : `${CDN}/embed/avatars/${(BigInt(id) >> 22n) % 6n}.png`;
  }

  function decorationOf(user) {
    const asset = user.avatarDecorationData?.asset;
    return typeof asset === 'string' && /^\w+$/.test(asset) ? `${CDN}/avatar-decoration-presets/${asset}.webp?size=320&animated=true` : '';
  }

  const REQUESTS = {
    enroll: (id) => ({ path: 'enroll', body: { location: 11, is_targeted: false, metadata_sealed: null } }),
    watch: (id, { timestamp }, quest) => ({
      path: 'video-progress',
      body: {
        timestamp,
        ...(videoId(quest.config) && { video_id: videoId(quest.config) }),
        ...(mainTask(quest.config) === 'WATCH_VIDEO_ON_MOBILE' && { platform: 'mobile' }),
        ...(sealed(quest) && { traffic_metadata_sealed: sealed(quest) })
      }
    }),
    beat: (id, { terminal }, quest) => {
      const target = heartbeatTarget(id, quest);
      return target.error ? target : { path: 'heartbeat', body: { ...target, terminal: !!terminal } };
    }
  };

  const sealed = (quest) => quest.traffic_metadata_sealed || quest.config?.traffic_metadata_sealed || null;

  function readReply(config, status, body) {
    const user = body?.user_status || body?.userStatus || body || {};
    return {
      status: Number(status) || 0,
      value: bestProgress(questTasks(config), mainTask(config), user.progress || body?.progress),
      completed: !!(user.completed_at || user.completedAt || body?.completed_at || body?.completedAt),
      retryAfter: Math.ceil(Number(body?.retry_after) || 0),
      captcha: !!body?.captcha_key,
      message: text(body?.message, 200)
    };
  }

  // The app owns the queue and the timing. Each call here is one request, answered by one reply.
  function call(request, name, id, args) {
    const quest = rawQuests.get(id);
    const make = Object.hasOwn(REQUESTS, name) && REQUESTS[name];
    if (!discord?.users.getCurrentUser() || !quest || !make) return false;
    const answer = (status, payload) => send({ type: 'reply', request, ...readReply(quest.config, status, payload) });
    const made = make(id, args, quest);
    if (!made || made.error) {
      answer(404, { message: made?.error || 'This quest needs a voice channel or a direct message on your account.' });
      return true;
    }
    const { path, body } = made;
    answerInTime(discord.api.post({ url: `/quests/${id}/${path}`, body })).then(
      (response) => answer(response?.status ?? 200, response?.body),
      (error) => answer(error?.status, error?.body)
    );
    return true;
  }

  const STATUS_TYPES = [0, 2, 3, 5];
  const STATUS_SOCKET = 'nonquest';
  const MAX_STATUS_IMAGES = 50;
  const statusImages = new Map();
  let shownStatus = null;
  let applyRun = 0;
  let watchedDispatcher = null;

  // Every store of Discord's page holds the dispatcher that its own activities go through.
  function findDispatcher() {
    const found = discord?.users._dispatcher;
    return typeof found?.dispatch === 'function' && typeof found.subscribe === 'function' ? found : null;
  }

  function findPresence() {
    for (const modules of loadedModules()) {
      for (const module of modules) {
        try {
          const store = moduleValues(module).find((value) => typeof value.getLocalPresence === 'function');
          if (store) return store;
        } catch {}
      }
    }
    return null;
  }

  // Discord takes texts of two characters or more.
  function statusLine(value) {
    const line = text(value, 128);
    return line.length === 1 ? `${line}\u200b` : line;
  }

  function activityOf(wanted, image) {
    const details = statusLine(wanted.details);
    const state = statusLine(wanted.state);
    const largeText = statusLine(wanted.imageText);
    const times = { ...(wanted.start > 0 && { start: wanted.start }), ...(wanted.end > 0 && { end: wanted.end }) };
    return {
      application_id: wanted.applicationId,
      type: wanted.type,
      name: text(wanted.name, 128),
      ...(details && { details }),
      ...(state && { state }),
      ...(Object.keys(times).length && { timestamps: times }),
      ...(image && { assets: { large_image: image, ...(largeText && { large_text: largeText }) } }),
      ...(wanted.buttons?.length && { buttons: wanted.buttons.slice(0, 2).map(({ label }) => text(label, 32)), metadata: { button_urls: wanted.buttons.slice(0, 2).map(({ url }) => url) } })
    };
  }

  // Discord fetches the picture from its public address and answers with its own name for it.
  async function statusImage(applicationId, url) {
    const key = `${applicationId} ${url}`;
    if (statusImages.has(key)) return statusImages.get(key);
    const { body } = await answerInTime(discord.api.post({ url: `/applications/${applicationId}/external-assets`, body: { urls: [url] } }));
    const path = body?.[0]?.external_asset_path;
    if (typeof path !== 'string' || !path) throw new Error('no picture');
    if (statusImages.size >= MAX_STATUS_IMAGES) statusImages.delete(statusImages.keys().next().value);
    statusImages.set(key, `mp:${path}`);
    return statusImages.get(key);
  }

  async function applyStatus() {
    const wanted = shownStatus;
    if (!wanted) return;
    const run = ++applyRun;
    let image = '';
    let imageRefused = false;
    if (wanted.image) {
      try {
        image = await statusImage(wanted.applicationId, wanted.image);
      } catch {
        imageRefused = true;
      }
    }
    if (shownStatus !== wanted || run !== applyRun) return;
    try {
      await findDispatcher().dispatch({ type: 'LOCAL_ACTIVITY_UPDATE', socketId: STATUS_SOCKET, applicationId: wanted.applicationId, activity: activityOf(wanted, image) });
      // Discord leaves an activity out when its owner is invisible or turned activity sharing off.
      const sent = findPresence()?.getLocalPresence()?.activities;
      const state = !sent || sent.some((activity) => activity.application_id === wanted.applicationId) ? 'shown' : 'hidden';
      if (shownStatus === wanted && run === applyRun) send({ type: 'status', state, imageRefused });
    } catch {
      if (shownStatus === wanted && run === applyRun) send({ type: 'status', state: 'failed', imageRefused });
    }
  }

  // A new connection to Discord starts without activities.
  function watchConnection(dispatcher) {
    if (watchedDispatcher === dispatcher) return;
    watchedDispatcher = dispatcher;
    const reapply = () => Promise.resolve().then(() => {
      if (shownStatus && shownStatus.userId !== discord.users.getCurrentUser()?.id) shownStatus = null;
      if (shownStatus) applyStatus();
    });
    dispatcher.subscribe('CONNECTION_OPEN', reapply);
    dispatcher.subscribe('CONNECTION_RESUMED', reapply);
  }

  // Null takes the status away. False means the page is not ready for it yet.
  function status(wanted) {
    const dispatcher = findDispatcher();
    const user = discord?.users.getCurrentUser();
    if (!wanted) {
      const applicationId = shownStatus?.applicationId;
      shownStatus = null;
      applyRun++;
      if (applicationId && dispatcher) dispatcher.dispatch({ type: 'LOCAL_ACTIVITY_UPDATE', socketId: STATUS_SOCKET, applicationId, activity: null });
      return true;
    }
    if (!user) return false;
    if (!dispatcher || !/^\d{17,20}$/.test(wanted.applicationId) || !STATUS_TYPES.includes(wanted.type) || !text(wanted.name, 128).trim()) {
      send({ type: 'status', state: 'failed', imageRefused: false });
      return true;
    }
    watchConnection(dispatcher);
    shownStatus = { ...wanted, userId: user.id };
    applyStatus();
    return true;
  }

  function poll() {
    if (signedOutPage()) {
      waitingSince = Date.now();
      send({ type: 'session', state: 'signed_out' });
      setTimeout(poll, POLL_MS);
      return;
    }
    discord = discord || findDiscord();
    if (discord?.users.getCurrentUser()) {
      polling = false;
      sync();
      return;
    }
    // Discord's code without a user is a slow connection. Only code that never shows up means a changed page.
    const waited = Date.now() - waitingSince;
    if (!discord && waited > UNSUPPORTED_AFTER_MS) {
      send({ type: 'session', state: 'unsupported' });
      return;
    }
    if (waited > SLOW_AFTER_MS) send({ type: 'session', state: 'waiting' });
    setTimeout(poll, POLL_MS);
  }

  function watchSignedOut() {
    if (!polling && signedOutPage()) sync();
    setTimeout(watchSignedOut, POLL_MS);
  }

  const APP_ID = /^\d{17,20}$/;
  const TOKEN_ROW_ID = /^\d{1,32}$/;
  const OAUTH_SCOPE = 'identify applications.commands applications.entitlements';

  function sendOAuth(request, payload) {
    send({ type: 'oauth', request, ...payload });
  }

  function readTokens(response) {
    const status = Number(response?.status ?? 200) || 0;
    const body = response?.body;
    const list = Array.isArray(body) ? body : (Array.isArray(body?.tokens) ? body.tokens : null);
    return status >= 200 && status < 300 && list ? { ok: true, status, list } : { ok: false, status, list: null };
  }

  function extractAuthCode(locationUrl) {
    if (typeof locationUrl !== 'string' || !locationUrl) return '';
    try {
      return new URL(locationUrl, 'https://discord.com').searchParams.get('code') || '';
    } catch {
      return '';
    }
  }

  // Returns only existing token row IDs for appId, never any token value.
  function oauthSnapshot(request, appId) {
    if (!discord?.users.getCurrentUser() || !APP_ID.test(String(appId))) return false;
    answerInTime(discord.api.get({ url: '/oauth2/tokens' })).then(
      (response) => {
        const parsed = readTokens(response);
        if (!parsed.ok) {
          sendOAuth(request, { ok: false, status: parsed.status, message: 'Could not read existing authorizations.' });
          return;
        }
        const ids = parsed.list
          .filter((entry) => String(entry?.application?.id) === String(appId) && TOKEN_ROW_ID.test(String(entry?.id)))
          .map((entry) => String(entry.id));
        sendOAuth(request, { ok: true, status: parsed.status, ids });
      },
      (error) => sendOAuth(request, { ok: false, status: Number(error?.status) || 0, message: 'Could not read existing authorizations.' })
    );
    return true;
  }

  // Authorizes appId and requests a proxy ticket inside the page so the Discord token never leaves it.
  function oauthStart(request, appId) {
    if (!discord?.users.getCurrentUser() || !APP_ID.test(String(appId))) return false;
    const url = `/oauth2/authorize?response_type=code&client_id=${appId}&scope=${encodeURIComponent(OAUTH_SCOPE)}`;
    const body = { permissions: '0', authorize: true, integration_type: 1, location_context: { guild_id: '10000', channel_id: '10000', channel_type: 10000 } };
    (async () => {
      try {
        const auth = await answerInTime(discord.api.post({ url, body }));
        const code = extractAuthCode(auth?.body?.location);
        if (!code) {
          sendOAuth(request, { ok: false, status: Number(auth?.status) || 0, message: 'No authorization code returned.' });
          return;
        }
        const ticketRes = await answerInTime(discord.api.post({ url: `/applications/${appId}/proxy-tickets`, body: {} }));
        const ticket = typeof ticketRes?.body?.ticket === 'string' ? ticketRes.body.ticket : '';
        if (!ticket) {
          sendOAuth(request, { ok: false, status: Number(ticketRes?.status) || 0, message: 'No proxy ticket returned.' });
          return;
        }
        sendOAuth(request, { ok: true, status: 200, code, ticket });
      } catch (error) {
        sendOAuth(request, { ok: false, status: Number(error?.status) || 0, message: text(error?.body?.message, 200) });
      }
    })();
    return true;
  }

  // Revokes every authorization created for appId after the snapshot and checks that none remain.
  function oauthRevoke(request, appId, keepIds) {
    if (!discord?.users.getCurrentUser() || !APP_ID.test(String(appId))) return false;
    const keep = new Set(Array.isArray(keepIds) ? keepIds.map(String) : []);
    (async () => {
      let revoked = 0;
      let failed = 0;
      try {
        const before = readTokens(await answerInTime(discord.api.get({ url: '/oauth2/tokens' })));
        if (!before.ok) {
          sendOAuth(request, { ok: false, status: before.status, revoked, remaining: -1, message: 'Revoke this app manually in Discord Settings > Authorized Apps.' });
          return;
        }
        const targets = before.list.filter(
          (entry) => String(entry?.application?.id) === String(appId) && !keep.has(String(entry?.id))
        );
        for (const entry of targets) {
          if (!TOKEN_ROW_ID.test(String(entry?.id))) {
            failed++;
            continue;
          }
          try {
            const res = await answerInTime(discord.api.del({ url: `/oauth2/tokens/${entry.id}` }));
            const status = Number(res?.status ?? 200) || 0;
            if (status >= 200 && status < 300) revoked++;
            else failed++;
          } catch {
            failed++;
          }
        }
        const after = readTokens(await answerInTime(discord.api.get({ url: '/oauth2/tokens' })));
        if (!after.ok) {
          sendOAuth(request, { ok: false, status: after.status, revoked, remaining: -1, message: 'Revoke this app manually in Discord Settings > Authorized Apps.' });
          return;
        }
        const remaining = after.list.filter(
          (entry) => String(entry?.application?.id) === String(appId) && !keep.has(String(entry?.id))
        ).length;
        const ok = failed === 0 && remaining === 0;
        sendOAuth(request, { ok, status: after.status, revoked, remaining, message: ok ? '' : 'Revoke this app manually in Discord Settings > Authorized Apps.' });
      } catch (error) {
        sendOAuth(request, { ok: false, status: Number(error?.status) || 0, revoked, remaining: -1, message: 'Revoke this app manually in Discord Settings > Authorized Apps.' });
      }
    })();
    return true;
  }

  window.__nonquestEngine = { sync, call, claimed, status, oauthSnapshot, oauthStart, oauthRevoke };
  watchSignedOut();
  poll();
})();
