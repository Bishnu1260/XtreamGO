// Shared Firebase Web configuration for XtreamGO (synced with app/google-services.json & firestore.rules)
export const FIREBASE_CONFIG = {
  apiKey: "AIzaSyAlDfyUdWVvVpgtim6QQ_u7FudKMPieCJg",
  authDomain: "gen-lang-client-0998109348.firebaseapp.com",
  projectId: "gen-lang-client-0998109348",
  storageBucket: "gen-lang-client-0998109348.firebasestorage.app",
  messagingSenderId: "414243950868",
  appId: "1:414243950868:android:fdbe12e0249d5384c83201"
};

export const FIRESTORE_DATABASE_ID = "ai-studio-android-xtreamgo-ef2d4b08-7dcf-4bf0-bcc6-57605d942ff3";

export const XTREAM_DB_CONSOLE_LINKS = {
  firestore: `https://console.firebase.google.com/project/${FIREBASE_CONFIG.projectId}/firestore/databases/${FIRESTORE_DATABASE_ID}/data`,
  storage: `https://console.firebase.google.com/project/${FIREBASE_CONFIG.projectId}/storage/${FIREBASE_CONFIG.storageBucket}/files`,
  auth: `https://console.firebase.google.com/project/${FIREBASE_CONFIG.projectId}/authentication/users`
};

export function sanitizeDocId(raw, prefix = "item") {
  const cleaned = String(raw || "")
    .trim()
    .replace(/[^a-zA-Z0-9_-]/g, "_")
    .replace(/_+/g, "_")
    .replace(/^_+|_+$/g, "")
    .slice(0, 110);
  if (cleaned.length >= 1) return cleaned;
  return `${prefix}_${Date.now()}`;
}

export function splitCommaList(value) {
  return String(value || "")
    .split(",")
    .map((s) => s.trim())
    .filter(Boolean);
}

export function clearChildren(el) {
  while (el && el.firstChild) {
    el.removeChild(el.firstChild);
  }
}

export function createEl(tag, className, text) {
  const node = document.createElement(tag);
  if (className) node.className = className;
  if (text !== undefined && text !== null) node.textContent = String(text);
  return node;
}
