import { initializeApp } from "https://www.gstatic.com/firebasejs/10.14.1/firebase-app.js";
import {
  getAuth,
  onAuthStateChanged,
  signInWithPopup,
  GoogleAuthProvider,
  signInWithEmailAndPassword,
  createUserWithEmailAndPassword,
  sendPasswordResetEmail,
  signOut
} from "https://www.gstatic.com/firebasejs/10.14.1/firebase-auth.js";
import {
  getFirestore,
  collection,
  doc,
  onSnapshot,
  setDoc,
  deleteDoc,
  serverTimestamp
} from "https://www.gstatic.com/firebasejs/10.14.1/firebase-firestore.js";
import {
  FIREBASE_CONFIG,
  FIRESTORE_DATABASE_ID,
  clearChildren,
  createEl
} from "/firebase-config.js";

const app = initializeApp(FIREBASE_CONFIG);
const auth = getAuth(app);
const db = getFirestore(app, FIRESTORE_DATABASE_ID);

// =========================================================================
// Security & Formatting Helpers
// =========================================================================
function safeMediaUrl(raw) {
  if (!raw) return "";
  const trimmed = String(raw).trim();
  if (trimmed.startsWith("blob:")) return trimmed;
  try {
    const parsed = new URL(trimmed);
    if (parsed.protocol === "https:" || parsed.protocol === "http:") {
      return parsed.href;
    }
  } catch (_) {}
  return "";
}

function formatTime(seconds) {
  if (!Number.isFinite(seconds) || seconds < 0) return "0:00";
  const total = Math.floor(seconds);
  const h = Math.floor(total / 3600);
  const m = Math.floor((total % 3600) / 60);
  const s = total % 60;
  if (h > 0) return `${h}:${String(m).padStart(2, "0")}:${String(s).padStart(2, "0")}`;
  return `${m}:${String(s).padStart(2, "0")}`;
}

function formatBytes(bytes) {
  if (!Number.isFinite(bytes) || bytes <= 0) return "0 MB";
  if (bytes >= 1024 * 1024 * 1024) return `${(bytes / (1024 * 1024 * 1024)).toFixed(2)} GB`;
  if (bytes >= 1024 * 1024) return `${(bytes / (1024 * 1024)).toFixed(1)} MB`;
  return `${Math.max(1, Math.round(bytes / 1024))} KB`;
}

async function sha256Hex(text) {
  const data = new TextEncoder().encode(`xtreamgo_pc_v1:${text}`);
  const digest = await crypto.subtle.digest("SHA-256", data);
  return Array.from(new Uint8Array(digest))
    .map((b) => b.toString(16).padStart(2, "0"))
    .join("");
}

const PARENTAL_ENABLED_KEY = "xtreamgo_parental_enabled";
const PARENTAL_HASH_KEY = "xtreamgo_parental_hash";
const PREFS_KEY = "xtreamgo_viewer_prefs";

function loadLocalPrefs() {
  try {
    const raw = localStorage.getItem(PREFS_KEY);
    if (raw) return JSON.parse(raw);
  } catch (_) {}
  return { streamingQuality: "Auto (Best)", audioLanguage: "Hindi / English" };
}

function saveLocalPrefs(prefs) {
  try { localStorage.setItem(PREFS_KEY, JSON.stringify(prefs)); } catch (_) {}
}

function isParentalEnabled() {
  try {
    return localStorage.getItem(PARENTAL_ENABLED_KEY) === "1" && Boolean(localStorage.getItem(PARENTAL_HASH_KEY));
  } catch (_) {
    return false;
  }
}

// =========================================================================
// IndexedDB Strict In-App Private Offline Storage
// =========================================================================
const OFFLINE_DB_NAME = "xtreamgo_offline_db";
const OFFLINE_DB_VER = 1;
const STORE_META = "meta";
const STORE_BLOBS = "media";

let offlineDbPromise = null;
function getOfflineDb() {
  if (offlineDbPromise) return offlineDbPromise;
  offlineDbPromise = new Promise((resolve, reject) => {
    const req = indexedDB.open(OFFLINE_DB_NAME, OFFLINE_DB_VER);
    req.onupgradeneeded = () => {
      const dbRef = req.result;
      if (!dbRef.objectStoreNames.contains(STORE_META)) {
        dbRef.createObjectStore(STORE_META, { keyPath: "key" });
      }
      if (!dbRef.objectStoreNames.contains(STORE_BLOBS)) {
        dbRef.createObjectStore(STORE_BLOBS);
      }
    };
    req.onsuccess = () => resolve(req.result);
    req.onerror = () => reject(req.error);
  });
  return offlineDbPromise;
}

async function idbGetAllMeta() {
  try {
    const dbRef = await getOfflineDb();
    return new Promise((resolve, reject) => {
      const tx = dbRef.transaction(STORE_META, "readonly");
      const req = tx.objectStore(STORE_META).getAll();
      req.onsuccess = () => resolve(req.result || []);
      req.onerror = () => reject(req.error);
    });
  } catch (_) {
    return [];
  }
}

async function idbPutMeta(record) {
  const dbRef = await getOfflineDb();
  return new Promise((resolve, reject) => {
    const tx = dbRef.transaction(STORE_META, "readwrite");
    tx.objectStore(STORE_META).put(record);
    tx.oncomplete = () => resolve();
    tx.onerror = () => reject(tx.error);
  });
}

async function idbPutBlob(key, blob) {
  const dbRef = await getOfflineDb();
  return new Promise((resolve, reject) => {
    const tx = dbRef.transaction(STORE_BLOBS, "readwrite");
    tx.objectStore(STORE_BLOBS).put(blob, key);
    tx.oncomplete = () => resolve();
    tx.onerror = () => reject(tx.error);
  });
}

async function idbGetBlob(key) {
  try {
    const dbRef = await getOfflineDb();
    return new Promise((resolve, reject) => {
      const tx = dbRef.transaction(STORE_BLOBS, "readonly");
      const req = tx.objectStore(STORE_BLOBS).get(key);
      req.onsuccess = () => resolve(req.result || null);
      req.onerror = () => reject(req.error);
    });
  } catch (_) {
    return null;
  }
}

async function idbDeleteRecord(key) {
  const dbRef = await getOfflineDb();
  return new Promise((resolve, reject) => {
    const tx = dbRef.transaction([STORE_META, STORE_BLOBS], "readwrite");
    tx.objectStore(STORE_META).delete(key);
    tx.objectStore(STORE_BLOBS).delete(key);
    tx.oncomplete = () => resolve();
    tx.onerror = () => reject(tx.error);
  });
}

function makeDownloadKey(seriesId, episodeNumber = 0) {
  return episodeNumber > 0 ? `${seriesId}__ep_${episodeNumber}` : `${seriesId}__movie`;
}

// =========================================================================
// App State
// =========================================================================
const state = {
  user: null,
  tab: "ALL",
  categoryFilter: "ALL",
  providerFilter: new URLSearchParams(window.location.search).get("provider") || "",
  liveCountryFilter: "ALL",
  livePillFilter: "All",
  liveSearch: "",
  search: "",
  catalog: [],
  channels: [],
  categories: [],
  heroBanners: [],
  heroIndex: 0,
  favorites: new Map(),
  history: [],
  profile: null,
  prefs: loadLocalPrefs(),
  banner: null,
  isSignUp: false,
  isOnline: navigator.onLine,
  unsubs: [],
  hasAuthInit: false,
  lastUid: null,
  // Offline downloads
  offlineMeta: new Map(), // key -> meta record
  activeAborts: new Map(), // key -> AbortController
  expandedFolders: new Set(),
  selectedParts: new Set(), // episodeNumber values in detail modal
  // Player
  hlsInstance: null,
  activeObjectUrl: null,
  activePlayerItem: null,
  activePlayerEpisode: null,
  activeSeriesEpisodes: [],
  portraitMode: true,
  isSeeking: false,
  historySyncTimer: null,
  iframeTimeoutTimer: null,
  activeFallbacks: [],
  activeFallbackIndex: 0,
  heroTimer: null,
  activeDetailItem: null,
  controlsHideTimer: null,
  playerLocked: false,
  selectedQualityLabel: "Auto"
};



const ALLOWED_EMBED_HOSTS = [
  "vidsrc.sh",
  "vidsrc.to",
  "vidsrc.me",
  "vidsrc.cc",
  "vidsrc.xyz"
];

const PRIVATE_HOST_RE = /^(localhost|127\.\d+\.\d+\.\d+|10\.\d+\.\d+\.\d+|192\.168\.\d+\.\d+|172\.(1[6-9]|2\d|3[01])\.\d+\.\d+|169\.254\.\d+\.\d+|0\.0\.0\.0|\[::1\])$/i;

function resolveStreamInput(rawInput, mediaType = "movie", season = 1, episode = 1) {
  const input = String(rawInput || "").trim();
  if (!input) throw new Error("Enter an IMDb ID, TMDB ID, or HTTPS URL.");
  const normalizedInputType = mediaType === "tv" || mediaType === "anime" ? mediaType : "movie";
  const routeType = normalizedInputType === "movie" ? "movie" : "tv";
  const s = Math.max(1, Number(season) || 1);
  const e = Math.max(1, Number(episode) || 1);

  if (/^tt\d{6,10}$/i.test(input)) {
    const id = input.toLowerCase();
    const build = (host) =>
      routeType === "tv"
        ? `https://${host}/embed/tv/${encodeURIComponent(id)}/${s}/${e}`
        : `https://${host}/embed/movie/${encodeURIComponent(id)}`;
    return {
      id,
      mediaType: normalizedInputType,
      sourceProvider: "vidsrc",
      playbackType: "iframe",
      streamUrl: build(ALLOWED_EMBED_HOSTS[0]),
      supportsOfflineDownload: false,
      metadata: { title: `Stream ${id.toUpperCase()}`, year: new Date().getFullYear(), duration: 0, imdbId: id },
      fallbacks: [
        { label: "Primary (vidsrc.sh)", playbackType: "iframe", streamUrl: build(ALLOWED_EMBED_HOSTS[0]) },
        { label: "Backup (vidsrc.to)", playbackType: "iframe", streamUrl: build(ALLOWED_EMBED_HOSTS[1]) }
      ]
    };
  }

  if (/^\d{1,9}$/.test(input)) {
    const id = input;
    const build = (host) =>
      routeType === "tv"
        ? `https://${host}/embed/tv/${encodeURIComponent(id)}/${s}/${e}`
        : `https://${host}/embed/movie/${encodeURIComponent(id)}`;
    return {
      id: `tmdb_${id}`,
      mediaType: normalizedInputType,
      sourceProvider: "vidsrc",
      playbackType: "iframe",
      streamUrl: build(ALLOWED_EMBED_HOSTS[0]),
      supportsOfflineDownload: false,
      metadata: { title: `TMDB #${id}`, year: new Date().getFullYear(), duration: 0, tmdbId: Number(id) },
      fallbacks: [
        { label: "Primary (vidsrc.sh)", playbackType: "iframe", streamUrl: build(ALLOWED_EMBED_HOSTS[0]) },
        { label: "Backup (vidsrc.to)", playbackType: "iframe", streamUrl: build(ALLOWED_EMBED_HOSTS[1]) }
      ]
    };
  }

  let parsed;
  try {
    parsed = new URL(input);
  } catch {
    throw new Error("Malformed input. Use an IMDb ID (tt1300854), TMDB ID (68721), or HTTPS URL.");
  }
  if (parsed.protocol !== "https:") throw new Error("Only HTTPS URLs are permitted.");
  if (parsed.username || parsed.password) throw new Error("Credentials inside URLs are blocked.");
  const host = parsed.hostname.toLowerCase();
  if (PRIVATE_HOST_RE.test(host) || host.endsWith(".local") || host.endsWith(".internal")) {
    throw new Error("Private or loopback hosts are blocked.");
  }

  const pathAndSearch = parsed.pathname + parsed.search;
  if (/\.m3u8(\?.*)?$/i.test(pathAndSearch) || /\.(mp4|m4v|webm)(\?.*)?$/i.test(pathAndSearch)) {
    return {
      id: `direct_${Date.now()}`,
      mediaType: normalizedInputType,
      sourceProvider: "direct_licensed",
      playbackType: /\.m3u8(\?.*)?$/i.test(pathAndSearch) ? "hls" : "mp4",
      streamUrl: parsed.href,
      supportsOfflineDownload: false,
      metadata: { title: decodeURIComponent(parsed.pathname.split("/").pop() || "Licensed Stream"), year: new Date().getFullYear(), duration: 0 },
      fallbacks: []
    };
  }

  const allowed = ALLOWED_EMBED_HOSTS.some((h) => host === h || host.endsWith(`.${h}`));
  if (!allowed) {
    throw new Error(`Embed domain "${host}" is not permitted. Only trusted vidsrc embeds are allowed.`);
  }
  return {
    id: `vidsrc_${host}`,
    mediaType: normalizedInputType,
    sourceProvider: "vidsrc",
    playbackType: "iframe",
    streamUrl: parsed.href,
    supportsOfflineDownload: false,
    metadata: { title: `Streaming (${host})`, year: new Date().getFullYear(), duration: 0 },
    fallbacks: []
  };
}

// =========================================================================
// DOM Element References
// =========================================================================
const els = {
  parentalLockScreen: document.getElementById("parentalLockScreen"),
  parentalUnlockForm: document.getElementById("parentalUnlockForm"),
  parentalUnlockInput: document.getElementById("parentalUnlockInput"),
  parentalLockError: document.getElementById("parentalLockError"),
  parentalSignOutBtn: document.getElementById("parentalSignOutBtn"),
  brandHomeBtn: document.getElementById("brandHomeBtn"),
  navTabs: document.getElementById("navTabs"),
  mobileNav: document.getElementById("mobileNav"),
  networkDot: document.getElementById("networkDot"),
  networkLabel: document.getElementById("networkLabel"),
  openApkModalBtn: document.getElementById("openApkModalBtn"),
  footerApkBtn: document.getElementById("footerApkBtn"),
  footerPrivacyBtn: document.getElementById("footerPrivacyBtn"),
  authActionBtn: document.getElementById("authActionBtn"),
  authAvatarText: document.getElementById("authAvatarText"),
  navSearchWrap: document.getElementById("navSearchWrap"),
  navSearchToggleBtn: document.getElementById("navSearchToggleBtn"),
  navSearchInput: document.getElementById("navSearchInput"),
  navNotifBtn: document.getElementById("navNotifBtn"),
  notifPopover: document.getElementById("notifPopover"),
  notifBadgeDot: document.getElementById("notifBadgeDot"),
  notifCountText: document.getElementById("notifCountText"),
  notifList: document.getElementById("notifList"),
  mobileQuickPills: document.getElementById("mobileQuickPills"),
  continueWatchingHost: document.getElementById("continueWatchingHost"),
  announcementBar: document.getElementById("announcementBar"),
  announcementTitle: document.getElementById("announcementTitle"),
  announcementMessage: document.getElementById("announcementMessage"),
  toolbarWrap: document.getElementById("toolbarWrap"),
  searchInput: document.getElementById("searchInput"),
  openResolverBtn: document.getElementById("openResolverBtn"),
  categoryFilterRow: document.getElementById("categoryFilterRow"),
  cloudErrorBanner: document.getElementById("cloudErrorBanner"),
  cloudErrorText: document.getElementById("cloudErrorText"),
  retryCloudSyncBtn: document.getElementById("retryCloudSyncBtn"),
  heroContainer: document.getElementById("heroContainer"),
  liveTvHeader: document.getElementById("liveTvHeader"),
  liveSearchInput: document.getElementById("liveSearchInput"),
  liveFilterRow: document.getElementById("liveFilterRow"),
  platformRailSection: document.getElementById("platformRailSection"),
  contentSections: document.getElementById("contentSections"),
  // Auth Modal
  authModal: document.getElementById("authModal"),
  authModalTitle: document.getElementById("authModalTitle"),
  closeAuthModal: document.getElementById("closeAuthModal"),
  authStatus: document.getElementById("authStatus"),
  emailAuthForm: document.getElementById("emailAuthForm"),
  authEmail: document.getElementById("authEmail"),
  authPassword: document.getElementById("authPassword"),
  emailSubmitBtn: document.getElementById("emailSubmitBtn"),
  toggleAuthModeBtn: document.getElementById("toggleAuthModeBtn"),
  forgotPasswordBtn: document.getElementById("forgotPasswordBtn"),
  modalGoogleBtn: document.getElementById("modalGoogleBtn"),
  // Detail Modal
  detailModal: document.getElementById("detailModal"),
  detailTitle: document.getElementById("detailTitle"),
  detailPoster: document.getElementById("detailPoster"),
  detailBadges: document.getElementById("detailBadges"),
  detailMeta: document.getElementById("detailMeta"),
  detailSynopsis: document.getElementById("detailSynopsis"),
  detailCredits: document.getElementById("detailCredits"),
  detailWatchBtn: document.getElementById("detailWatchBtn"),
  detailFavBtn: document.getElementById("detailFavBtn"),
  detailDownloadBtn: document.getElementById("detailDownloadBtn"),
  detailStreamingOnlyBadge: document.getElementById("detailStreamingOnlyBadge"),
  detailMovieProgressWrap: document.getElementById("detailMovieProgressWrap"),
  detailMovieProgressFill: document.getElementById("detailMovieProgressFill"),
  detailMovieProgressText: document.getElementById("detailMovieProgressText"),
  detailEpisodesWrap: document.getElementById("detailEpisodesWrap"),
  detailEpisodesList: document.getElementById("detailEpisodesList"),
  selectAllPartsBtn: document.getElementById("selectAllPartsBtn"),
  downloadSelectedPartsBtn: document.getElementById("downloadSelectedPartsBtn"),
  downloadAllPartsBtn: document.getElementById("downloadAllPartsBtn"),
  closeDetailModal: document.getElementById("closeDetailModal"),
  // Player Modal
  playerModal: document.getElementById("playerModal"),
  playerTitle: document.getElementById("playerTitle"),
  playerSubtitle: document.getElementById("playerSubtitle"),
  playerSourceBadge: document.getElementById("playerSourceBadge"),
  goLiveBtn: document.getElementById("goLiveBtn"),
  closePlayerModal: document.getElementById("closePlayerModal"),
  videoStage: document.getElementById("videoStage"),
  hlsVideo: document.getElementById("hlsVideo"),
  embedFrame: document.getElementById("embedFrame"),
  iframeLoadingOverlay: document.getElementById("iframeLoadingOverlay"),
  iframeTimeoutBar: document.getElementById("iframeTimeoutBar"),
  iframeRetryBtn: document.getElementById("iframeRetryBtn"),
  iframeSwitchBtn: document.getElementById("iframeSwitchBtn"),
  liveQuickSwitcher: document.getElementById("liveQuickSwitcher"),
  playerFallbackRow: document.getElementById("playerFallbackRow"),
  orientationToggleBtn: document.getElementById("orientationToggleBtn"),
  playerControlsBar: document.getElementById("playerControlsBar"),
  playerCenterControls: document.getElementById("playerCenterControls"),
  playerCenterBackBtn: document.getElementById("playerCenterBackBtn"),
  playerCenterPlayBtn: document.getElementById("playerCenterPlayBtn"),
  playerCenterPlayIcon: document.getElementById("playerCenterPlayIcon"),
  playerCenterPauseIcon: document.getElementById("playerCenterPauseIcon"),
  playerCenterFwdBtn: document.getElementById("playerCenterFwdBtn"),
  seekRow: document.getElementById("seekRow"),
  timelineTrackWrap: document.getElementById("timelineTrackWrap"),
  playerBufferBar: document.getElementById("playerBufferBar"),
  playerPlayedBar: document.getElementById("playerPlayedBar"),
  scrubPreviewBox: document.getElementById("scrubPreviewBox"),
  scrubPreviewImg: document.getElementById("scrubPreviewImg"),
  scrubPreviewTime: document.getElementById("scrubPreviewTime"),
  playerCurrentTime: document.getElementById("playerCurrentTime"),
  playerSeekbar: document.getElementById("playerSeekbar"),
  playerDuration: document.getElementById("playerDuration"),
  playerSkipBackBtn: document.getElementById("playerSkipBackBtn"),
  playerPlayPauseBtn: document.getElementById("playerPlayPauseBtn"),
  playerSkipFwdBtn: document.getElementById("playerSkipFwdBtn"),
  playerNextEpBtn: document.getElementById("playerNextEpBtn"),
  playerSpeedSelect: document.getElementById("playerSpeedSelect"),
  playerVolumeSlider: document.getElementById("playerVolumeSlider"),
  volIconOn: document.getElementById("volIconOn"),
  volIconOff: document.getElementById("volIconOff"),
  playerMuteLabel: document.getElementById("playerMuteLabel"),
  playerCastBtn: document.getElementById("playerCastBtn"),
  playerTopSubsBtn: document.getElementById("playerTopSubsBtn"),
  playerSubsBtn: document.getElementById("playerSubsBtn"),
  playerSettingsBtn: document.getElementById("playerSettingsBtn"),
  playerQualityPopover: document.getElementById("playerQualityPopover"),
  playerQualityList: document.getElementById("playerQualityList"),
  playerSubsPopover: document.getElementById("playerSubsPopover"),
  playerAudioList: document.getElementById("playerAudioList"),
  playerSubtitleList: document.getElementById("playerSubtitleList"),
  playerEpisodesBtn: document.getElementById("playerEpisodesBtn"),
  playerEpisodesDrawer: document.getElementById("playerEpisodesDrawer"),
  playerEpisodesDrawerList: document.getElementById("playerEpisodesDrawerList"),
  closeEpisodesDrawerBtn: document.getElementById("closeEpisodesDrawerBtn"),
  playerDownloadBtn: document.getElementById("playerDownloadBtn"),
  playerLockBtn: document.getElementById("playerLockBtn"),
  playerLockOverlay: document.getElementById("playerLockOverlay"),
  playerUnlockBtn: document.getElementById("playerUnlockBtn"),
  playerPipBtn: document.getElementById("playerPipBtn"),
  playerMuteBtn: document.getElementById("playerMuteBtn"),
  playerFullscreenBtn: document.getElementById("playerFullscreenBtn"),
  playerStatus: document.getElementById("playerStatus"),
  // Parental Setup Modal
  parentalSetupModal: document.getElementById("parentalSetupModal"),
  closeParentalSetupBtn: document.getElementById("closeParentalSetupBtn"),
  parentalSetupForm: document.getElementById("parentalSetupForm"),
  parentalNewPassword: document.getElementById("parentalNewPassword"),
  parentalSetupErr: document.getElementById("parentalSetupErr"),
  disableParentalBtn: document.getElementById("disableParentalBtn"),
  // APK Modal
  apkModal: document.getElementById("apkModal"),
  closeApkModalBtn: document.getElementById("closeApkModalBtn"),
  copyApkLinkBtn: document.getElementById("copyApkLinkBtn"),
  apkDownloadAnchor: document.getElementById("apkDownloadAnchor"),
  installTabMobile: document.getElementById("installTabMobile"),
  installTabTv: document.getElementById("installTabTv"),
  installStepsBox: document.getElementById("installStepsBox"),
  // Privacy Modal
  privacyModal: document.getElementById("privacyModal"),
  closePrivacyModalBtn: document.getElementById("closePrivacyModalBtn"),
  // Resolver Modal
  resolverModal: document.getElementById("resolverModal"),
  closeResolverModalBtn: document.getElementById("closeResolverModalBtn"),
  resolverForm: document.getElementById("resolverForm"),
  resolverInput: document.getElementById("resolverInput"),
  resolverMediaType: document.getElementById("resolverMediaType"),
  resolverSeason: document.getElementById("resolverSeason"),
  resolverEpisode: document.getElementById("resolverEpisode"),
  resolverError: document.getElementById("resolverError"),
  toast: document.getElementById("toast")
};

let toastTimer = null;
function showToast(msg) {
  if (!els.toast) return;
  els.toast.textContent = msg;
  els.toast.classList.remove("hidden");
  clearTimeout(toastTimer);
  toastTimer = setTimeout(() => els.toast.classList.add("hidden"), 3000);
}

function updateNetworkUi() {
  state.isOnline = navigator.onLine;
  els.networkDot.classList.toggle("offline", !state.isOnline);
  els.networkLabel.textContent = state.isOnline ? "Online" : "Offline";
}

function showCloudError(err) {
  if (!state.isOnline) return;
  els.cloudErrorText.textContent = `Cloud sync issue: ${err?.message || "Unable to load catalog."}`;
  els.cloudErrorBanner.classList.remove("hidden");
}

function clearCloudError() {
  els.cloudErrorBanner.classList.add("hidden");
}

// =========================================================================
// Parental Control Reopen Lock
// =========================================================================
function checkParentalLockOnOpen() {
  if (isParentalEnabled()) {
    els.parentalLockScreen.classList.remove("hidden");
    els.parentalUnlockInput.value = "";
    els.parentalLockError.classList.add("hidden");
  }
}

els.parentalUnlockForm.addEventListener("submit", async (e) => {
  e.preventDefault();
  const entered = els.parentalUnlockInput.value;
  const savedHash = localStorage.getItem(PARENTAL_HASH_KEY) || "";
  const candidateHash = await sha256Hex(entered);
  if (candidateHash === savedHash) {
    els.parentalLockScreen.classList.add("hidden");
    els.parentalUnlockInput.value = "";
    els.parentalLockError.classList.add("hidden");
    showToast("XtreamGO unlocked");
  } else {
    els.parentalLockError.textContent = "Incorrect password. Please try again.";
    els.parentalLockError.classList.remove("hidden");
  }
});

els.parentalSignOutBtn.onclick = async () => {
  await signOut(auth).catch(() => {});
  els.parentalLockScreen.classList.add("hidden");
  showToast("Signed out");
};

function openParentalSetup() {
  els.parentalSetupErr.classList.add("hidden");
  els.parentalNewPassword.value = "";
  els.disableParentalBtn.classList.toggle("hidden", !isParentalEnabled());
  els.parentalSetupModal.classList.remove("hidden");
}

els.closeParentalSetupBtn.onclick = () => els.parentalSetupModal.classList.add("hidden");
els.parentalSetupForm.addEventListener("submit", async (e) => {
  e.preventDefault();
  const pw = els.parentalNewPassword.value;
  if (pw.length < 4) {
    els.parentalSetupErr.textContent = "Password must be at least 4 characters.";
    els.parentalSetupErr.classList.remove("hidden");
    return;
  }
  const hash = await sha256Hex(pw);
  localStorage.setItem(PARENTAL_HASH_KEY, hash);
  localStorage.setItem(PARENTAL_ENABLED_KEY, "1");
  if (state.user) {
    setDoc(doc(db, "users", state.user.uid), { parentalControlsEnabled: true, updatedAt: serverTimestamp() }, { merge: true }).catch(() => {});
  }
  els.parentalSetupModal.classList.add("hidden");
  showToast("Parental Control lock enabled");
  renderAll();
});

els.disableParentalBtn.onclick = () => {
  localStorage.removeItem(PARENTAL_ENABLED_KEY);
  localStorage.removeItem(PARENTAL_HASH_KEY);
  if (state.user) {
    setDoc(doc(db, "users", state.user.uid), { parentalControlsEnabled: false, updatedAt: serverTimestamp() }, { merge: true }).catch(() => {});
  }
  els.parentalSetupModal.classList.add("hidden");
  showToast("Parental Control disabled");
  renderAll();
};

// =========================================================================
// Offline Storage Sync & Download Engine (IndexedDB)
// =========================================================================
async function loadOfflineMeta() {
  const rows = await idbGetAllMeta();
  const next = new Map();
  rows.forEach((r) => next.set(r.key, r));
  state.offlineMeta = next;
}

function getSortedEpisodes(item) {
  if (!Array.isArray(item?.episodes)) return [];
  return [...item.episodes].sort((a, b) => Number(a.episodeNumber || 0) - Number(b.episodeNumber || 0));
}

function getOfflinePartCount(seriesId) {
  let count = 0;
  state.offlineMeta.forEach((m) => {
    if (m.seriesId === seriesId && m.status === "COMPLETED") count++;
  });
  return count;
}

function isPartDownloaded(seriesId, episodeNumber = 0) {
  const rec = state.offlineMeta.get(makeDownloadKey(seriesId, episodeNumber));
  return rec && rec.status === "COMPLETED";
}

async function hasEnoughStorage(minBytes = 25 * 1024 * 1024) {
  if (navigator.storage && typeof navigator.storage.estimate === "function") {
    try {
      const est = await navigator.storage.estimate();
      if (Number.isFinite(est.quota) && Number.isFinite(est.usage)) {
        const free = est.quota - est.usage;
        if (free < minBytes) {
          showToast(`Low device storage (${formatBytes(free)} free). Delete downloads to free space.`);
          return false;
        }
      }
    } catch (_) {}
  }
  return true;
}

async function startOfflineDownload({ seriesItem, episode = null }) {
  const epNum = episode ? Number(episode.episodeNumber || 1) : 0;
  const key = makeDownloadKey(seriesItem.id, epNum);
  const rawUrl = episode ? episode.videoUrl : seriesItem.videoUrl;
  const url = safeMediaUrl(rawUrl);

  if (!url) {
    showToast("No direct downloadable video URL found for this item.");
    return;
  }
  if (url.toLowerCase().includes(".m3u8")) {
    showToast("HLS (.m3u8) streams require the XtreamGO Android app for offline download.");
    return;
  }
  if (state.activeAborts.has(key)) return;
  if (!(await hasEnoughStorage())) return;

  const controller = new AbortController();
  state.activeAborts.set(key, controller);

  const meta = {
    key,
    seriesId: seriesItem.id,
    seriesTitle: seriesItem.title || "Untitled",
    type: seriesItem.type || (episode ? "SHORT_DRAMA" : "MOVIE"),
    posterUrl: safeMediaUrl(seriesItem.posterUrl || seriesItem.backdropUrl || ""),
    episodeNumber: epNum,
    episodeTitle: episode ? (episode.title || `Part ${epNum}`) : "",
    totalEpisodes: episode ? getSortedEpisodes(seriesItem).length : 1,
    videoUrl: url,
    status: "DOWNLOADING",
    progress: 0,
    bytesLoaded: 0,
    totalBytes: 0,
    error: "",
    updatedAtMs: Date.now()
  };

  state.offlineMeta.set(key, meta);
  await idbPutMeta(meta).catch(() => {});
  refreshDownloadViews();

  try {
    const res = await fetch(url, { signal: controller.signal });
    if (!res.ok) throw new Error(`HTTP ${res.status}`);
    const total = Number(res.headers.get("Content-Length") || 0);
    meta.totalBytes = total;

    const chunks = [];
    let loaded = 0;
    const reader = res.body ? res.body.getReader() : null;

    if (reader) {
      let lastUiTick = 0;
      while (true) {
        const { done, value } = await reader.read();
        if (done) break;
        chunks.push(value);
        loaded += value.byteLength;
        meta.bytesLoaded = loaded;
        meta.progress = total > 0 ? Math.min(99, Math.round((loaded / total) * 100)) : 50;
        const now = Date.now();
        if (now - lastUiTick > 160) {
          lastUiTick = now;
          state.offlineMeta.set(key, { ...meta });
          refreshDownloadViews();
        }
      }
    } else {
      const buf = await res.arrayBuffer();
      chunks.push(new Uint8Array(buf));
      loaded = buf.byteLength;
      meta.bytesLoaded = loaded;
    }

    const mime = res.headers.get("Content-Type") || "video/mp4";
    const blob = new Blob(chunks, { type: mime });
    await idbPutBlob(key, blob);

    meta.status = "COMPLETED";
    meta.progress = 100;
    meta.bytesLoaded = blob.size;
    meta.totalBytes = blob.size;
    meta.updatedAtMs = Date.now();
    state.offlineMeta.set(key, { ...meta });
    await idbPutMeta(meta);
    showToast(`Saved offline: ${episode ? `${meta.seriesTitle} • Part ${epNum}` : meta.seriesTitle}`);
  } catch (err) {
    if (err?.name === "AbortError") {
      meta.status = "PAUSED";
      meta.error = "Paused";
    } else {
      meta.status = "FAILED";
      meta.error = err?.message || "CORS or network error";
    }
    meta.updatedAtMs = Date.now();
    state.offlineMeta.set(key, { ...meta });
    await idbPutMeta(meta).catch(() => {});
  } finally {
    state.activeAborts.delete(key);
    refreshDownloadViews();
  }
}

function pauseOfflineDownload(key) {
  const ctrl = state.activeAborts.get(key);
  if (ctrl) {
    ctrl.abort();
  }
}

async function deleteOfflineItem(key) {
  pauseOfflineDownload(key);
  state.offlineMeta.delete(key);
  await idbDeleteRecord(key).catch(() => {});
  refreshDownloadViews();
  showToast("Removed from offline storage");
}

async function deleteOfflineSeries(seriesId) {
  const keys = [];
  state.offlineMeta.forEach((m, k) => {
    if (m.seriesId === seriesId) keys.push(k);
  });
  for (const k of keys) {
    pauseOfflineDownload(k);
    state.offlineMeta.delete(k);
    await idbDeleteRecord(k).catch(() => {});
  }
  refreshDownloadViews();
  showToast("Deleted series offline files");
}

function refreshDownloadViews() {
  if (state.tab === "DOWNLOADS" || state.tab === "PROFILE") {
    renderAll();
  }
  if (!els.detailModal.classList.contains("hidden") && state.activeDetailItem) {
    renderDetailDownloadControls(state.activeDetailItem);
  }
}

// =========================================================================
// Firestore Live Sync (Viewer Read + Own User Profile/Favorites/History)
// =========================================================================
function stopListeners() {
  state.unsubs.forEach((fn) => {
    try { fn(); } catch (_) {}
  });
  state.unsubs = [];
}

let _renderRafId = 0;
function scheduleRenderAll() {
  if (_renderRafId) return;
  _renderRafId = requestAnimationFrame(() => {
    _renderRafId = 0;
    renderAll();
  });
}

function normalizeCatalogDoc(d) {
  const raw = d.data() || {};
  const rawType = String(raw.type || "MOVIE").trim().toUpperCase();
  const safeType = rawType === "SHORT_DRAMA" ? "SHORT_DRAMA" : "MOVIE";
  const safeRating = Number(raw.rating);
  return {
    id: d.id,
    ...raw,
    title: String(raw.title || raw.name || "Untitled").trim(),
    type: safeType,
    rating: Number.isFinite(safeRating) ? safeRating : 0,
    genres: Array.isArray(raw.genres) ? raw.genres.filter(Boolean).slice(0, 15) : [],
    categories: Array.isArray(raw.categories) ? raw.categories.filter(Boolean).slice(0, 15) : [],
    cast: Array.isArray(raw.cast) ? raw.cast.filter(Boolean) : [],
    castMembers: Array.isArray(raw.castMembers) ? raw.castMembers : [],
    episodes: Array.isArray(raw.episodes) ? raw.episodes.slice(0, 100) : [],
    isLive: false
  };
}

function startPublicListeners() {
  stopListeners();
  clearCloudError();

  state.unsubs.push(
    onSnapshot(
      collection(db, "catalog"),
      (snap) => {
        clearCloudError();
        state.catalog = snap.docs
          .map(normalizeCatalogDoc)
          .filter((item) => !item.isDeleted)
          .sort((a, b) => (b.updatedAtMs || b.createdAtMs || 0) - (a.updatedAtMs || a.createdAtMs || 0));
        scheduleRenderAll();
      },
      (err) => showCloudError(err)
    )
  );

  state.unsubs.push(
    onSnapshot(
      collection(db, "channels"),
      (snap) => {
        clearCloudError();
        state.channels = snap.docs
          .map((d) => {
            const raw = d.data() || {};
            return {
              id: d.id,
              ...raw,
              title: String(raw.name || d.id),
              posterUrl: raw.logo || "",
              videoUrl: raw.streamUrl || "",
              type: "LIVE_TV",
              isLive: true
            };
          })
          .filter((ch) => !ch.isDeleted)
          .sort((a, b) => {
            const pinDiff = (b.showFirstOnHome ? 1 : 0) - (a.showFirstOnHome ? 1 : 0);
            if (pinDiff !== 0) return pinDiff;
            return (b.updatedAtMs || b.createdAtMs || 0) - (a.updatedAtMs || a.createdAtMs || 0);
          });
        scheduleRenderAll();
      },
      (err) => showCloudError(err)
    )
  );

  state.unsubs.push(
    onSnapshot(
      collection(db, "categories"),
      (snap) => {
        clearCloudError();
        state.categories = snap.docs
          .map((d) => ({ id: d.id, ...d.data() }))
          .filter((c) => !c.isDeleted)
          .sort((a, b) => (a.order || 0) - (b.order || 0));
        renderCategoryFilters();
        scheduleRenderAll();
      },
      (err) => showCloudError(err)
    )
  );

  state.unsubs.push(
    onSnapshot(
      collection(db, "hero_banners"),
      (snap) => {
        state.heroBanners = snap.docs
          .map((d) => ({ id: d.id, ...d.data() }))
          .filter((b) => !b.isDeleted && safeMediaUrl(b.posterUrl))
          .sort((a, b) => Number(a.order || 99) - Number(b.order || 99));
        renderHeroCarousel();
      },
      () => {}
    )
  );

  state.unsubs.push(
    onSnapshot(
      doc(db, "app_config", "banner"),
      (snap) => {
        state.banner = snap.exists() ? snap.data() : null;
        renderBanner();
      },
      () => {}
    )
  );

  if (state.user) {
    state.unsubs.push(
      onSnapshot(
        collection(db, "users", state.user.uid, "favorites"),
        (snap) => {
          const next = new Map();
          snap.docs.forEach((d) => next.set(d.id, d.data()));
          state.favorites = next;
          if (state.tab === "FAVORITES" || state.tab === "PROFILE") renderAll();
        },
        () => {}
      )
    );
    state.unsubs.push(
      onSnapshot(
        collection(db, "users", state.user.uid, "history"),
        (snap) => {
          state.history = snap.docs
            .map((d) => ({ id: d.id, ...d.data() }))
            .sort((a, b) => {
              const ta = a.updatedAt?.toMillis?.() || 0;
              const tb = b.updatedAt?.toMillis?.() || 0;
              return tb - ta;
            });
          if (state.tab === "ALL" || state.tab === "PROFILE") renderAll();
        },
        () => {}
      )
    );
    state.unsubs.push(
      onSnapshot(
        doc(db, "users", state.user.uid),
        (snap) => {
          if (snap.exists()) {
            state.profile = snap.data();
            if (state.profile.streamingQuality) state.prefs.streamingQuality = state.profile.streamingQuality;
            if (state.profile.audioLanguage) state.prefs.audioLanguage = state.profile.audioLanguage;
            saveLocalPrefs(state.prefs);
            if (state.tab === "PROFILE") renderAll();
          }
        },
        () => {}
      )
    );
  }
}

// =========================================================================
// Rendering Helpers
// =========================================================================
function setActiveTab(tab) {
  state.tab = tab;
  state.categoryFilter = "ALL";
  els.navTabs?.querySelectorAll(".nav-pill").forEach((b) => b.classList.toggle("active", b.dataset.tab === tab));
  els.mobileNav?.querySelectorAll(".mobile-nav-btn").forEach((b) => b.classList.toggle("active", b.dataset.tab === tab));
  els.mobileQuickPills?.querySelectorAll(".quick-pill").forEach((b) => b.classList.toggle("active", b.dataset.quickTab === tab));
  const hideToolbar = tab === "DOWNLOADS" || tab === "PROFILE" || tab === "LIVE_TV";
  els.toolbarWrap.classList.toggle("hidden", hideToolbar);
  els.liveTvHeader?.classList.toggle("hidden", tab !== "LIVE_TV");
  if (tab === "LIVE_TV") renderLiveFilterPills();
  else renderCategoryFilters();
  renderAll();
  window.scrollTo({ top: 0, behavior: "smooth" });
}

function renderNotificationsPopover() {
  if (!els.notifList) return;
  const items = [];
  if (state.banner && state.banner.active && (state.banner.title || state.banner.message)) {
    items.push({
      title: state.banner.title || "XtreamGO Announcement",
      body: state.banner.message || ""
    });
  }
  const doneOffline = Array.from(state.offlineMeta.values()).filter((m) => m.status === "COMPLETED");
  if (doneOffline.length) {
    items.push({
      title: `${doneOffline.length} offline title(s) ready`,
      body: "Available anytime inside Downloads, even without internet."
    });
  }
  if (state.history.length) {
    const latest = state.history[0];
    items.push({
      title: "Pick up where you left off",
      body: latest.title ? `Resume watching ${latest.title}.` : "Resume your recent stream."
    });
  }
  els.notifBadgeDot?.classList.toggle("hidden", items.length === 0);
  if (els.notifCountText) els.notifCountText.textContent = `${items.length} update${items.length === 1 ? "" : "s"}`;
  clearChildren(els.notifList);
  if (!items.length) {
    const empty = createEl("div", "notif-item");
    empty.append(createEl("span", "notif-item-title", "All caught up"), createEl("span", "notif-item-body", "New announcements and download alerts will appear here."));
    els.notifList.appendChild(empty);
    return;
  }
  items.forEach((n) => {
    const row = createEl("div", "notif-item");
    row.append(createEl("span", "notif-item-title", n.title), createEl("span", "notif-item-body", n.body));
    els.notifList.appendChild(row);
  });
}

function updateAuthAvatar() {
  if (!els.authActionBtn) return;
  clearChildren(els.authActionBtn);
  if (state.user) {
    els.authActionBtn.title = `Profile (${state.user.displayName || state.user.email || "Member"})`;
    els.authActionBtn.setAttribute("aria-label", "Open Profile");
    const photo = safeMediaUrl(state.user.photoURL);
    if (photo) {
      const img = createEl("img");
      img.src = photo;
      img.alt = "Profile avatar";
      els.authActionBtn.appendChild(img);
    } else {
      const label = (state.user.displayName || state.user.email || "U").trim().slice(0, 2).toUpperCase();
      els.authActionBtn.appendChild(createEl("span", "", label));
    }
  } else {
    els.authActionBtn.title = "Sign In";
    els.authActionBtn.setAttribute("aria-label", "Sign In");
    els.authActionBtn.appendChild(createEl("span", "", "SI"));
  }
}

function renderBanner() {
  if (state.banner && state.banner.active && (state.banner.title || state.banner.message)) {
    els.announcementTitle.textContent = state.banner.title || "Notice";
    els.announcementMessage.textContent = state.banner.message || "";
    els.announcementBar.classList.remove("hidden");
  } else {
    els.announcementBar.classList.add("hidden");
  }
  renderNotificationsPopover();
}

const LIVE_PILLS = [];

function renderLiveFilterPills() {
  if (!els.liveFilterRow) return;
  clearChildren(els.liveFilterRow);
  state.livePillFilter = "All";
  if (!LIVE_PILLS.length) return;
  LIVE_PILLS.forEach((pill) => {
    const btn = createEl("button", `live-pill ${state.livePillFilter === pill ? "active" : ""}`, pill);
    btn.type = "button";
    btn.onclick = () => {
      state.livePillFilter = pill;
      renderLiveFilterPills();
      scheduleRenderAll();
    };
    els.liveFilterRow.appendChild(btn);
  });
}

function matchesLiveFilter(ch) {
  const q = (state.liveSearch || "").trim().toLowerCase();
  if (q && !(ch.title || ch.name || "").toLowerCase().includes(q)) return false;
  return true;
}

function renderCategoryFilters() {
  clearChildren(els.categoryFilterRow);
  if (state.tab === "LIVE_TV") {
    renderLiveFilterPills();
    return;
  }

  if (!state.categories.length) return;
  const allBtn = createEl("button", `filter-pill ${state.categoryFilter === "ALL" ? "active" : ""}`, "All");
  allBtn.type = "button";
  allBtn.onclick = () => {
    state.categoryFilter = "ALL";
    renderCategoryFilters();
    renderAll();
  };
  els.categoryFilterRow.appendChild(allBtn);

  state.categories.forEach((cat) => {
    const btn = createEl("button", `filter-pill ${state.categoryFilter === cat.name ? "active" : ""}`, cat.name);
    btn.type = "button";
    btn.onclick = () => {
      state.categoryFilter = cat.name;
      renderCategoryFilters();
      renderAll();
    };
    els.categoryFilterRow.appendChild(btn);
  });
}

function matchesSearchAndCategory(item) {
  const q = state.search.trim().toLowerCase();
  if (q) {
    const hay = [
      item.title || item.name,
      item.synopsis,
      item.director,
      item.country,
      item.language,
      item.provider,
      item.networkOwner,
      ...(item.genres || []),
      ...(item.categories || []),
      ...(item.cast || [])
    ].filter(Boolean).join(" ").toLowerCase();
    if (!hay.includes(q)) return false;
  }
  if (state.providerFilter) {
    const matchToken = state.providerFilter.toLowerCase();
    const itemTokens = [
      item.provider,
      item.networkOwner,
      ...(Array.isArray(item.providers) ? item.providers : []),
      ...(item.categories || [])
    ].filter(Boolean).map((v) => String(v).toLowerCase());
    if (!itemTokens.some((t) => t.includes(matchToken))) return false;
  }
  if (state.categoryFilter !== "ALL") {
    const target = state.categoryFilter.toLowerCase();
    const cats = [...(item.categories || []), ...(item.genres || []), item.category].filter(Boolean);
    if (!cats.some((c) => String(c).toLowerCase() === target)) return false;
  }
  if (state.tab === "LIVE_TV" && state.liveCountryFilter !== "ALL") {
    if ((item.country || "").toLowerCase() !== state.liveCountryFilter.toLowerCase()) return false;
  }
  return true;
}

function setProviderFilter(slug) {
  state.providerFilter = slug || "";
  try {
    const nextUrl = new URL(window.location.href);
    if (state.providerFilter) nextUrl.searchParams.set("provider", state.providerFilter);
    else nextUrl.searchParams.delete("provider");
    window.history.replaceState({}, "", nextUrl.toString());
  } catch (_) {}
  renderAll();
}

function renderPlatformRail() {
  // Removed third-party OTT platform logo rail per user request
}

function getHeroSlides() {
  if (state.tab === "ALL" && state.heroBanners.length) {
    return state.heroBanners.map((b) => ({
      isSlide: true,
      id: b.linkedMediaId || b.id,
      title: b.title || "Featured",
      synopsis: b.subtitle || "",
      posterUrl: b.posterUrl,
      badge: b.badgeText || "FEATURED",
      videoUrl: b.videoUrl || "",
      linkedMediaId: b.linkedMediaId || ""
    }));
  }
  const pool = state.tab === "MOVIE"
    ? state.catalog.filter((i) => i.type === "MOVIE")
    : state.tab === "SHORT_DRAMA"
      ? state.catalog.filter((i) => i.type === "SHORT_DRAMA")
      : state.tab === "LIVE_TV"
        ? state.channels
        : [...state.catalog, ...state.channels];
  const pinned = pool.filter((i) => i.showFirstOnHome).sort((a, b) => (a.pinOrder || a.homePriority || 99) - (b.pinOrder || b.homePriority || 99));
  return (pinned.length ? pinned : pool).slice(0, 5);
}

function renderHeroCarousel() {
  clearChildren(els.heroContainer);
  clearInterval(state.heroTimer);
  const setHeroActive = (active) => {
    document.body.classList.toggle("has-hero", Boolean(active));
  };
  if (["FAVORITES", "DOWNLOADS", "PROFILE", "LIVE_TV"].includes(state.tab)) {
    els.heroContainer.classList.add("hidden");
    setHeroActive(false);
    return;
  }
  const slides = getHeroSlides();
  if (!slides.length) {
    els.heroContainer.classList.add("hidden");
    setHeroActive(false);
    return;
  }
  if (state.heroIndex >= slides.length) state.heroIndex = 0;
  const current = slides[state.heroIndex];

  const billboard = createEl("div", "hero-billboard");
  const imgUrl = safeMediaUrl(current.backdropUrl || current.posterUrl);
  if (imgUrl) {
    const bgImg = createEl("img", "hero-billboard-bg");
    bgImg.src = imgUrl;
    bgImg.alt = current.title || "Featured";
    bgImg.fetchPriority = "high";
    billboard.appendChild(bgImg);
  }
  billboard.appendChild(createEl("div", "hero-billboard-scrim"));

  const inner = createEl("div", "hero-billboard-inner");
  const badges = createEl("div", "hero-badges");
  const typeLabel = current.isLive ? "LIVE TV" : current.type === "SHORT_DRAMA" ? "SHORT DRAMA" : current.type === "ANIME" ? "ANIME" : "FEATURED";
  const heroGenre = (current.genres || [])[0];
  badges.appendChild(createEl("span", "chip chip-red", current.badge || `XTREAMGO ORIGINAL • ${heroGenre ? heroGenre.toUpperCase() : typeLabel}`));
  if (Number.isFinite(Number(current.rating)) && Number(current.rating) > 0) {
    badges.appendChild(createEl("span", "chip chip-gold", `★ ${Number(current.rating).toFixed(1)}`));
  }

  const title = createEl("h1", "hero-title", current.title || current.name || "Featured");
  const metaParts = [current.year, current.duration || (current.episodes?.length ? `${current.episodes.length} Episodes` : ""), "Ultra HD", current.ageRating || "13+"].filter(Boolean);
  const meta = createEl("p", "hero-meta", metaParts.join("  •  "));
  const synopsis = createEl("p", "hero-synopsis", current.synopsis || "Stream directly on XtreamGO across Mobile, Tablet, MacBook, Linux & PC.");

  const actions = createEl("div", "hero-cta-row");
  const linkedItem = current.isSlide
    ? (state.catalog.find((c) => c.id === current.linkedMediaId) || state.channels.find((c) => c.id === current.linkedMediaId) || current)
    : current;

  const watchBtn = createEl("button", "btn btn-primary hero-cta-btn", "▶  Play");
  watchBtn.type = "button";
  watchBtn.onclick = () => openPlayer(linkedItem);
  actions.appendChild(watchBtn);

  if (linkedItem.id) {
    const inList = state.favorites.has(linkedItem.id);
    const listBtn = createEl("button", "btn hero-btn-glass hero-cta-btn", inList ? "✓  In My List" : "+  My List");
    listBtn.type = "button";
    listBtn.onclick = async () => {
      await toggleFavorite(linkedItem);
      listBtn.textContent = state.favorites.has(linkedItem.id) ? "✓  In My List" : "+  My List";
    };
    actions.appendChild(listBtn);
  }

  if (linkedItem.id && !linkedItem.isSlide) {
    const infoBtn = createEl("button", "btn hero-btn-glass hero-cta-btn", "ⓘ  More Info");
    infoBtn.type = "button";
    infoBtn.onclick = () => openDetail(linkedItem);
    actions.appendChild(infoBtn);
  }

  inner.append(badges, title);
  if (metaParts.length) inner.appendChild(meta);
  inner.append(synopsis, actions);
  billboard.appendChild(inner);

  if (slides.length > 1) {
    const prevBtn = createEl("button", "hero-side-arrow hero-side-prev", "‹");
    prevBtn.type = "button";
    prevBtn.setAttribute("aria-label", "Previous spotlight");
    prevBtn.onclick = () => {
      state.heroIndex = (state.heroIndex - 1 + slides.length) % slides.length;
      renderHeroCarousel();
    };
    const nextBtn = createEl("button", "hero-side-arrow hero-side-next", "›");
    nextBtn.type = "button";
    nextBtn.setAttribute("aria-label", "Next spotlight");
    nextBtn.onclick = () => {
      state.heroIndex = (state.heroIndex + 1) % slides.length;
      renderHeroCarousel();
    };
    const dots = createEl("div", "hero-dots-overlay");
    slides.forEach((_, idx) => {
      const dot = createEl("button", `hero-dot ${idx === state.heroIndex ? "active" : ""}`);
      dot.type = "button";
      dot.setAttribute("aria-label", `Spotlight ${idx + 1}`);
      dot.onclick = () => {
        state.heroIndex = idx;
        renderHeroCarousel();
      };
      dots.appendChild(dot);
    });
    billboard.append(prevBtn, nextBtn, dots);

    state.heroTimer = setInterval(() => {
      if (!document.hidden && els.playerModal.classList.contains("hidden")) {
        state.heroIndex = (state.heroIndex + 1) % slides.length;
        renderHeroCarousel();
      }
    }, 6500);
  }

  els.heroContainer.appendChild(billboard);
  els.heroContainer.classList.remove("hidden");
  setHeroActive(true);
}

function buildMediaCard(item, progressPct = 0) {
  const card = createEl("article", "media-card");
  card.onclick = () => openDetail(item);

  const frame = createEl("div", "poster-frame");
  const poster = safeMediaUrl(item.posterUrl || item.backdropUrl);
  if (poster) {
    const img = createEl("img");
    img.loading = "lazy";
    img.src = poster;
    img.alt = item.title || "Poster";
    frame.appendChild(img);
  } else {
    const ph = createEl("div", "", (item.title || "XG").slice(0, 2).toUpperCase());
    ph.style.cssText = "height:100%;display:grid;place-items:center;color:var(--gold-light);font-weight:800;font-size:22px;";
    frame.appendChild(ph);
  }

  const savedParts = getOfflinePartCount(item.id);
  if (savedParts > 0) {
    frame.appendChild(createEl("span", "card-badge offline", item.type === "SHORT_DRAMA" ? `${savedParts} Offline` : "Offline"));
  } else if (item.type === "SHORT_DRAMA") {
    const total = getSortedEpisodes(item).length;
    frame.appendChild(createEl("span", "card-badge", total ? `${total} Parts` : "Shorts"));
  }
  if (Number.isFinite(Number(item.rating)) && Number(item.rating) > 0) {
    frame.appendChild(createEl("span", "card-rating", Number(item.rating).toFixed(1)));
  }
  if (progressPct > 0) {
    const bar = createEl("div", "card-progress");
    const fill = createEl("span");
    fill.style.width = `${Math.min(100, Math.round(progressPct))}%`;
    bar.appendChild(fill);
    frame.appendChild(bar);
  }

  const body = createEl("div", "card-body");
  body.appendChild(createEl("div", "card-title", item.title));
  const sub = [item.year, item.duration || (item.genres || [])[0]].filter(Boolean).join(" • ") || (item.type === "SHORT_DRAMA" ? "Short Drama" : "Movie");
  body.appendChild(createEl("div", "card-sub", sub));
  card.append(frame, body);
  return card;
}

function buildLiveCard(ch) {
  const isActive = state.activePlayerItem?.id === ch.id && !els.playerModal.classList.contains("hidden");
  const card = createEl("button", `live-card ${isActive ? "active" : ""}`);
  card.type = "button";
  card.setAttribute("aria-label", `Watch ${ch.title || ch.name} live`);
  card.onclick = () => openPlayer(ch);

  const logo = createEl("div", "live-logo");
  const logoSrc = safeMediaUrl(ch.logo || ch.logoUrl);
  if (logoSrc) {
    const img = createEl("img");
    img.src = logoSrc;
    img.alt = ch.title || ch.name;
    img.loading = "lazy";
    logo.appendChild(img);
  } else {
    logo.textContent = (ch.title || ch.name || "TV").slice(0, 3).toUpperCase();
  }

  const label = createEl("span", "live-card-name", ch.title || ch.name || "LIVE");
  card.append(logo, label);
  return card;
}

function buildContinueWatchingCard(historyEntry, item) {
  const card = createEl("article", "cw-card");
  card.onclick = () => openPlayer(item);

  const thumb = createEl("div", "cw-thumb");
  const imgUrl = safeMediaUrl(item.backdropUrl || item.posterUrl || historyEntry.posterUrl);
  if (imgUrl) {
    const img = createEl("img");
    img.loading = "lazy";
    img.src = imgUrl;
    img.alt = item.title || historyEntry.title || "Continue Watching";
    thumb.appendChild(img);
  }
  thumb.appendChild(createEl("div", "cw-thumb-scrim"));

  const playBadge = createEl("div", "cw-play-badge", "▶");
  playBadge.setAttribute("aria-hidden", "true");
  thumb.appendChild(playBadge);

  const removeBtn = createEl("button", "cw-remove-btn", "×");
  removeBtn.type = "button";
  removeBtn.title = "Remove from Continue Watching";
  removeBtn.setAttribute("aria-label", `Remove ${item.title || "title"} from Continue Watching`);
  removeBtn.onclick = async (e) => {
    e.stopPropagation();
    const targetId = historyEntry.id || historyEntry.itemId || item.id;
    state.history = state.history.filter((h) => (h.id || h.itemId) !== targetId);
    if (state.user && targetId) {
      await deleteDoc(doc(db, "users", state.user.uid, "history", targetId)).catch(() => {});
    }
    showToast("Removed from Continue Watching");
    renderAll();
  };
  thumb.appendChild(removeBtn);

  const durMs = Number(historyEntry.durationMs || 0);
  const posMs = Number(historyEntry.playbackPositionMs || 0);
  const pct = durMs > 0 ? Math.min(100, Math.round((posMs / durMs) * 100)) : 20;
  const track = createEl("div", "cw-progress-track");
  const fill = createEl("div", "cw-progress-fill");
  fill.style.width = `${Math.max(4, pct)}%`;
  track.appendChild(fill);
  thumb.appendChild(track);

  const body = createEl("div", "cw-body");
  body.appendChild(createEl("div", "cw-title", item.title || historyEntry.title || "Untitled"));
  const epLabel = historyEntry.seasonNumber && historyEntry.episodeNumber
    ? `S${historyEntry.seasonNumber}:E${historyEntry.episodeNumber}`
    : (item.type === "SHORT_DRAMA" ? "Part 1" : "Resume");
  const remMin = durMs > posMs ? Math.max(1, Math.round((durMs - posMs) / 60000)) : 0;
  const subText = remMin > 0 ? `${epLabel} • ${remMin}m left` : `${epLabel} • ${pct}% watched`;
  body.appendChild(createEl("div", "cw-sub", subText));
  card.append(thumb, body);
  return card;
}

function renderContinueWatchingHost() {
  if (!els.continueWatchingHost) return;
  clearChildren(els.continueWatchingHost);
  const showHere = state.tab === "ALL" && !String(state.search || "").trim() && state.categoryFilter === "ALL" && state.history.length > 0;
  if (!showHere) {
    els.continueWatchingHost.classList.add("hidden");
    return;
  }
  const entries = state.history.slice(0, 12).map((h) => {
    const found = state.catalog.find((c) => c.id === h.itemId);
    const item = found || { id: h.itemId, title: h.title, posterUrl: h.posterUrl, type: h.category || "MOVIE" };
    return { h, item };
  }).filter((e) => e.item?.id);

  if (!entries.length) {
    els.continueWatchingHost.classList.add("hidden");
    return;
  }

  const sec = createEl("section", "section");
  const header = createEl("div", "section-header");
  const titleWrap = createEl("div", "section-title-wrap");
  titleWrap.append(createEl("span", "section-accent"), createEl("h2", "section-heading", "Continue Watching"));
  header.append(titleWrap, createEl("span", "section-count", `${entries.length} In Progress`));

  const wrap = createEl("div", "swimlane-wrap");
  const track = createEl("div", "swimlane-track cw-track");
  entries.forEach(({ h, item }) => track.appendChild(buildContinueWatchingCard(h, item)));

  const prevBtn = createEl("button", "swimlane-arrow swimlane-prev", "‹");
  prevBtn.type = "button";
  prevBtn.setAttribute("aria-label", "Scroll Continue Watching left");
  prevBtn.onclick = () => track.scrollBy({ left: -Math.max(320, track.clientWidth * 0.8), behavior: "smooth" });
  const nextBtn = createEl("button", "swimlane-arrow swimlane-next", "›");
  nextBtn.type = "button";
  nextBtn.setAttribute("aria-label", "Scroll Continue Watching right");
  nextBtn.onclick = () => track.scrollBy({ left: Math.max(320, track.clientWidth * 0.8), behavior: "smooth" });

  wrap.append(prevBtn, track, nextBtn);
  sec.append(header, wrap);
  els.continueWatchingHost.appendChild(sec);
  els.continueWatchingHost.classList.remove("hidden");
}

function appendTop10Section(items) {
  const top = items.slice(0, 10);
  if (!top.length) return;
  const sec = createEl("section", "section");
  const header = createEl("div", "section-header");
  const titleWrap = createEl("div", "section-title-wrap");
  titleWrap.append(createEl("span", "section-accent"), createEl("h2", "section-heading", "Trending Now • Top 10"));
  header.append(titleWrap, createEl("span", "section-count", "Most Watched"));

  const wrap = createEl("div", "swimlane-wrap");
  const track = createEl("div", "swimlane-track top10-track");

  top.forEach((item, idx) => {
    const card = createEl("article", "top10-card");
    card.onclick = () => openDetail(item);
    card.appendChild(createEl("span", "top10-rank", String(idx + 1)));

    const posterWrap = createEl("div", "top10-poster");
    const poster = safeMediaUrl(item.posterUrl || item.backdropUrl);
    if (poster) {
      const img = createEl("img");
      img.loading = "lazy";
      img.src = poster;
      img.alt = item.title || `Rank ${idx + 1}`;
      posterWrap.appendChild(img);
    }
    const overlay = createEl("div", "top10-hover-overlay");
    const playCircle = createEl("div", "top10-play-circle", "▶");
    playCircle.setAttribute("aria-hidden", "true");
    overlay.append(playCircle, createEl("div", "top10-hover-title", item.title || "Watch"));
    posterWrap.appendChild(overlay);
    card.appendChild(posterWrap);
    track.appendChild(card);
  });

  const prevBtn = createEl("button", "swimlane-arrow swimlane-prev", "‹");
  prevBtn.type = "button";
  prevBtn.setAttribute("aria-label", "Scroll Top 10 left");
  prevBtn.onclick = () => track.scrollBy({ left: -Math.max(320, track.clientWidth * 0.8), behavior: "smooth" });
  const nextBtn = createEl("button", "swimlane-arrow swimlane-next", "›");
  nextBtn.type = "button";
  nextBtn.setAttribute("aria-label", "Scroll Top 10 right");
  nextBtn.onclick = () => track.scrollBy({ left: Math.max(320, track.clientWidth * 0.8), behavior: "smooth" });

  wrap.append(prevBtn, track, nextBtn);
  sec.append(header, wrap);
  els.contentSections.appendChild(sec);
}

const GENRE_HUBS = [
  { label: "Action", kicker: "High Energy", filter: "Action" },
  { label: "Sci-Fi", kicker: "Future Worlds", filter: "Sci-Fi" },
  { label: "Shorts Drama", kicker: "Binge Fast", tab: "SHORT_DRAMA" },
  { label: "Thriller", kicker: "Edge of Seat", filter: "Thriller" },
  { label: "Comedy", kicker: "Feel Good", filter: "Comedy" }
];

function appendGenreHubSection() {
  const sec = createEl("section", "section");
  const header = createEl("div", "section-header");
  const titleWrap = createEl("div", "section-title-wrap");
  titleWrap.append(createEl("span", "section-accent"), createEl("h2", "section-heading", "Explore by Genre"));
  header.append(titleWrap, createEl("span", "section-count", "Quick Filters"));

  const grid = createEl("div", "genre-hub-grid");
  GENRE_HUBS.forEach((hub) => {
    const isActive = hub.filter && state.categoryFilter.toLowerCase() === hub.filter.toLowerCase();
    const tile = createEl("button", `genre-hub-tile ${isActive ? "active" : ""}`);
    tile.type = "button";
    tile.append(createEl("span", "genre-hub-kicker", hub.kicker), createEl("span", "genre-hub-name", hub.label));
    tile.onclick = () => {
      if (hub.tab) {
        setActiveTab(hub.tab);
      } else {
        state.categoryFilter = isActive ? "ALL" : hub.filter;
        renderCategoryFilters();
        renderAll();
      }
    };
    grid.appendChild(tile);
  });

  sec.append(header, grid);
  els.contentSections.appendChild(sec);
}

function appendSection(heading, countText, items, isLive = false, useCarousel = false) {
  if (!items.length) return;
  const sec = createEl("section", "section");
  const header = createEl("div", "section-header");
  const titleWrap = createEl("div", "section-title-wrap");
  titleWrap.append(createEl("span", "section-accent"), createEl("h2", "section-heading", heading));
  header.append(titleWrap, createEl("span", "section-count", countText));

  if (useCarousel) {
    const wrap = createEl("div", "swimlane-wrap");
    const track = createEl("div", "swimlane-track");
    items.forEach((item) => {
      const pct = item._progressPct || 0;
      track.appendChild(isLive ? buildLiveCard(item) : buildMediaCard(item, pct));
    });
    const prevBtn = createEl("button", "swimlane-arrow swimlane-prev", "‹");
    prevBtn.type = "button";
    prevBtn.setAttribute("aria-label", `Scroll ${heading} left`);
    prevBtn.onclick = () => track.scrollBy({ left: -Math.max(320, track.clientWidth * 0.8), behavior: "smooth" });
    const nextBtn = createEl("button", "swimlane-arrow swimlane-next", "›");
    nextBtn.type = "button";
    nextBtn.setAttribute("aria-label", `Scroll ${heading} right`);
    nextBtn.onclick = () => track.scrollBy({ left: Math.max(320, track.clientWidth * 0.8), behavior: "smooth" });
    wrap.append(prevBtn, track, nextBtn);
    sec.append(header, wrap);
  } else {
    const grid = createEl("div", isLive ? "live-grid" : "media-grid");
    items.forEach((item) => {
      const pct = item._progressPct || 0;
      grid.appendChild(isLive ? buildLiveCard(item) : buildMediaCard(item, pct));
    });
    sec.append(header, grid);
  }
  els.contentSections.appendChild(sec);
}

// =========================================================================
// Downloads Tab (Compact Grouped Short Drama Folders)
// =========================================================================
function renderDownloadsTab() {
  els.heroContainer.classList.add("hidden");
  const allRecords = Array.from(state.offlineMeta.values());
  const totalBytes = allRecords
    .filter((r) => r.status === "COMPLETED")
    .reduce((sum, r) => sum + (Number(r.totalBytes || r.bytesLoaded) || 0), 0);

  const headerPanel = createEl("div", "panel");
  const headRow = createEl("div", "");
  headRow.style.cssText = "display:flex;align-items:center;justify-content:space-between;gap:10px;flex-wrap:wrap;margin-bottom:8px;";
  headRow.appendChild(createEl("h2", "", "Offline Downloads"));
  headRow.appendChild(createEl("span", "section-count", `${formatBytes(totalBytes)} Stored`));
  headerPanel.appendChild(headRow);
  const sub = createEl("p", "", "Videos are stored privately inside this browser's IndexedDB storage and play instantly offline without leaving XtreamGO.");
  sub.style.cssText = "font-size:13px;color:var(--text-secondary);";
  headerPanel.appendChild(sub);
  els.contentSections.appendChild(headerPanel);

  if (!allRecords.length) {
    const empty = createEl("div", "panel");
    empty.style.textAlign = "center";
    empty.appendChild(createEl("h3", "", "No offline downloads yet"));
    const hint = createEl("p", "", "Open any Movie or Short Drama to download single parts or all parts for instant offline viewing.");
    hint.style.cssText = "font-size:13px;color:var(--text-secondary);margin-top:6px;";
    empty.appendChild(hint);
    els.contentSections.appendChild(empty);
    return;
  }

  // Group by seriesId so Short Drama parts stay in one compact folder card
  const groups = new Map();
  allRecords.forEach((rec) => {
    if (!groups.has(rec.seriesId)) groups.set(rec.seriesId, []);
    groups.get(rec.seriesId).push(rec);
  });

  groups.forEach((parts, seriesId) => {
    parts.sort((a, b) => Number(a.episodeNumber || 0) - Number(b.episodeNumber || 0));
    const first = parts[0];
    const isSeries = first.type === "SHORT_DRAMA" || parts.some((p) => p.episodeNumber > 0);
    const doneCount = parts.filter((p) => p.status === "COMPLETED").length;
    const totalCount = Math.max(first.totalEpisodes || parts.length, parts.length);
    const folderSize = parts.filter((p) => p.status === "COMPLETED").reduce((s, p) => s + (p.totalBytes || p.bytesLoaded || 0), 0);

    const card = createEl("div", "download-folder-card");
    const head = createEl("div", "download-folder-head");

    const thumb = createEl("div", "download-thumb");
    if (safeMediaUrl(first.posterUrl)) {
      const img = createEl("img");
      img.src = safeMediaUrl(first.posterUrl);
      img.alt = first.seriesTitle;
      thumb.appendChild(img);
    }
    head.appendChild(thumb);

    const info = createEl("div", "");
    info.style.cssText = "flex:1;min-width:160px;";
    const label = isSeries ? `${first.seriesTitle} — ${doneCount} / ${totalCount} Parts` : first.seriesTitle;
    info.appendChild(createEl("div", "card-title", label));
    info.appendChild(createEl("div", "card-sub", `${formatBytes(folderSize)} • ${isSeries ? "Short Drama Folder" : "Offline Movie"}`));
    if (!isSeries && first.status !== "COMPLETED") {
      const track = createEl("div", "progress-track");
      track.style.marginTop = "6px";
      const fill = createEl("div", `progress-fill ${first.status === "COMPLETED" ? "done" : ""}`);
      fill.style.width = `${first.progress || 0}%`;
      track.appendChild(fill);
      info.appendChild(track);
    }
    head.appendChild(info);

    const actions = createEl("div", "");
    actions.style.cssText = "display:flex;gap:6px;flex-wrap:wrap;align-items:center;";

    const firstPlayable = parts.find((p) => p.status === "COMPLETED");
    if (firstPlayable) {
      const playBtn = createEl("button", "btn btn-primary btn-sm", isSeries ? `Play Part ${firstPlayable.episodeNumber}` : "Play Offline");
      playBtn.type = "button";
      playBtn.onclick = () => playFromOfflineRecord(firstPlayable, parts);
      actions.appendChild(playBtn);
    }

    if (isSeries) {
      const expanded = state.expandedFolders.has(seriesId);
      const toggleBtn = createEl("button", "btn btn-outline btn-sm", expanded ? "Hide Parts" : "Parts");
      toggleBtn.type = "button";
      toggleBtn.onclick = () => {
        if (expanded) state.expandedFolders.delete(seriesId);
        else state.expandedFolders.add(seriesId);
        renderAll();
      };
      actions.appendChild(toggleBtn);
    } else if (first.status === "DOWNLOADING") {
      const pauseBtn = createEl("button", "btn btn-outline btn-sm", "Pause");
      pauseBtn.type = "button";
      pauseBtn.onclick = () => pauseOfflineDownload(first.key);
      actions.appendChild(pauseBtn);
    } else if (first.status === "PAUSED" || first.status === "FAILED") {
      const retryBtn = createEl("button", "btn btn-gold btn-sm", "Retry");
      retryBtn.type = "button";
      retryBtn.onclick = () => {
        const seriesItem = state.catalog.find((c) => c.id === seriesId) || { id: seriesId, title: first.seriesTitle, videoUrl: first.videoUrl, posterUrl: first.posterUrl, type: first.type };
        startOfflineDownload({ seriesItem });
      };
      actions.appendChild(retryBtn);
    }

    const delBtn = createEl("button", "btn btn-danger btn-sm", "Delete");
    delBtn.type = "button";
    delBtn.onclick = () => deleteOfflineSeries(seriesId);
    actions.appendChild(delBtn);

    head.appendChild(actions);
    card.appendChild(head);

    if (isSeries && state.expandedFolders.has(seriesId)) {
      const list = createEl("div", "download-parts-list");
      parts.forEach((p) => {
        const row = createEl("div", "download-part-row");
        const top = createEl("div", "");
        top.style.cssText = "display:flex;justify-content:space-between;align-items:center;gap:6px;";
        top.appendChild(createEl("strong", "", `Part ${p.episodeNumber}`));
        const st = createEl("span", "card-sub", p.status === "COMPLETED" ? formatBytes(p.totalBytes || p.bytesLoaded) : `${p.progress || 0}% • ${p.status}`);
        top.appendChild(st);
        row.appendChild(top);

        const track = createEl("div", "progress-track");
        const fill = createEl("div", `progress-fill ${p.status === "COMPLETED" ? "done" : ""}`);
        fill.style.width = `${p.status === "COMPLETED" ? 100 : (p.progress || 0)}%`;
        track.appendChild(fill);
        row.appendChild(track);

        const rowBtns = createEl("div", "");
        rowBtns.style.cssText = "display:flex;gap:5px;flex-wrap:wrap;";
        if (p.status === "COMPLETED") {
          const playP = createEl("button", "btn btn-success btn-sm", "Play");
          playP.type = "button";
          playP.onclick = () => playFromOfflineRecord(p, parts);
          rowBtns.appendChild(playP);
        } else if (p.status === "DOWNLOADING") {
          const pauseP = createEl("button", "btn btn-outline btn-sm", "Pause");
          pauseP.type = "button";
          pauseP.onclick = () => pauseOfflineDownload(p.key);
          rowBtns.appendChild(pauseP);
        } else {
          const retryP = createEl("button", "btn btn-gold btn-sm", "Retry");
          retryP.type = "button";
          retryP.onclick = () => {
            const seriesItem = state.catalog.find((c) => c.id === seriesId) || { id: seriesId, title: p.seriesTitle, posterUrl: p.posterUrl, type: "SHORT_DRAMA", episodes: [{ episodeNumber: p.episodeNumber, title: p.episodeTitle, videoUrl: p.videoUrl }] };
            startOfflineDownload({ seriesItem, episode: { episodeNumber: p.episodeNumber, title: p.episodeTitle, videoUrl: p.videoUrl } });
          };
          rowBtns.appendChild(retryP);
        }
        const delP = createEl("button", "btn btn-danger btn-sm", "Remove");
        delP.type = "button";
        delP.onclick = () => deleteOfflineItem(p.key);
        rowBtns.appendChild(delP);
        row.appendChild(rowBtns);
        list.appendChild(row);
      });
      card.appendChild(list);
    }

    els.contentSections.appendChild(card);
  });
}

// =========================================================================
// Profile Tab (Preferences, Parental Control, History, APK Download)
// =========================================================================
function renderProfileTab() {
  els.heroContainer.classList.add("hidden");
  const completedDownloads = Array.from(state.offlineMeta.values()).filter((m) => m.status === "COMPLETED").length;

  const profilePanel = createEl("div", "panel");
  const topRow = createEl("div", "");
  topRow.style.cssText = "display:flex;align-items:center;justify-content:space-between;gap:14px;flex-wrap:wrap;";
  const userInfo = createEl("div", "");
  userInfo.appendChild(createEl("h2", "", state.user ? (state.user.displayName || state.user.email || "XtreamGO Member") : "Guest Viewer"));
  const sub = createEl("p", "", state.user ? `${state.user.email || ""} • Synced Account` : "Sign in to sync My List, Watch History, and settings across devices.");
  sub.style.cssText = "font-size:13px;color:var(--text-secondary);";
  userInfo.appendChild(sub);
  topRow.appendChild(userInfo);

  const authBtn = createEl("button", state.user ? "btn btn-outline" : "btn btn-primary", state.user ? "Sign Out" : "Sign In / Register");
  authBtn.type = "button";
  authBtn.onclick = async () => {
    if (state.user) {
      await signOut(auth).catch(() => {});
      showToast("Signed out");
    } else {
      openAuthModal();
    }
  };
  topRow.appendChild(authBtn);
  profilePanel.appendChild(topRow);
  els.contentSections.appendChild(profilePanel);

  // Stats
  const stats = createEl("div", "stats-grid");
  [
    { v: String(state.favorites.size), l: "My List" },
    { v: String(state.history.length), l: "Watched" },
    { v: String(completedDownloads), l: "Offline Files" }
  ].forEach((st) => {
    const c = createEl("div", "stat-card");
    c.append(createEl("div", "stat-value", st.v), createEl("div", "stat-label", st.l));
    stats.appendChild(c);
  });
  els.contentSections.appendChild(stats);

  // Settings
  const settingsPanel = createEl("div", "panel");
  settingsPanel.appendChild(createEl("h3", "", "Playback & Safety Settings"));

  // Streaming Quality
  const qRow = createEl("div", "settings-row");
  const qLabel = createEl("div", "");
  qLabel.append(createEl("strong", "", "Streaming Quality"), createEl("div", "card-sub", "Preferred resolution for online streaming"));
  const qSelect = createEl("select", "input");
  qSelect.style.maxWidth = "200px";
  ["Auto (Best)", "4K Ultra HD", "1080p Full HD", "720p HD", "480p Saver"].forEach((q) => {
    const opt = createEl("option", "", q);
    opt.value = q;
    opt.selected = state.prefs.streamingQuality === q;
    qSelect.appendChild(opt);
  });
  qSelect.onchange = () => {
    state.prefs.streamingQuality = qSelect.value;
    saveLocalPrefs(state.prefs);
    if (state.user) setDoc(doc(db, "users", state.user.uid), { streamingQuality: qSelect.value, updatedAt: serverTimestamp() }, { merge: true }).catch(() => {});
    showToast(`Quality set to ${qSelect.value}`);
  };
  qRow.append(qLabel, qSelect);
  settingsPanel.appendChild(qRow);

  // Audio Language
  const lRow = createEl("div", "settings-row");
  const lLabel = createEl("div", "");
  lLabel.append(createEl("strong", "", "Preferred Audio Language"), createEl("div", "card-sub", "Default language preference"));
  const lSelect = createEl("select", "input");
  lSelect.style.maxWidth = "200px";
  ["Hindi / English", "Hindi", "English", "Nepali", "Tamil / Telugu"].forEach((l) => {
    const opt = createEl("option", "", l);
    opt.value = l;
    opt.selected = state.prefs.audioLanguage === l;
    lSelect.appendChild(opt);
  });
  lSelect.onchange = () => {
    state.prefs.audioLanguage = lSelect.value;
    saveLocalPrefs(state.prefs);
    if (state.user) setDoc(doc(db, "users", state.user.uid), { audioLanguage: lSelect.value, updatedAt: serverTimestamp() }, { merge: true }).catch(() => {});
    showToast(`Language set to ${lSelect.value}`);
  };
  lRow.append(lLabel, lSelect);
  settingsPanel.appendChild(lRow);

  // Parental Control
  const pRow = createEl("div", "settings-row");
  const pLabel = createEl("div", "");
  const pcOn = isParentalEnabled();
  pLabel.append(
    createEl("strong", "", "Parental Control Lock"),
    createEl("div", "card-sub", pcOn ? "Enabled — password required when reopening XtreamGO" : "Off — tap Configure to protect app reopen with a password")
  );
  const pBtn = createEl("button", pcOn ? "btn btn-success btn-sm" : "btn btn-outline btn-sm", pcOn ? "Manage / Disable" : "Enable Lock");
  pBtn.type = "button";
  pBtn.onclick = openParentalSetup;
  pRow.append(pLabel, pBtn);
  settingsPanel.appendChild(pRow);

  // Get Android APK Row
  const apkRow = createEl("div", "settings-row");
  const apkLabel = createEl("div", "");
  apkLabel.append(
    createEl("strong", "", "XtreamGO Android App (APK)"),
    createEl("div", "card-sub", "Install on Android phones, tablets, and Android TV for HLS offline downloads")
  );
  const apkBtn = createEl("button", "btn btn-gold btn-sm", "Download APK");
  apkBtn.type = "button";
  apkBtn.onclick = () => els.apkModal.classList.remove("hidden");
  apkRow.append(apkLabel, apkBtn);
  settingsPanel.appendChild(apkRow);

  // Discreet Admin Console link only for verified admin emails (still protected by /admin.html 403 guard)
  const adminEmails = ["kingkanxa001@gmail.com", "admin.xtreamgo@secure.com"];
  const signedEmail = String(state.user?.email || "").trim().toLowerCase();
  if (state.user && adminEmails.includes(signedEmail)) {
    const adminRow = createEl("div", "settings-row");
    const adminLabel = createEl("div", "");
    adminLabel.append(
      createEl("strong", "", "Admin Console"),
      createEl("div", "card-sub", "Open secure Hindi CMS dashboard for content, Live TV & stats")
    );
    const adminLink = createEl("a", "btn btn-primary btn-sm", "Open Admin");
    adminLink.href = "/admin.html";
    adminRow.append(adminLabel, adminLink);
    settingsPanel.appendChild(adminRow);
  }

  els.contentSections.appendChild(settingsPanel);

  // Watch History
  if (state.history.length) {
    const histItems = state.history.slice(0, 12).map((h) => {
      const match = state.catalog.find((c) => c.id === h.itemId);
      const pct = h.durationMs > 0 ? Math.min(100, ((h.playbackPositionMs || 0) / h.durationMs) * 100) : 0;
      return match ? { ...match, _progressPct: pct } : { id: h.itemId, title: h.title, posterUrl: h.posterUrl, type: h.category || "MOVIE", _progressPct: pct };
    });
    appendSection("Recent Watch History", `${state.history.length} Items`, histItems);
  }
}

// =========================================================================
// Main Catalog Renderer
// =========================================================================
function renderAll() {
  clearChildren(els.contentSections);

  if (state.tab === "DOWNLOADS") {
    document.body.classList.remove("has-hero");
    if (els.platformRailSection) els.platformRailSection.classList.add("hidden");
    renderDownloadsTab();
    return;
  }
  if (state.tab === "PROFILE") {
    document.body.classList.remove("has-hero");
    if (els.platformRailSection) els.platformRailSection.classList.add("hidden");
    renderProfileTab();
    return;
  }

  const filteredVod = state.catalog.filter(matchesSearchAndCategory);
  const filteredLive = state.channels.filter(matchesSearchAndCategory);

  renderHeroCarousel();
  renderContinueWatchingHost();
  renderNotificationsPopover();
  renderPlatformRail();

  const useHomeCarousels = state.tab === "ALL" && !String(state.search || "").trim() && state.categoryFilter === "ALL";

  if (state.tab === "ALL") {
    const pinned = filteredVod
      .filter((i) => i.showFirstOnHome)
      .sort((a, b) => (a.pinOrder || a.homePriority || 99) - (b.pinOrder || b.homePriority || 99));
    appendSection("Pinned / Featured", `${pinned.length} Picks`, pinned, false, useHomeCarousels);

    // Latest Added guarantees every admin/TMDB-saved movie appears immediately at the top
    const latestAdded = [...filteredVod]
      .sort((a, b) => Math.max(b.updatedAtMs || 0, b.createdAtMs || 0) - Math.max(a.updatedAtMs || 0, a.createdAtMs || 0));
    appendSection("Latest Added", `${latestAdded.length} Titles`, latestAdded.slice(0, 24), false, useHomeCarousels);

    const movies = filteredVod.filter((i) => String(i.type || "MOVIE").toUpperCase() !== "SHORT_DRAMA");
    const dramas = filteredVod.filter((i) => String(i.type || "").toUpperCase() === "SHORT_DRAMA");
    appendSection("Movies", `${movies.length} Titles`, movies, false, useHomeCarousels);
    appendSection("Short Dramas", `${dramas.length} Series`, dramas, false, useHomeCarousels);

    state.categories.forEach((cat) => {
      const catName = String(cat.name || "").trim().toLowerCase();
      if (!catName) return;
      const catItems = filteredVod.filter((i) =>
        [...(Array.isArray(i.categories) ? i.categories : []), ...(Array.isArray(i.genres) ? i.genres : [])]
          .some((c) => String(c).trim().toLowerCase() === catName)
      );
      if (catItems.length) appendSection(cat.name, `${catItems.length} Titles`, catItems, false, useHomeCarousels);
    });

    if (useHomeCarousels) {
      const trendingPool = [...filteredVod].sort((a, b) => {
        const pinDiff = (b.showFirstOnHome ? 1 : 0) - (a.showFirstOnHome ? 1 : 0);
        if (pinDiff !== 0) return pinDiff;
        return Number(b.rating || 0) - Number(a.rating || 0);
      });
      appendTop10Section(trendingPool);
      appendGenreHubSection();
    }

    appendSection("Live TV Channels", `${filteredLive.length} Live`, filteredLive, true, useHomeCarousels);
  } else if (state.tab === "MOVIE") {
    const movies = filteredVod.filter((i) => String(i.type || "MOVIE").toUpperCase() !== "SHORT_DRAMA");
    appendSection("Movies", `${movies.length} Titles`, movies);
  } else if (state.tab === "SERIES") {
    const seriesItems = filteredVod.filter((i) => {
      const t = String(i.type || "").toUpperCase();
      return t === "SERIES" || t === "TV" || t === "ANIME" || getSortedEpisodes(i).length > 1;
    });
    appendSection("Series & Anime", `${seriesItems.length} Series`, seriesItems.length ? seriesItems : filteredVod);
  } else if (state.tab === "NEW_POPULAR") {
    const popular = [...filteredVod].sort((a, b) => {
      const yrDiff = Number(b.year || 0) - Number(a.year || 0);
      if (yrDiff !== 0) return yrDiff;
      return Number(b.rating || 0) - Number(a.rating || 0);
    });
    appendTop10Section(popular);
    appendSection("New & Popular", `${popular.length} Titles`, popular);
  } else if (state.tab === "ANIME") {
    const animeItems = filteredVod.filter((i) => {
      const t = String(i.type || "").toUpperCase();
      const cats = [...(i.categories || []), ...(i.genres || [])].map((c) => String(c).toLowerCase());
      return t === "ANIME" || cats.includes("anime");
    });
    appendSection("Anime", `${animeItems.length} Titles`, animeItems);
  } else if (state.tab === "SHORT_DRAMA") {
    const dramas = filteredVod.filter((i) => i.type === "SHORT_DRAMA");
    appendSection("Short Dramas", `${dramas.length} Series`, dramas);
  } else if (state.tab === "LIVE_TV") {
    // Pure vertical scroll, minimal header already rendered above, ZERO promo/count text, NO pagination
    const matchingLive = state.channels.filter(matchesLiveFilter);
    if (matchingLive.length) {
      const grid = createEl("div", "live-grid");
      matchingLive.forEach((ch) => grid.appendChild(buildLiveCard(ch)));
      els.contentSections.appendChild(grid);
    }
  } else if (state.tab === "FAVORITES") {
    if (state.history.length) {
      const continueItems = state.history.slice(0, 12).map((h) => {
        const found = state.catalog.find((c) => c.id === h.itemId);
        if (!found) return null;
        const pct = h.durationMs > 0 ? Math.min(100, ((h.playbackPositionMs || 0) / h.durationMs) * 100) : 0;
        return { ...found, _progressPct: pct };
      }).filter(Boolean);
      appendSection("Continue Watching", `${continueItems.length} Resumable`, continueItems);
    }
    if (!state.user) {
      const notice = createEl("div", "panel");
      notice.style.textAlign = "center";
      notice.appendChild(createEl("h3", "", "Sign in to sync your saved My List"));
      const btn = createEl("button", "btn btn-primary", "Sign In");
      btn.type = "button";
      btn.style.marginTop = "12px";
      btn.onclick = openAuthModal;
      notice.appendChild(btn);
      els.contentSections.appendChild(notice);
    } else {
      const favItems = [...filteredVod, ...filteredLive].filter((i) => state.favorites.has(i.id));
      appendSection("Watchlist", `${favItems.filter((i) => !i.isLive).length} Saved`, favItems.filter((i) => !i.isLive));
      appendSection("Saved Live Channels", `${favItems.filter((i) => i.isLive).length} Live`, favItems.filter((i) => i.isLive), true);
    }
    if (state.offlineMeta.size > 0) {
      const dlBtn = createEl("button", "btn btn-outline btn-sm", "Manage Authorized Offline Shorts");
      dlBtn.type = "button";
      dlBtn.onclick = () => setActiveTab("DOWNLOADS");
      const box = createEl("div", "panel");
      box.style.cssText = "display:flex;align-items:center;justify-content:space-between;gap:12px;flex-wrap:wrap;";
      box.append(createEl("span", "", `${state.offlineMeta.size} locally saved authorized asset(s)`), dlBtn);
      els.contentSections.appendChild(box);
    }
  }

  if (!els.contentSections.children.length) {
    const empty = createEl("div", "panel");
    empty.style.textAlign = "center";
    empty.appendChild(createEl("h3", "", state.isOnline ? "No matching titles yet" : "You are offline"));
    const hint = createEl("p", "", state.isOnline ? "Try clearing your search or switching tabs." : "Open My List to access any locally saved authorized shorts.");
    hint.style.cssText = "font-size:13px;color:var(--text-secondary);margin-top:6px;";
    empty.appendChild(hint);
    if (!state.isOnline) {
      const goOff = createEl("button", "btn btn-gold btn-sm", "Open My List");
      goOff.type = "button";
      goOff.style.marginTop = "12px";
      goOff.onclick = () => setActiveTab("FAVORITES");
      empty.appendChild(goOff);
    }
    els.contentSections.appendChild(empty);
  }
}

// =========================================================================
// Detail Modal + Part Picker Offline Download
// =========================================================================
function canDownloadItemOffline(item) {
  if (!item || item.isLive) return false;
  if (item.supportsOfflineDownload === false) return false;
  if (item.sourceType === "WEB_EMBED" || item.sourceType === "EXTERNAL_APP") return false;
  return true;
}

function renderDetailDownloadControls(item) {
  const episodes = getSortedEpisodes(item);
  const isDrama = item.type === "SHORT_DRAMA" || episodes.length > 0;
  const allowOffline = canDownloadItemOffline(item);

  els.detailStreamingOnlyBadge?.classList.toggle("hidden", allowOffline);
  if (!allowOffline) {
    els.detailDownloadBtn.classList.add("hidden");
    els.detailMovieProgressWrap.classList.add("hidden");
    if (isDrama && episodes.length) {
      els.detailEpisodesWrap.classList.remove("hidden");
      els.downloadSelectedPartsBtn.classList.add("hidden");
      els.downloadAllPartsBtn.classList.add("hidden");
      els.selectAllPartsBtn.classList.add("hidden");
    } else {
      els.detailEpisodesWrap.classList.add("hidden");
      return;
    }
  } else {
    els.downloadSelectedPartsBtn.classList.remove("hidden");
    els.downloadAllPartsBtn.classList.remove("hidden");
    els.selectAllPartsBtn.classList.remove("hidden");
  }

  if (isDrama && episodes.length) {
    els.detailDownloadBtn.classList.add("hidden");
    els.detailMovieProgressWrap.classList.add("hidden");
    els.detailEpisodesWrap.classList.remove("hidden");
    clearChildren(els.detailEpisodesList);

    episodes.forEach((ep, idx) => {
      const epNum = Number(ep.episodeNumber || idx + 1);
      const key = makeDownloadKey(item.id, epNum);
      const dl = state.offlineMeta.get(key);

      const row = createEl("div", "episode-row");
      const main = createEl("div", "episode-row-main");

      const cb = createEl("input");
      cb.type = "checkbox";
      cb.checked = state.selectedParts.has(epNum);
      cb.onchange = () => {
        if (cb.checked) state.selectedParts.add(epNum);
        else state.selectedParts.delete(epNum);
      };
      main.appendChild(cb);

      const txt = createEl("div", "");
      txt.style.minWidth = "0";
      txt.appendChild(createEl("div", "card-title", `Part ${epNum}: ${ep.title || `Episode ${epNum}`}`));
      if (dl && dl.status !== "COMPLETED") {
        txt.appendChild(createEl("div", "card-sub", dl.status === "DOWNLOADING" ? `Downloading ${dl.progress || 0}%` : dl.status));
      } else if (dl && dl.status === "COMPLETED") {
        txt.appendChild(createEl("div", "card-sub", `Saved offline • ${formatBytes(dl.totalBytes || dl.bytesLoaded)}`));
      }
      main.appendChild(txt);
      row.appendChild(main);

      const btns = createEl("div", "");
      btns.style.cssText = "display:flex;gap:6px;flex-wrap:wrap;";

      const playBtn = createEl("button", dl?.status === "COMPLETED" ? "btn btn-success btn-sm" : "btn btn-primary btn-sm", dl?.status === "COMPLETED" ? "Play Offline" : "Play");
      playBtn.type = "button";
      playBtn.onclick = () => {
        els.detailModal.classList.add("hidden");
        openPlayer(item, ep);
      };
      btns.appendChild(playBtn);

      if (dl?.status === "DOWNLOADING") {
        const pauseBtn = createEl("button", "btn btn-outline btn-sm", "Pause");
        pauseBtn.type = "button";
        pauseBtn.onclick = () => pauseOfflineDownload(key);
        btns.appendChild(pauseBtn);
      } else if (dl?.status === "COMPLETED") {
        const delBtn = createEl("button", "btn btn-danger btn-sm", "Delete");
        delBtn.type = "button";
        delBtn.onclick = () => deleteOfflineItem(key);
        btns.appendChild(delBtn);
      } else {
        const dlBtn = createEl("button", "btn btn-gold btn-sm", dl?.status === "FAILED" ? "Retry" : "Download");
        dlBtn.type = "button";
        dlBtn.onclick = () => startOfflineDownload({ seriesItem: item, episode: { ...ep, episodeNumber: epNum } });
        btns.appendChild(dlBtn);
      }

      row.appendChild(btns);
      els.detailEpisodesList.appendChild(row);
    });

    els.selectAllPartsBtn.onclick = () => {
      if (state.selectedParts.size === episodes.length) state.selectedParts.clear();
      else episodes.forEach((e, i) => state.selectedParts.add(Number(e.episodeNumber || i + 1)));
      renderDetailDownloadControls(item);
    };

    els.downloadSelectedPartsBtn.onclick = () => {
      const picked = episodes.filter((e, i) => state.selectedParts.has(Number(e.episodeNumber || i + 1)));
      if (!picked.length) {
        showToast("Select one or more parts first.");
        return;
      }
      picked.forEach((e, i) => startOfflineDownload({ seriesItem: item, episode: { ...e, episodeNumber: Number(e.episodeNumber || i + 1) } }));
    };

    els.downloadAllPartsBtn.onclick = () => {
      episodes.forEach((e, i) => startOfflineDownload({ seriesItem: item, episode: { ...e, episodeNumber: Number(e.episodeNumber || i + 1) } }));
      showToast(`Queued ${episodes.length} parts for offline download`);
    };
  } else {
    els.detailEpisodesWrap.classList.add("hidden");
    const key = makeDownloadKey(item.id, 0);
    const dl = state.offlineMeta.get(key);
    els.detailDownloadBtn.classList.remove("hidden");

    if (dl?.status === "COMPLETED") {
      els.detailDownloadBtn.textContent = "Downloaded • Play Offline";
      els.detailDownloadBtn.className = "btn btn-success";
      els.detailDownloadBtn.onclick = () => {
        els.detailModal.classList.add("hidden");
        openPlayer(item);
      };
      els.detailMovieProgressWrap.classList.add("hidden");
    } else if (dl?.status === "DOWNLOADING") {
      els.detailDownloadBtn.textContent = `Pause (${dl.progress || 0}%)`;
      els.detailDownloadBtn.className = "btn btn-outline";
      els.detailDownloadBtn.onclick = () => pauseOfflineDownload(key);
      els.detailMovieProgressWrap.classList.remove("hidden");
      els.detailMovieProgressFill.style.width = `${dl.progress || 0}%`;
      els.detailMovieProgressText.textContent = `Downloading offline: ${formatBytes(dl.bytesLoaded)}`;
    } else {
      els.detailDownloadBtn.textContent = dl?.status === "FAILED" ? "Retry Offline Download" : "Download Offline";
      els.detailDownloadBtn.className = "btn btn-gold";
      els.detailDownloadBtn.onclick = () => startOfflineDownload({ seriesItem: item });
      els.detailMovieProgressWrap.classList.add("hidden");
    }
  }
}

function openDetail(item) {
  state.activeDetailItem = item;
  state.selectedParts.clear();
  els.detailTitle.textContent = item.title || item.name;
  els.detailPoster.src = safeMediaUrl(item.posterUrl || item.backdropUrl) || "";
  clearChildren(els.detailBadges);
  els.detailBadges.appendChild(createEl("span", "chip chip-red", item.isLive ? "LIVE" : item.type === "ANIME" ? "ANIME" : item.type === "SHORT_DRAMA" ? "SHORT DRAMA" : "MOVIE"));
  const safeGenres = Array.isArray(item.genres) ? item.genres : [];
  safeGenres.slice(0, 4).forEach((g) => els.detailBadges.appendChild(createEl("span", "chip", g)));
  const ratingText = Number.isFinite(Number(item.rating)) && Number(item.rating) > 0 ? `★ ${Number(item.rating).toFixed(1)}` : "";
  els.detailMeta.textContent = [item.year, item.duration, ratingText, item.language].filter(Boolean).join(" • ");
  els.detailSynopsis.textContent = item.synopsis || "No description provided.";
  const credits = [];
  if (item.director) credits.push(`Director: ${item.director}`);
  if ((item.cast || []).length) credits.push(`Starring: ${item.cast.join(", ")}`);
  els.detailCredits.textContent = credits.join("  |  ");

  const eps = getSortedEpisodes(item);
  els.detailWatchBtn.textContent = isPartDownloaded(item.id, eps.length ? Number(eps[0].episodeNumber || 1) : 0) ? "Play Offline" : "Watch Now";
  els.detailWatchBtn.onclick = () => {
    els.detailModal.classList.add("hidden");
    openPlayer(item, eps.length ? eps[0] : null);
  };

  const saved = state.favorites.has(item.id);
  els.detailFavBtn.textContent = saved ? "Remove from My List" : "Save to My List";
  els.detailFavBtn.onclick = () => toggleFavorite(item);

  renderDetailDownloadControls(item);
  els.detailModal.classList.remove("hidden");
}

async function toggleFavorite(item) {
  if (!state.user) {
    els.detailModal.classList.add("hidden");
    openAuthModal();
    return;
  }
  const favRef = doc(db, "users", state.user.uid, "favorites", item.id);
  if (state.favorites.has(item.id)) {
    await deleteDoc(favRef).catch(() => {});
    els.detailFavBtn.textContent = "Save to My List";
    showToast("Removed from My List");
  } else {
    await setDoc(favRef, {
      id: item.id,
      userId: state.user.uid,
      title: String(item.title || item.name || "Untitled").slice(0, 200),
      category: String(item.type || (item.isLive ? "LIVE_TV" : "MOVIE")).slice(0, 50),
      posterUrl: safeMediaUrl(item.posterUrl || item.logo || "").slice(0, 2048),
      rating: Number(item.rating || 0),
      year: String(item.year || "").slice(0, 20),
      genre: String((item.genres || [])[0] || item.category || "").slice(0, 80),
      createdAt: serverTimestamp()
    }).catch(() => {});
    els.detailFavBtn.textContent = "Remove from My List";
    showToast("Saved to My List");
  }
}

// =========================================================================
// Custom Video Player (Exact Seeking, ±10s, 2x Speed, Portrait/Landscape, Offline Auto-Serve)
// =========================================================================
function stopPlayerMedia() {
  clearInterval(state.historySyncTimer);
  clearTimeout(state.iframeTimeoutTimer);
  saveWatchHistoryNow();
  if (state.hlsInstance) {
    state.hlsInstance.destroy();
    state.hlsInstance = null;
  }
  els.hlsVideo.pause();
  els.hlsVideo.removeAttribute("src");
  els.hlsVideo.load();
  if (state.activeObjectUrl) {
    URL.revokeObjectURL(state.activeObjectUrl);
    state.activeObjectUrl = null;
  }
  els.embedFrame.src = "about:blank";
  els.iframeLoadingOverlay?.classList.add("hidden");
  els.iframeTimeoutBar?.classList.add("hidden");
  els.playerFallbackRow?.classList.add("hidden");
}

function saveWatchHistoryNow() {
  if (!state.user || !state.activePlayerItem || state.activePlayerItem.isLive) return;
  const pos = els.hlsVideo.currentTime || 0;
  const dur = els.hlsVideo.duration || 0;
  if (!Number.isFinite(pos) || pos < 2) return;
  const item = state.activePlayerItem;
  const ep = state.activePlayerEpisode;
  setDoc(doc(db, "users", state.user.uid, "history", item.id), {
    id: item.id,
    userId: state.user.uid,
    itemId: item.id,
    title: String(item.title || "Untitled").slice(0, 200),
    category: String(item.type || "MOVIE").slice(0, 50),
    posterUrl: safeMediaUrl(item.posterUrl || item.backdropUrl || "").slice(0, 2048),
    playbackPositionMs: Math.round(pos * 1000),
    durationMs: Number.isFinite(dur) ? Math.round(dur * 1000) : 0,
    episodeTitle: ep?.title || "",
    seasonNumber: Number(ep?.seasonNumber || 1),
    episodeNumber: Number(ep?.episodeNumber || 1),
    updatedAt: serverTimestamp()
  }, { merge: true }).catch(() => {});
}

function applyOrientationUi(isShortDrama) {
  els.orientationToggleBtn.classList.toggle("hidden", !isShortDrama);
  if (!isShortDrama) {
    els.videoStage.classList.remove("portrait-mode");
    return;
  }
  els.videoStage.classList.toggle("portrait-mode", state.portraitMode);
  els.orientationToggleBtn.textContent = state.portraitMode ? "Landscape" : "Portrait";
}

async function playFromOfflineRecord(record, seriesRecords = []) {
  const seriesItem = state.catalog.find((c) => c.id === record.seriesId) || {
    id: record.seriesId,
    title: record.seriesTitle,
    type: record.type,
    posterUrl: record.posterUrl,
    episodes: seriesRecords.map((r) => ({ episodeNumber: r.episodeNumber, title: r.episodeTitle, videoUrl: r.videoUrl }))
  };
  const episode = record.episodeNumber > 0 ? { episodeNumber: record.episodeNumber, title: record.episodeTitle, videoUrl: record.videoUrl } : null;
  await openPlayer(seriesItem, episode);
}

async function openPlayer(item, episode = null) {
  stopPlayerMedia();
  state.activePlayerItem = item;
  state.activePlayerEpisode = episode;
  state.activeSeriesEpisodes = getSortedEpisodes(item);
  const isShortDrama = item.type === "SHORT_DRAMA" || state.activeSeriesEpisodes.length > 0;
  const isLive = Boolean(item.isLive);

  // Restore Short Drama portrait default only when opening fresh drama
  if (isShortDrama && !state.activePlayerEpisode) state.portraitMode = true;
  applyOrientationUi(isShortDrama);

  const epNum = episode ? Number(episode.episodeNumber || 1) : 0;
  const dlKey = makeDownloadKey(item.id, epNum);
  const localBlob = !isLive ? await idbGetBlob(dlKey) : null;

  els.playerTitle.textContent = episode ? `${item.title} • Part ${epNum}` : (item.title || item.name || "XtreamGO Player");
    els.playerSubtitle.textContent = isLive ? "Live" : (episode?.title || "");
    els.playerSourceBadge.classList.toggle("hidden", !localBlob);
  els.goLiveBtn.classList.toggle("hidden", !isLive);
  els.playerSpeedSelect.parentElement?.classList.toggle("hidden", isLive);
  els.playerSpeedSelect.classList.toggle("hidden", isLive);
  els.seekRow.classList.toggle("hidden", isLive);
  els.playerSkipBackBtn.classList.toggle("hidden", isLive);
  els.playerSkipFwdBtn.classList.toggle("hidden", isLive);

  // Quick channel switching strip for Live TV
  if (els.liveQuickSwitcher) {
    clearChildren(els.liveQuickSwitcher);
    if (isLive && state.channels.length) {
      const list = state.channels.filter(matchesLiveFilter);
      (list.length ? list : state.channels).forEach((ch) => {
        const sw = createEl("button", `live-switch-btn ${ch.id === item.id ? "active" : ""}`, ch.title || ch.name);
        sw.type = "button";
        sw.onclick = () => openPlayer(ch);
        els.liveQuickSwitcher.appendChild(sw);
      });
      els.liveQuickSwitcher.classList.remove("hidden");
    } else {
      els.liveQuickSwitcher.classList.add("hidden");
    }
  }

  els.videoStage.classList.remove("iframe-mode", "screen-locked");
  state.playerLocked = false;
  els.playerLockOverlay?.classList.add("hidden");
  els.playerQualityPopover?.classList.add("hidden");
  els.playerSubsPopover?.classList.add("hidden");
  els.playerEpisodesDrawer?.classList.add("hidden");
  showPlayerControls(true);

  if (els.scrubPreviewImg) {
    els.scrubPreviewImg.src = safeMediaUrl(item.backdropUrl || item.posterUrl) || "";
  }
  renderPlayerEpisodesDrawer();
  renderPlayerQualityOptions();
  renderPlayerAudioAndSubsOptions();

  // Next Episode button + Episodes drawer toggle
  const nextEp = getNextEpisode();
  els.playerNextEpBtn.classList.toggle("hidden", !nextEp);
  els.playerEpisodesBtn?.classList.toggle("hidden", state.activeSeriesEpisodes.length === 0);
  els.playerDownloadBtn?.classList.toggle("hidden", isLive || !canDownloadItemOffline(item));
  els.playerCenterBackBtn?.classList.toggle("hidden", isLive);
  els.playerCenterFwdBtn?.classList.toggle("hidden", isLive);

  els.playerStatus.textContent = "";
  els.playerCurrentTime.textContent = "0:00";
  els.playerDuration.textContent = "0:00";
  els.playerSeekbar.value = "0";
  if (els.playerPlayedBar) els.playerPlayedBar.style.width = "0%";
  if (els.playerBufferBar) els.playerBufferBar.style.width = "0%";
  els.playerSpeedSelect.value = "1";

  let effectiveUrl = "";
  if (localBlob) {
    state.activeObjectUrl = URL.createObjectURL(localBlob);
    effectiveUrl = state.activeObjectUrl;
    els.playerStatus.textContent = "Playing instantly from local in-app storage (zero buffering).";
  } else {
    const rawUrl = episode?.videoUrl || item.videoUrl || item.streamUrl || item.fallbackUrl || "";
    effectiveUrl = safeMediaUrl(rawUrl);
  }

  if (!effectiveUrl) {
    els.hlsVideo.classList.add("hidden");
    els.embedFrame.classList.add("hidden");
    els.playerStatus.textContent = "No playable stream URL available for this item.";
    els.playerModal.classList.remove("hidden");
    return;
  }

  if (!localBlob && item.sourceType === "WEB_EMBED") {
    els.hlsVideo.classList.add("hidden");
    els.videoStage.classList.add("iframe-mode");
    els.embedFrame.classList.remove("hidden");
    els.iframeLoadingOverlay?.classList.remove("hidden");
    els.iframeTimeoutBar?.classList.add("hidden");

    const fallbacks = Array.isArray(item.fallbacks) ? item.fallbacks : [];
    state.activeFallbacks = fallbacks;
    state.activeFallbackIndex = 0;

    const loadEmbedUrl = (targetUrl) => {
      clearTimeout(state.iframeTimeoutTimer);
      els.iframeLoadingOverlay?.classList.remove("hidden");
      els.iframeTimeoutBar?.classList.add("hidden");
      els.embedFrame.src = safeMediaUrl(targetUrl) || "about:blank";
      state.iframeTimeoutTimer = setTimeout(() => {
        els.iframeLoadingOverlay?.classList.add("hidden");
        els.iframeTimeoutBar?.classList.remove("hidden");
      }, 15000);
    };

    els.embedFrame.onload = () => {
      clearTimeout(state.iframeTimeoutTimer);
      els.iframeLoadingOverlay?.classList.add("hidden");
      els.iframeTimeoutBar?.classList.add("hidden");
    };

    if (els.iframeRetryBtn) {
      els.iframeRetryBtn.onclick = () => loadEmbedUrl(els.embedFrame.src || effectiveUrl);
    }
    if (els.iframeSwitchBtn) {
      els.iframeSwitchBtn.classList.toggle("hidden", fallbacks.length < 2);
      els.iframeSwitchBtn.onclick = () => {
        if (fallbacks.length < 2) return;
        state.activeFallbackIndex = (state.activeFallbackIndex + 1) % fallbacks.length;
        loadEmbedUrl(fallbacks[state.activeFallbackIndex].streamUrl);
      };
    }

    if (els.playerFallbackRow) {
      clearChildren(els.playerFallbackRow);
      if (fallbacks.length > 1) {
        fallbacks.forEach((fb, idx) => {
          const btn = createEl("button", `ctrl-btn ${idx === 0 ? "active" : ""}`, fb.label);
          btn.type = "button";
          btn.onclick = () => {
            state.activeFallbackIndex = idx;
            els.playerFallbackRow.querySelectorAll(".ctrl-btn").forEach((b, i) => b.classList.toggle("active", i === idx));
            loadEmbedUrl(fb.streamUrl);
          };
          els.playerFallbackRow.appendChild(btn);
        });
        els.playerFallbackRow.classList.remove("hidden");
      } else {
        els.playerFallbackRow.classList.add("hidden");
      }
    }

    loadEmbedUrl(effectiveUrl);
    els.playerStatus.textContent = "";
  } else {
    els.embedFrame.classList.add("hidden");
    els.iframeLoadingOverlay?.classList.add("hidden");
    els.iframeTimeoutBar?.classList.add("hidden");
    els.playerFallbackRow?.classList.add("hidden");
    els.hlsVideo.classList.remove("hidden");
    els.videoStage.classList.remove("iframe-mode");
    const isHls = !localBlob && effectiveUrl.toLowerCase().includes(".m3u8");

    if (isHls && window.Hls && window.Hls.isSupported()) {
      const hls = new window.Hls({ maxBufferLength: 30, liveSyncDurationCount: 3 });
      state.hlsInstance = hls;
      hls.loadSource(effectiveUrl);
      hls.attachMedia(els.hlsVideo);
      hls.on(window.Hls.Events.MANIFEST_PARSED, () => {
        renderPlayerQualityOptions();
        renderPlayerAudioAndSubsOptions();
        els.hlsVideo.play().catch(() => {});
      });
      hls.on(window.Hls.Events.AUDIO_TRACKS_UPDATED, () => renderPlayerAudioAndSubsOptions());
      hls.on(window.Hls.Events.SUBTITLE_TRACKS_UPDATED, () => renderPlayerAudioAndSubsOptions());
      hls.on(window.Hls.Events.ERROR, (_, data) => {
        if (data.fatal) {
          els.playerStatus.textContent = `Stream error (${data.details}). Check connection or CORS support on the stream server.`;
        }
      });
      els.goLiveBtn.onclick = () => {
        if (hls.liveSyncPosition) els.hlsVideo.currentTime = hls.liveSyncPosition;
        els.hlsVideo.play().catch(() => {});
      };
    } else {
      els.hlsVideo.src = effectiveUrl;
      els.hlsVideo.playbackRate = 1;
      els.hlsVideo.play().catch(() => {});
      els.goLiveBtn.onclick = () => {
        if (Number.isFinite(els.hlsVideo.duration) && els.hlsVideo.duration > 0) {
          els.hlsVideo.currentTime = Math.max(0, els.hlsVideo.duration - 2);
        }
        els.hlsVideo.play().catch(() => {});
      };
    }

    if (!localBlob) {
      els.playerStatus.textContent = isLive ? "Live stream connected." : "Shortcuts: Space = Play/Pause • ←/→ = Seek 10s • ↑/↓ = Volume • F = Fullscreen • M = Mute";
    }
  }

  state.historySyncTimer = setInterval(saveWatchHistoryNow, 15000);
  els.playerModal.classList.remove("hidden");
  els.videoStage.focus?.();
}

function getNextEpisode() {
  if (!state.activeSeriesEpisodes.length) return null;
  if (!state.activePlayerEpisode) return state.activeSeriesEpisodes[1] || null;
  const curNum = Number(state.activePlayerEpisode.episodeNumber || 0);
  return state.activeSeriesEpisodes.find((e) => Number(e.episodeNumber || 0) > curNum) || null;
}

function showPlayerControls(force = false) {
  if (state.playerLocked && !force) return;
  els.videoStage?.classList.add("controls-visible");
  clearTimeout(state.controlsHideTimer);
  const popoverOpen =
    (els.playerQualityPopover && !els.playerQualityPopover.classList.contains("hidden")) ||
    (els.playerSubsPopover && !els.playerSubsPopover.classList.contains("hidden")) ||
    (els.playerEpisodesDrawer && !els.playerEpisodesDrawer.classList.contains("hidden"));
  if (popoverOpen || els.hlsVideo.paused) return;
  state.controlsHideTimer = setTimeout(() => {
    if (!els.hlsVideo.paused && !els.videoStage.classList.contains("iframe-mode")) {
      els.videoStage?.classList.remove("controls-visible");
    }
  }, 3000);
}

function renderPlayerEpisodesDrawer() {
  if (!els.playerEpisodesDrawerList) return;
  clearChildren(els.playerEpisodesDrawerList);
  state.activeSeriesEpisodes.forEach((ep, idx) => {
    const epNum = Number(ep.episodeNumber || idx + 1);
    const activeNum = Number(state.activePlayerEpisode?.episodeNumber || 1);
    const btn = createEl("button", `drawer-ep-card ${epNum === activeNum ? "active" : ""}`);
    btn.type = "button";
    btn.append(
      createEl("strong", "", `Episode ${epNum}: ${ep.title || `Part ${epNum}`}`),
      createEl("small", "", isPartDownloaded(state.activePlayerItem?.id, epNum) ? "Saved Offline • Tap to play" : "Tap to stream")
    );
    btn.onclick = () => {
      els.playerEpisodesDrawer?.classList.add("hidden");
      openPlayer(state.activePlayerItem, ep);
    };
    els.playerEpisodesDrawerList.appendChild(btn);
  });
}

function renderPlayerQualityOptions() {
  if (!els.playerQualityList) return;
  clearChildren(els.playerQualityList);
  const hls = state.hlsInstance;
  const levels = hls && Array.isArray(hls.levels) && hls.levels.length
    ? [
        { label: "Auto (Best)", idx: -1 },
        ...hls.levels.map((lv, idx) => ({ label: lv.height ? `${lv.height}p` : `Level ${idx + 1}`, idx }))
      ]
    : [
        { label: "Auto", idx: -1 },
        { label: "4K Ultra HD", idx: null },
        { label: "1080p Full HD", idx: null },
        { label: "720p HD", idx: null }
      ];

  levels.forEach((opt) => {
    const isActive = state.selectedQualityLabel === opt.label || (opt.idx === -1 && state.selectedQualityLabel === "Auto");
    const btn = createEl("button", `player-popover-item ${isActive ? "active" : ""}`, opt.label);
    btn.type = "button";
    btn.onclick = () => {
      state.selectedQualityLabel = opt.label;
      if (hls && opt.idx !== null) hls.currentLevel = opt.idx;
      state.prefs.streamingQuality = opt.label;
      saveLocalPrefs(state.prefs);
      renderPlayerQualityOptions();
      els.playerQualityPopover?.classList.add("hidden");
      showToast(`Quality: ${opt.label}`);
      showPlayerControls(true);
    };
    els.playerQualityList.appendChild(btn);
  });
}

function renderPlayerAudioAndSubsOptions() {
  if (els.playerAudioList) {
    clearChildren(els.playerAudioList);
    const hls = state.hlsInstance;
    const tracks = hls && Array.isArray(hls.audioTracks) && hls.audioTracks.length
      ? hls.audioTracks.map((t, idx) => ({ label: t.name || t.lang || `Audio ${idx + 1}`, idx, active: hls.audioTrack === idx }))
      : [
          { label: state.prefs.audioLanguage || "Default Audio", idx: null, active: true }
        ];
    tracks.forEach((t) => {
      const btn = createEl("button", `player-popover-item ${t.active ? "active" : ""}`, t.label);
      btn.type = "button";
      btn.onclick = () => {
        if (hls && t.idx !== null) hls.audioTrack = t.idx;
        renderPlayerAudioAndSubsOptions();
        showToast(`Audio: ${t.label}`);
      };
      els.playerAudioList.appendChild(btn);
    });
  }
  if (els.playerSubtitleList) {
    clearChildren(els.playerSubtitleList);
    const hls = state.hlsInstance;
    const offBtn = createEl("button", `player-popover-item ${!hls || hls.subtitleTrack === -1 ? "active" : ""}`, "Off");
    offBtn.type = "button";
    offBtn.onclick = () => {
      if (hls) hls.subtitleTrack = -1;
      Array.from(els.hlsVideo.textTracks || []).forEach((tt) => { tt.mode = "disabled"; });
      renderPlayerAudioAndSubsOptions();
      showToast("Subtitles Off");
    };
    els.playerSubtitleList.appendChild(offBtn);
    if (hls && Array.isArray(hls.subtitleTracks) && hls.subtitleTracks.length) {
      hls.subtitleTracks.forEach((st, idx) => {
        const b = createEl("button", `player-popover-item ${hls.subtitleTrack === idx ? "active" : ""}`, st.name || st.lang || `CC ${idx + 1}`);
        b.type = "button";
        b.onclick = () => {
          hls.subtitleTrack = idx;
          renderPlayerAudioAndSubsOptions();
          showToast(`Subtitles: ${st.name || st.lang || idx + 1}`);
        };
        els.playerSubtitleList.appendChild(b);
      });
    }
  }
}

function updateVolumeIcons() {
  const muted = els.hlsVideo.muted || els.hlsVideo.volume === 0;
  els.volIconOn?.classList.toggle("hidden", muted);
  els.volIconOff?.classList.toggle("hidden", !muted);
  if (els.playerMuteLabel) els.playerMuteLabel.textContent = muted ? "Unmute" : "Mute";
  if (els.playerVolumeSlider && !muted) els.playerVolumeSlider.value = String(els.hlsVideo.volume);
}

// Exact seek helpers — NEVER call src= or load()
function seekToSeconds(target) {
  const dur = els.hlsVideo.duration;
  if (!Number.isFinite(dur) || dur <= 0) return;
  const clamped = Math.max(0, Math.min(dur - 0.1, target));
  try {
    els.hlsVideo.currentTime = clamped;
    els.playerCurrentTime.textContent = formatTime(clamped);
    const ratio = (clamped / dur) * 100;
    els.playerSeekbar.value = String(Math.round(ratio * 10));
    if (els.playerPlayedBar) els.playerPlayedBar.style.width = `${ratio}%`;
  } catch (_) {}
  showPlayerControls(true);
}

function seekBySeconds(delta) {
  seekToSeconds((els.hlsVideo.currentTime || 0) + delta);
}

els.hlsVideo.addEventListener("timeupdate", () => {
  if (state.isSeeking) return;
  const cur = els.hlsVideo.currentTime || 0;
  const dur = els.hlsVideo.duration || 0;
  els.playerCurrentTime.textContent = formatTime(cur);
  if (Number.isFinite(dur) && dur > 0) {
    els.playerDuration.textContent = formatTime(dur);
    const pct = Math.min(100, (cur / dur) * 100);
    els.playerSeekbar.value = String(Math.round(pct * 10));
    if (els.playerPlayedBar) els.playerPlayedBar.style.width = `${pct}%`;
    if (els.hlsVideo.buffered && els.hlsVideo.buffered.length > 0 && els.playerBufferBar) {
      const bufEnd = els.hlsVideo.buffered.end(els.hlsVideo.buffered.length - 1);
      els.playerBufferBar.style.width = `${Math.min(100, (bufEnd / dur) * 100)}%`;
    }
  }
});

els.hlsVideo.addEventListener("play", () => {
  els.playerPlayPauseBtn.textContent = "Pause";
  els.playerCenterPlayIcon?.classList.add("hidden");
  els.playerCenterPauseIcon?.classList.remove("hidden");
  showPlayerControls(true);
});
els.hlsVideo.addEventListener("pause", () => {
  els.playerPlayPauseBtn.textContent = "Play";
  els.playerCenterPlayIcon?.classList.remove("hidden");
  els.playerCenterPauseIcon?.classList.add("hidden");
  clearTimeout(state.controlsHideTimer);
  els.videoStage?.classList.add("controls-visible");
  saveWatchHistoryNow();
});

// Auto-hide controls on mouse/touch inactivity
["mousemove", "touchstart", "click"].forEach((evt) => {
  els.videoStage?.addEventListener(evt, () => {
    if (!state.playerLocked) showPlayerControls();
  }, { passive: true });
});

// Live preview thumbnail hovering over timeline scrubber
function updateScrubPreview(clientX) {
  const wrap = els.timelineTrackWrap;
  const dur = els.hlsVideo.duration;
  if (!wrap || !els.scrubPreviewBox || !Number.isFinite(dur) || dur <= 0) return;
  const rect = wrap.getBoundingClientRect();
  const ratio = Math.max(0, Math.min(1, (clientX - rect.left) / rect.width));
  els.scrubPreviewBox.style.left = `${Math.max(8, Math.min(92, ratio * 100))}%`;
  els.scrubPreviewTime.textContent = formatTime(ratio * dur);
  els.scrubPreviewBox.classList.remove("hidden");
}

els.timelineTrackWrap?.addEventListener("mousemove", (e) => updateScrubPreview(e.clientX));
els.timelineTrackWrap?.addEventListener("mouseleave", () => {
  if (!state.isSeeking) els.scrubPreviewBox?.classList.add("hidden");
});

// Seamless auto-advance to next Short Drama episode
els.hlsVideo.addEventListener("ended", () => {
  const next = getNextEpisode();
  if (next && state.activePlayerItem) {
    openPlayer(state.activePlayerItem, next);
  }
});

els.playerSeekbar.addEventListener("input", () => {
  state.isSeeking = true;
  const dur = els.hlsVideo.duration;
  const ratio = Number(els.playerSeekbar.value) / 1000;
  if (els.playerPlayedBar) els.playerPlayedBar.style.width = `${ratio * 100}%`;
  if (Number.isFinite(dur) && dur > 0) {
    const t = ratio * dur;
    els.playerCurrentTime.textContent = formatTime(t);
    if (els.scrubPreviewBox) {
      els.scrubPreviewBox.style.left = `${Math.max(8, Math.min(92, ratio * 100))}%`;
      els.scrubPreviewTime.textContent = formatTime(t);
      els.scrubPreviewBox.classList.remove("hidden");
    }
  }
});

els.playerSeekbar.addEventListener("change", () => {
  const dur = els.hlsVideo.duration;
  if (Number.isFinite(dur) && dur > 0) {
    seekToSeconds((Number(els.playerSeekbar.value) / 1000) * dur);
  }
  state.isSeeking = false;
  els.scrubPreviewBox?.classList.add("hidden");
});

const togglePlayPause = () => {
  if (els.hlsVideo.paused) els.hlsVideo.play().catch(() => {});
  else els.hlsVideo.pause();
};

els.playerSkipBackBtn.onclick = () => seekBySeconds(-10);
els.playerSkipFwdBtn.onclick = () => seekBySeconds(10);
els.playerCenterBackBtn?.addEventListener("click", () => seekBySeconds(-10));
els.playerCenterFwdBtn?.addEventListener("click", () => seekBySeconds(10));
els.playerCenterPlayBtn?.addEventListener("click", togglePlayPause);
els.playerPlayPauseBtn.onclick = togglePlayPause;

els.playerNextEpBtn.onclick = () => {
  const next = getNextEpisode();
  if (next && state.activePlayerItem) openPlayer(state.activePlayerItem, next);
};
els.playerSpeedSelect.onchange = () => {
  const rate = Number(els.playerSpeedSelect.value) || 1;
  els.hlsVideo.playbackRate = rate;
  showToast(`Playback speed: ${rate}x`);
};
els.playerMuteBtn.onclick = () => {
  els.hlsVideo.muted = !els.hlsVideo.muted;
  updateVolumeIcons();
};
els.playerVolumeSlider?.addEventListener("input", () => {
  const v = Number(els.playerVolumeSlider.value);
  els.hlsVideo.volume = v;
  els.hlsVideo.muted = v === 0;
  updateVolumeIcons();
});
els.playerFullscreenBtn.onclick = () => {
  if (document.fullscreenElement) document.exitFullscreen().catch(() => {});
  else els.videoStage.requestFullscreen?.().catch(() => {});
};
els.orientationToggleBtn.onclick = () => {
  state.portraitMode = !state.portraitMode;
  applyOrientationUi(true);
};

// Popovers, Episodes Drawer, Download, Cast & Lock Screen
els.playerSettingsBtn?.addEventListener("click", (e) => {
  e.stopPropagation();
  els.playerSubsPopover?.classList.add("hidden");
  els.playerEpisodesDrawer?.classList.add("hidden");
  els.playerQualityPopover?.classList.toggle("hidden");
  showPlayerControls(true);
});

const toggleSubsPopover = (e) => {
  e.stopPropagation();
  els.playerQualityPopover?.classList.add("hidden");
  els.playerEpisodesDrawer?.classList.add("hidden");
  els.playerSubsPopover?.classList.toggle("hidden");
  showPlayerControls(true);
};
els.playerSubsBtn?.addEventListener("click", toggleSubsPopover);
els.playerTopSubsBtn?.addEventListener("click", toggleSubsPopover);

els.playerEpisodesBtn?.addEventListener("click", (e) => {
  e.stopPropagation();
  els.playerQualityPopover?.classList.add("hidden");
  els.playerSubsPopover?.classList.add("hidden");
  els.playerEpisodesDrawer?.classList.toggle("hidden");
  showPlayerControls(true);
});
els.closeEpisodesDrawerBtn?.addEventListener("click", () => {
  els.playerEpisodesDrawer?.classList.add("hidden");
  showPlayerControls(true);
});

els.playerDownloadBtn?.addEventListener("click", () => {
  if (!state.activePlayerItem) return;
  if (!canDownloadItemOffline(state.activePlayerItem)) {
    showToast("This stream is streaming-only.");
    return;
  }
  startOfflineDownload({ seriesItem: state.activePlayerItem, episode: state.activePlayerEpisode });
});

els.playerCastBtn?.addEventListener("click", async () => {
  try {
    if (els.hlsVideo.remote && typeof els.hlsVideo.remote.prompt === "function") {
      await els.hlsVideo.remote.prompt();
    } else {
      showToast("Cast is not available in this browser.");
    }
  } catch (_) {
    showToast("No cast devices found.");
  }
});

els.playerLockBtn?.addEventListener("click", (e) => {
  e.stopPropagation();
  state.playerLocked = true;
  els.videoStage.classList.add("screen-locked");
  els.playerLockOverlay?.classList.remove("hidden");
});
els.playerUnlockBtn?.addEventListener("click", (e) => {
  e.stopPropagation();
  state.playerLocked = false;
  els.videoStage.classList.remove("screen-locked");
  els.playerLockOverlay?.classList.add("hidden");
  showPlayerControls(true);
});

// Keyboard shortcuts inside Player modal
document.addEventListener("keydown", (e) => {
  if (els.playerModal.classList.contains("hidden")) return;
  if (["INPUT", "SELECT", "TEXTAREA"].includes(document.activeElement?.tagName)) return;
  if (e.code === "Space") {
    e.preventDefault();
    togglePlayPause();
  } else if (e.code === "ArrowLeft") {
    e.preventDefault();
    seekBySeconds(-10);
  } else if (e.code === "ArrowRight") {
    e.preventDefault();
    seekBySeconds(10);
  } else if (e.code === "ArrowUp") {
    e.preventDefault();
    els.hlsVideo.volume = Math.min(1, (els.hlsVideo.volume || 0) + 0.05);
    els.hlsVideo.muted = false;
    updateVolumeIcons();
  } else if (e.code === "ArrowDown") {
    e.preventDefault();
    els.hlsVideo.volume = Math.max(0, (els.hlsVideo.volume || 0) - 0.05);
    updateVolumeIcons();
  } else if (e.key === "f" || e.key === "F") {
    els.playerFullscreenBtn.click();
  } else if (e.key === "m" || e.key === "M") {
    els.playerMuteBtn.click();
  } else if (e.code === "Escape") {
    if (els.playerQualityPopover && !els.playerQualityPopover.classList.contains("hidden")) {
      els.playerQualityPopover.classList.add("hidden");
    } else if (els.playerSubsPopover && !els.playerSubsPopover.classList.contains("hidden")) {
      els.playerSubsPopover.classList.add("hidden");
    } else if (els.playerEpisodesDrawer && !els.playerEpisodesDrawer.classList.contains("hidden")) {
      els.playerEpisodesDrawer.classList.add("hidden");
    } else {
      stopPlayerMedia();
      els.playerModal.classList.add("hidden");
    }
  }
});

// =========================================================================
// Auth & Modals Wiring
// =========================================================================
function openAuthModal() {
  els.authStatus.classList.add("hidden");
  els.authModal.classList.remove("hidden");
}

function showAuthError(msg) {
  els.authStatus.textContent = msg;
  els.authStatus.classList.remove("hidden");
}

els.modalGoogleBtn.onclick = async () => {
  try {
    await signInWithPopup(auth, new GoogleAuthProvider());
    els.authModal.classList.add("hidden");
    showToast("Signed in with Google");
  } catch (err) {
    showAuthError(err.message || "Google Sign-In failed.");
  }
};

els.toggleAuthModeBtn.onclick = () => {
  state.isSignUp = !state.isSignUp;
  els.authModalTitle.textContent = state.isSignUp ? "Create XtreamGO Account" : "Sign In to XtreamGO";
  els.emailSubmitBtn.textContent = state.isSignUp ? "Create Account" : "Sign In";
  els.toggleAuthModeBtn.textContent = state.isSignUp ? "Use Existing Account" : "Create Account";
};

els.emailAuthForm.addEventListener("submit", async (e) => {
  e.preventDefault();
  els.authStatus.classList.add("hidden");
  els.authStatus.classList.remove("status-ok");
  els.authStatus.classList.add("status-err");
  const email = els.authEmail.value.trim();
  const pass = els.authPassword.value;
  try {
    if (state.isSignUp) {
      await createUserWithEmailAndPassword(auth, email, pass);
      showToast("Account created!");
    } else {
      await signInWithEmailAndPassword(auth, email, pass);
      showToast("Welcome back!");
    }
    els.authModal.classList.add("hidden");
  } catch (err) {
    showAuthError(err.message || "Authentication failed.");
  }
});

if (els.forgotPasswordBtn) {
  els.forgotPasswordBtn.onclick = async () => {
    const email = (els.authEmail?.value || "").trim();
    if (!email) {
      showAuthError("Please enter your email address first to reset your password.");
      return;
    }
    try {
      await sendPasswordResetEmail(auth, email);
      els.authStatus.classList.remove("hidden", "status-err");
      els.authStatus.classList.add("status-ok");
      els.authStatus.textContent = `Password reset link sent to ${email}. Check your inbox.`;
    } catch (err) {
      els.authStatus.classList.remove("status-ok");
      els.authStatus.classList.add("status-err");
      showAuthError(err.message || "Unable to send password reset email.");
    }
  };
}

els.authActionBtn.onclick = () => {
  if (state.user) setActiveTab("PROFILE");
  else openAuthModal();
};

els.closeAuthModal.onclick = () => els.authModal.classList.add("hidden");
els.closeDetailModal.onclick = () => els.detailModal.classList.add("hidden");
els.closePlayerModal.onclick = () => {
  stopPlayerMedia();
  els.playerModal.classList.add("hidden");
};
els.retryCloudSyncBtn.onclick = () => startPublicListeners();

// Expandable Header Search & Notifications Wiring
els.navSearchToggleBtn?.addEventListener("click", (e) => {
  e.stopPropagation();
  const open = els.navSearchWrap?.classList.toggle("open");
  if (open) {
    els.navSearchInput?.focus();
  }
});

const syncSearchValue = (val) => {
  state.search = val;
  if (els.searchInput && els.searchInput.value !== val) els.searchInput.value = val;
  if (els.navSearchInput && els.navSearchInput.value !== val) els.navSearchInput.value = val;
  if (["DOWNLOADS", "PROFILE", "LIVE_TV"].includes(state.tab) && val.trim()) {
    state.tab = "ALL";
  }
  renderAll();
};

els.navSearchInput?.addEventListener("input", (e) => syncSearchValue(e.target.value));
els.searchInput.addEventListener("input", (e) => syncSearchValue(e.target.value));

els.navNotifBtn?.addEventListener("click", (e) => {
  e.stopPropagation();
  const nextHidden = !els.notifPopover?.classList.contains("hidden");
  els.notifPopover?.classList.toggle("hidden", nextHidden);
  els.navNotifBtn.setAttribute("aria-expanded", String(!nextHidden));
  if (!nextHidden) renderNotificationsPopover();
});

document.addEventListener("click", (e) => {
  if (els.notifPopover && !els.notifPopover.classList.contains("hidden") && !e.target.closest(".nav-notif-wrap")) {
    els.notifPopover.classList.add("hidden");
    els.navNotifBtn?.setAttribute("aria-expanded", "false");
  }
  if (els.playerQualityPopover && !e.target.closest("#playerQualityPopover") && !e.target.closest("#playerSettingsBtn")) {
    els.playerQualityPopover.classList.add("hidden");
  }
  if (els.playerSubsPopover && !e.target.closest("#playerSubsPopover") && !e.target.closest("#playerSubsBtn") && !e.target.closest("#playerTopSubsBtn")) {
    els.playerSubsPopover.classList.add("hidden");
  }
});

// Nav wiring
els.brandHomeBtn.onclick = () => setActiveTab("ALL");
els.navTabs?.addEventListener("click", (e) => {
  const btn = e.target.closest("[data-tab]");
  if (btn) setActiveTab(btn.dataset.tab);
});
els.mobileQuickPills?.addEventListener("click", (e) => {
  const btn = e.target.closest("[data-quick-tab]");
  if (btn) setActiveTab(btn.dataset.quickTab);
});
els.mobileNav?.addEventListener("click", (e) => {
  const searchBtn = e.target.closest("[data-action='SEARCH']");
  if (searchBtn) {
    els.navSearchWrap?.classList.add("open");
    els.navSearchInput?.focus();
    window.scrollTo({ top: 0, behavior: "smooth" });
    return;
  }
  const btn = e.target.closest("[data-tab]");
  if (btn) setActiveTab(btn.dataset.tab);
});
if (els.liveSearchInput) {
  els.liveSearchInput.addEventListener("input", (e) => {
    state.liveSearch = e.target.value;
    if (state.tab === "LIVE_TV") renderAll();
  });
}

// APK & Privacy modals
function renderInstallGuide(mode) {
  els.installTabMobile.classList.toggle("active", mode === "mobile");
  els.installTabTv.classList.toggle("active", mode === "tv");
  clearChildren(els.installStepsBox);
  const steps = mode === "tv"
    ? [
        "1. Open Downloader on Android TV / Firestick and enter the XtreamGO APK link.",
        "2. In TV Settings → Security, allow installing unknown apps for Downloader.",
        "3. Tap Install and launch XtreamGO on your TV."
      ]
    : [
        "1. Tap Download APK (Latest) to save XtreamGO-release.apk.",
        "2. Enable 'Install from Unknown Sources' for your browser when prompted.",
        "3. Tap Install and enjoy offline Shorts & Dramas."
      ];
  steps.forEach((s) => {
    const p = createEl("p", "", s);
    p.style.marginBottom = "6px";
    els.installStepsBox.appendChild(p);
  });
}

els.openApkModalBtn.onclick = () => els.apkModal.classList.remove("hidden");
els.footerApkBtn.onclick = () => els.apkModal.classList.remove("hidden");
els.closeApkModalBtn.onclick = () => els.apkModal.classList.add("hidden");
els.installTabMobile.onclick = () => renderInstallGuide("mobile");
els.installTabTv.onclick = () => renderInstallGuide("tv");
els.copyApkLinkBtn.onclick = async () => {
  try {
    await navigator.clipboard.writeText(els.apkDownloadAnchor.href);
    showToast("APK download link copied!");
  } catch (_) {
    showToast("Unable to copy link automatically.");
  }
};
els.footerPrivacyBtn.onclick = () => els.privacyModal.classList.remove("hidden");
els.closePrivacyModalBtn.onclick = () => els.privacyModal.classList.add("hidden");

if (els.playerPipBtn) {
  els.playerPipBtn.onclick = async () => {
    try {
      if (document.pictureInPictureElement) await document.exitPictureInPicture();
      else if (els.hlsVideo && document.pictureInPictureEnabled) await els.hlsVideo.requestPictureInPicture();
    } catch (_) {
      showToast("Picture-in-Picture is not supported on this browser.");
    }
  };
}

if (els.openResolverBtn) {
  els.openResolverBtn.onclick = () => {
    els.resolverError?.classList.add("hidden");
    els.resolverModal?.classList.remove("hidden");
  };
}
if (els.closeResolverModalBtn) {
  els.closeResolverModalBtn.onclick = () => els.resolverModal?.classList.add("hidden");
}
if (els.resolverForm) {
  els.resolverForm.addEventListener("submit", (e) => {
    e.preventDefault();
    els.resolverError?.classList.add("hidden");
    try {
      const resolved = resolveStreamInput(
        els.resolverInput.value,
        els.resolverMediaType.value,
        els.resolverSeason.value,
        els.resolverEpisode.value
      );
      els.resolverModal.classList.add("hidden");
      openPlayer({
        id: resolved.id,
        title: resolved.metadata.title,
        type: resolved.mediaType === "anime" ? "ANIME" : resolved.mediaType === "tv" ? "SHORT_DRAMA" : "MOVIE",
        sourceType: resolved.playbackType === "iframe" ? "WEB_EMBED" : "DIRECT_URL",
        videoUrl: resolved.streamUrl,
        supportsOfflineDownload: resolved.supportsOfflineDownload,
        fallbacks: resolved.fallbacks
      });
    } catch (err) {
      els.resolverError.textContent = err?.message || "Invalid input.";
      els.resolverError.classList.remove("hidden");
    }
  });
}

window.addEventListener("online", () => {
  updateNetworkUi();
  startPublicListeners();
});
window.addEventListener("offline", updateNetworkUi);

const headerDownloadBtn = document.getElementById("headerDownloadBtn");
if (headerDownloadBtn) {
  headerDownloadBtn.onclick = () => {
    state.tab = "DOWNLOADS";
    if (els.navTabs) {
      els.navTabs.querySelectorAll(".nav-pill").forEach((b) => b.classList.remove("active"));
    }
    renderAll();
    window.scrollTo({ top: 0, behavior: "smooth" });
  };
}

// Scroll-reactive Netflix navbar (transparent over hero -> frosted obsidian glass on scroll)
const mainNavbarEl = document.getElementById("mainNavbar");
if (mainNavbarEl) {
  const syncNavScroll = () => {
    mainNavbarEl.classList.toggle("scrolled", window.scrollY > 36);
  };
  window.addEventListener("scroll", syncNavScroll, { passive: true });
  syncNavScroll();
}

// Wire 4-column Netflix-style footer quick navigation links
document.querySelectorAll("[data-footer-tab]").forEach((btn) => {
  btn.addEventListener("click", () => {
    const targetTab = btn.getAttribute("data-footer-tab");
    if (targetTab) {
      setActiveTab(targetTab);
      window.scrollTo({ top: 0, behavior: "smooth" });
    }
  });
});

function playXtreamIntro() {
  const overlay = document.getElementById("xtreamIntroOverlay");
  const canvas = document.getElementById("xtreamIntroEmbers");
  if (!overlay) return;

  let finished = false;
  let rafId = 0;
  const startedAt = performance.now();
  const durationMs = 3480;

  const ctx = canvas && canvas.getContext ? canvas.getContext("2d") : null;
  const embers = Array.from({ length: 20 }, (_, i) => ({
    angle: ((i * 137.508) % 360) * (Math.PI / 180),
    dist: 0.16 + (i % 6) * 0.085,
    r: 1.2 + (i % 3) * 0.85,
    phase: (i % 5) * 0.06,
    weight: 0.45 + (i % 4) * 0.14
  }));

  const easeOut = (x) => 1 - Math.pow(Math.max(0, Math.min(1, 1 - x)), 3);

  const finish = () => {
    if (finished) return;
    finished = true;
    if (rafId) cancelAnimationFrame(rafId);
    overlay.remove();
  };

  const frame = (now) => {
    if (finished) return;
    const p = Math.min(1, Math.max(0, (now - startedAt) / durationMs));
    if (ctx && canvas) {
      const dpr = Math.min(2, window.devicePixelRatio || 1);
      const w = overlay.clientWidth || window.innerWidth;
      const h = overlay.clientHeight || window.innerHeight;
      if (canvas.width !== Math.round(w * dpr) || canvas.height !== Math.round(h * dpr)) {
        canvas.width = Math.round(w * dpr);
        canvas.height = Math.round(h * dpr);
      }
      ctx.setTransform(dpr, 0, 0, dpr, 0, 0);
      ctx.clearRect(0, 0, w, h);

      const cx = w * 0.5;
      const cy = h * 0.5 - 26;
      const minDim = Math.min(w, h);

      // Soft breathing golden aura behind the real XtreamGO emblem
      const glowIn = easeOut(Math.min(1, p / 0.34));
      const rGlow = minDim * 0.44 * (0.68 + 0.32 * glowIn);
      const g = ctx.createRadialGradient(cx, cy, 0, cx, cy, rGlow);
      g.addColorStop(0, `rgba(245, 158, 11, ${0.26 * glowIn})`);
      g.addColorStop(0.4, `rgba(107, 52, 8, ${0.14 * glowIn})`);
      g.addColorStop(1, "rgba(7, 7, 9, 0)");
      ctx.fillStyle = g;
      ctx.beginPath();
      ctx.arc(cx, cy, rGlow, 0, Math.PI * 2);
      ctx.fill();

      // Delicate rising golden embers
      embers.forEach((em) => {
        const ep = Math.max(0, Math.min(1, (p - 0.08 - em.phase) / 0.72));
        if (ep > 0 && ep < 1) {
          const dist = minDim * em.dist * (0.45 + 0.55 * easeOut(ep));
          const ex = cx + Math.cos(em.angle) * dist;
          const ey = cy + Math.sin(em.angle) * dist - ep * 18;
          ctx.fillStyle = `rgba(253, 230, 138, ${Math.sin(ep * Math.PI) * em.weight * 0.72})`;
          ctx.beginPath();
          ctx.arc(ex, ey, em.r, 0, Math.PI * 2);
          ctx.fill();
        }
      });
    }

    if (p >= 1) finish();
    else rafId = requestAnimationFrame(frame);
  };

  rafId = requestAnimationFrame(frame);
}

// =========================================================================
// Boot
// =========================================================================
playXtreamIntro();
updateNetworkUi();
checkParentalLockOnOpen();
renderInstallGuide("mobile");
loadOfflineMeta().then(() => renderAll());
startPublicListeners();

onAuthStateChanged(auth, (user) => {
  const nextUid = user ? user.uid : null;
  const authChanged = !state.hasAuthInit || nextUid !== state.lastUid;
  state.hasAuthInit = true;
  state.lastUid = nextUid;
  state.user = user;
  if (!user) {
    state.favorites = new Map();
    state.history = [];
    state.profile = null;
  }
  updateAuthAvatar();
  if (authChanged) startPublicListeners();
  renderAll();
});
