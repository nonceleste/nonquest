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

module.exports = { normalizeQuest, normalizeQuests, mainTask, videoId };
