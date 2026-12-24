(function nonquestEngine() {
  if (window.__nonquestEngine) {
    window.__nonquestEngine.sync();
    return;
  }
  const bridge = window.nonquestBridge;
  if (!bridge) return;

  /*__QUESTS__*/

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
    for (const modules of loadedModules()) {
      for (const module of modules) {
        try {
          for (const value of moduleValues(module)) {
            const guild = Object.values(value.getAllGuilds?.() || {}).find((entry) => entry?.VOCAL?.[0]?.channel);
            const id = guild ? guild.VOCAL[0].channel.id : value.getSortedPrivateChannels?.()[0]?.id;
            if (/^\d+$/.test(id)) return guild ? `guild:${guild.id}:${id}` : `call:${id}`;
          }
        } catch {}
      }
    }
    return '';
  }

  const gameProcess = (id) => processes.get(id) ?? processes.set(id, 1000 + Math.floor(Math.random() * 30000)).get(id);

  function heartbeatTarget(id, quest) {
    const tasks = Object.values((quest.config.task_config_v2 || quest.config.task_config)?.tasks || {});
    const application = String(tasks.find((task) => task?.applications?.[0]?.id)?.applications[0].id || quest.config.application?.id || '');
    const call = /^(PLAY|STREAM)_ON_/.test(mainTask(quest.config)) ? `call:${gameProcess(id)}` : activityCall();
    return application && call && { stream_key: `${call}:${discord.users.getCurrentUser().id}`, application_id: application };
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
      return Number(response?.body?.totalBalance || response?.body?.total_balance || response?.body?.balance) || 0;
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
    if (!user) {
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
      return target ? { path: 'heartbeat', body: { ...target, terminal: !!terminal } } : null;
    }
  };

  const sealed = (quest) => quest.traffic_metadata_sealed || quest.config?.traffic_metadata_sealed || null;

  function readReply(config, status, body) {
    const user = body?.user_status || body || {};
    return {
      status: Number(status) || 0,
      value: bestProgress(questTasks(config), mainTask(config), user.progress),
      completed: !!user.completed_at,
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
    if (!made) {
      answer(404, { message: 'This quest needs a voice channel or a direct message on your account.' });
      return true;
    }
    const { path, body } = made;
    discord.api.post({ url: `/quests/${id}/${path}`, body }).then(
      (response) => answer(response?.status ?? 200, response?.body),
      (error) => answer(error?.status, error?.body)
    );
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

  window.__nonquestEngine = { sync, call, claimed };
  poll();
})();
