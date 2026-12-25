import { initializeApp } from "https://www.gstatic.com/firebasejs/10.14.1/firebase-app.js";
import {
  getAuth,
  onAuthStateChanged,
  signInWithPopup,
  GoogleAuthProvider,
  signInWithEmailAndPassword,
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
  XTREAM_DB_CONSOLE_LINKS,
  sanitizeDocId,
  splitCommaList,
  clearChildren,
  createEl
} from "/firebase-config.js";

const app = initializeApp(FIREBASE_CONFIG);
const auth = getAuth(app);
const db = getFirestore(app, FIRESTORE_DATABASE_ID);

const state = {
  user: null,
  catalog: [],
  channels: [],
  categories: [],
  unsubs: []
};

const els = {
  firestoreConsoleLink: document.getElementById("firestoreConsoleLink"),
  storageConsoleLink: document.getElementById("storageConsoleLink"),
  authConsoleLink: document.getElementById("authConsoleLink"),
  adminUserBadge: document.getElementById("adminUserBadge"),
  adminAuthBtn: document.getElementById("adminAuthBtn"),
  adminStatusBanner: document.getElementById("adminStatusBanner"),
  adminLoginPanel: document.getElementById("adminLoginPanel"),
  adminLoginForm: document.getElementById("adminLoginForm"),
  adminEmail: document.getElementById("adminEmail"),
  adminPassword: document.getElementById("adminPassword"),
  adminGoogleBtn: document.getElementById("adminGoogleBtn"),
  adminWorkspace: document.getElementById("adminWorkspace"),
  adminSubTabs: document.getElementById("adminSubTabs"),
  paneVOD: document.getElementById("paneVOD"),
  paneLIVE: document.getElementById("paneLIVE"),
  paneCATEGORIES: document.getElementById("paneCATEGORIES"),
  vodForm: document.getElementById("vodForm"),
  vodFormTitle: document.getElementById("vodFormTitle"),
  vodId: document.getElementById("vodId"),
  vodTitle: document.getElementById("vodTitle"),
  vodType: document.getElementById("vodType"),
  vodSourceType: document.getElementById("vodSourceType"),
  vodVideoUrl: document.getElementById("vodVideoUrl"),
  vodPosterUrl: document.getElementById("vodPosterUrl"),
  vodBackdropUrl: document.getElementById("vodBackdropUrl"),
  vodDuration: document.getElementById("vodDuration"),
  vodYear: document.getElementById("vodYear"),
  vodRating: document.getElementById("vodRating"),
  vodDirector: document.getElementById("vodDirector"),
  vodCast: document.getElementById("vodCast"),
  vodGenres: document.getElementById("vodGenres"),
  vodExternalPkg: document.getElementById("vodExternalPkg"),
  vodFallbackUrl: document.getElementById("vodFallbackUrl"),
  vodCategoryChecks: document.getElementById("vodCategoryChecks"),
  vodPinned: document.getElementById("vodPinned"),
  vodPinSection: document.getElementById("vodPinSection"),
  vodPinOrder: document.getElementById("vodPinOrder"),
  vodSynopsis: document.getElementById("vodSynopsis"),
  vodResetBtn: document.getElementById("vodResetBtn"),
  vodCount: document.getElementById("vodCount"),
  vodTableBody: document.getElementById("vodTableBody"),
  liveForm: document.getElementById("liveForm"),
  liveFormTitle: document.getElementById("liveFormTitle"),
  liveId: document.getElementById("liveId"),
  liveName: document.getElementById("liveName"),
  liveStreamUrl: document.getElementById("liveStreamUrl"),
  liveCountry: document.getElementById("liveCountry"),
  liveCategory: document.getElementById("liveCategory"),
  liveLogo: document.getElementById("liveLogo"),
  liveCurrentShow: document.getElementById("liveCurrentShow"),
  liveResetBtn: document.getElementById("liveResetBtn"),
  liveCount: document.getElementById("liveCount"),
  liveTableBody: document.getElementById("liveTableBody"),
  catForm: document.getElementById("catForm"),
  catName: document.getElementById("catName"),
  catScope: document.getElementById("catScope"),
  catOrder: document.getElementById("catOrder"),
  catTableBody: document.getElementById("catTableBody"),
  bannerForm: document.getElementById("bannerForm"),
  bannerTitle: document.getElementById("bannerTitle"),
  bannerActive: document.getElementById("bannerActive"),
  bannerMessage: document.getElementById("bannerMessage")
};

els.firestoreConsoleLink.href = XTREAM_DB_CONSOLE_LINKS.firestore;
els.storageConsoleLink.href = XTREAM_DB_CONSOLE_LINKS.storage;
els.authConsoleLink.href = XTREAM_DB_CONSOLE_LINKS.auth;

function setStatus(message, ok = true) {
  els.adminStatusBanner.textContent = message;
  els.adminStatusBanner.className = `status-banner ${ok ? "status-ok" : "status-err"}`;
  els.adminStatusBanner.classList.remove("hidden");
}

function stopListeners() {
  state.unsubs.forEach((fn) => {
    try { fn(); } catch (_) {}
  });
  state.unsubs = [];
}

function startAdminListeners() {
  stopListeners();

  state.unsubs.push(
    onSnapshot(
      collection(db, "catalog"),
      (snap) => {
        state.catalog = snap.docs
          .map((d) => ({ id: d.id, ...d.data() }))
          .filter((i) => !i.isDeleted)
          .sort((a, b) => (b.updatedAtMs || b.createdAtMs || 0) - (a.updatedAtMs || a.createdAtMs || 0));
        renderVodTable();
      },
      (err) => setStatus(`Catalog sync error: ${err.message}`, false)
    )
  );

  state.unsubs.push(
    onSnapshot(
      collection(db, "channels"),
      (snap) => {
        state.channels = snap.docs
          .map((d) => ({ id: d.id, ...d.data() }))
          .filter((c) => !c.isDeleted)
          .sort((a, b) => (a.name || "").localeCompare(b.name || ""));
        renderLiveTable();
      },
      (err) => setStatus(`Channels sync error: ${err.message}`, false)
    )
  );

  state.unsubs.push(
    onSnapshot(
      collection(db, "categories"),
      (snap) => {
        state.categories = snap.docs
          .map((d) => ({ id: d.id, ...d.data() }))
          .filter((c) => !c.isDeleted)
          .sort((a, b) => (a.order || 0) - (b.order || 0));
        renderCategoryCheckboxes();
        renderCategoriesTable();
      },
      (err) => setStatus(`Categories sync error: ${err.message}`, false)
    )
  );

  state.unsubs.push(
    onSnapshot(
      doc(db, "app_config", "banner"),
      (snap) => {
        if (snap.exists()) {
          const b = snap.data();
          els.bannerTitle.value = b.title || "";
          els.bannerMessage.value = b.message || "";
          els.bannerActive.checked = Boolean(b.active);
        }
      },
      (err) => setStatus(`Banner sync error: ${err.message}`, false)
    )
  );
}

function renderCategoryCheckboxes(selected = []) {
  const chosen = new Set(selected.map((s) => String(s).toLowerCase()));
  clearChildren(els.vodCategoryChecks);
  if (!state.categories.length) {
    els.vodCategoryChecks.appendChild(createEl("span", "", "Create categories in the Categories tab to tag items."));
    return;
  }
  state.categories.forEach((cat) => {
    const label = createEl("label", "check-chip");
    const cb = document.createElement("input");
    cb.type = "checkbox";
    cb.value = cat.name;
    cb.checked = chosen.has(cat.name.toLowerCase());
    label.append(cb, document.createTextNode(cat.name));
    els.vodCategoryChecks.appendChild(label);
  });
}

function renderVodTable() {
  els.vodCount.textContent = String(state.catalog.length);
  clearChildren(els.vodTableBody);

  state.catalog.forEach((item) => {
    const tr = document.createElement("tr");
    tr.appendChild(createEl("td", "", item.title));
    tr.appendChild(createEl("td", "", item.type));
    tr.appendChild(
      createEl(
        "td",
        "",
        item.showFirstOnHome ? `${item.pinSection || "HERO"} #${item.pinOrder || 1}` : "Standard"
      )
    );
    tr.appendChild(createEl("td", "", item.sourceType || "DIRECT_URL"));

    const actionsTd = document.createElement("td");
    actionsTd.style.display = "flex";
    actionsTd.style.gap = "8px";
    actionsTd.style.flexWrap = "wrap";

    const editBtn = createEl("button", "btn btn-outline btn-sm", "Edit");
    editBtn.onclick = () => populateVodForm(item);

    const pinBtn = createEl("button", "btn btn-outline btn-sm", item.showFirstOnHome ? "Unpin" : "Pin Home");
    pinBtn.onclick = () => toggleVodPin(item);

    const delBtn = createEl("button", "btn btn-danger btn-sm", "Delete");
    delBtn.onclick = () => deleteVodItem(item.id);

    actionsTd.append(editBtn, pinBtn, delBtn);
    tr.appendChild(actionsTd);
    els.vodTableBody.appendChild(tr);
  });
}

function populateVodForm(item) {
  els.vodFormTitle.textContent = `Editing: ${item.title}`;
  els.vodId.value = item.id;
  els.vodTitle.value = item.title || "";
  els.vodType.value = item.type === "SHORT_DRAMA" ? "SHORT_DRAMA" : "MOVIE";
  els.vodSourceType.value = item.sourceType || "DIRECT_URL";
  els.vodVideoUrl.value = item.videoUrl || "";
  els.vodPosterUrl.value = item.posterUrl || "";
  els.vodBackdropUrl.value = item.backdropUrl || "";
  els.vodDuration.value = item.duration || "";
  els.vodYear.value = item.year || "";
  els.vodRating.value = String(item.rating ?? 8.5);
  els.vodDirector.value = item.director || "";
  els.vodCast.value = (item.cast || []).join(", ");
  els.vodGenres.value = (item.genres || []).join(", ");
  els.vodExternalPkg.value = item.externalPackageName || "";
  els.vodFallbackUrl.value = item.fallbackUrl || "";
  els.vodPinned.checked = Boolean(item.showFirstOnHome);
  els.vodPinSection.value = item.pinSection === "SPOTLIGHT" ? "SPOTLIGHT" : "HERO";
  els.vodPinOrder.value = String(item.pinOrder || 1);
  els.vodSynopsis.value = item.synopsis || "";
  renderCategoryCheckboxes(item.categories || []);
  window.scrollTo({ top: 0, behavior: "smooth" });
}

function resetVodForm() {
  els.vodForm.reset();
  els.vodId.value = "";
  els.vodFormTitle.textContent = "Add Movie or Short Drama";
  renderCategoryCheckboxes([]);
}

async function toggleVodPin(item) {
  try {
    const nextPinned = !item.showFirstOnHome;
    await setDoc(
      doc(db, "catalog", item.id),
      {
        id: item.id,
        title: item.title,
        type: item.type || "MOVIE",
        videoUrl: item.videoUrl || "",
        showFirstOnHome: nextPinned,
        homePriority: nextPinned ? (item.pinOrder || 1) : 999,
        pinSection: item.pinSection || "HERO",
        pinOrder: nextPinned ? (item.pinOrder || 1) : 0,
        isDeleted: false,
        updatedAtMs: Date.now(),
        updatedAt: serverTimestamp()
      },
      { merge: true }
    );
    setStatus(nextPinned ? `Pinned "${item.title}" to Home!` : `Unpinned "${item.title}".`);
  } catch (err) {
    setStatus(`Pin update failed: ${err.message}`, false);
  }
}

async function deleteVodItem(id) {
  try {
    await deleteDoc(doc(db, "catalog", id));
    setStatus(`Deleted item "${id}" from cloud database.`);
  } catch (err) {
    setStatus(`Delete failed: ${err.message}`, false);
  }
}

function renderLiveTable() {
  els.liveCount.textContent = String(state.channels.length);
  clearChildren(els.liveTableBody);

  state.channels.forEach((ch) => {
    const tr = document.createElement("tr");
    tr.appendChild(createEl("td", "", ch.name));
    tr.appendChild(createEl("td", "", ch.country || "GLOBAL"));
    tr.appendChild(createEl("td", "", ch.category || "Live"));

    const actionsTd = document.createElement("td");
    actionsTd.style.display = "flex";
    actionsTd.style.gap = "8px";
    const editBtn = createEl("button", "btn btn-outline btn-sm", "Edit");
    editBtn.onclick = () => {
      els.liveId.value = ch.id;
      els.liveFormTitle.textContent = `Editing Channel: ${ch.name}`;
      els.liveName.value = ch.name || "";
      els.liveStreamUrl.value = ch.streamUrl || "";
      els.liveCountry.value = ch.country || "US";
      els.liveCategory.value = ch.category || "Entertainment";
      els.liveLogo.value = ch.logo || "";
      els.liveCurrentShow.value = ch.currentShow || "";
    };
    const delBtn = createEl("button", "btn btn-danger btn-sm", "Delete");
    delBtn.onclick = async () => {
      try {
        await deleteDoc(doc(db, "channels", ch.id));
        setStatus(`Deleted channel "${ch.name}".`);
      } catch (err) {
        setStatus(`Delete failed: ${err.message}`, false);
      }
    };
    actionsTd.append(editBtn, delBtn);
    tr.appendChild(actionsTd);
    els.liveTableBody.appendChild(tr);
  });
}

function renderCategoriesTable() {
  clearChildren(els.catTableBody);
  state.categories.forEach((cat) => {
    const tr = document.createElement("tr");
    tr.appendChild(createEl("td", "", cat.name));
    tr.appendChild(createEl("td", "", cat.scope));
    tr.appendChild(createEl("td", "", String(cat.order ?? 0)));

    const td = document.createElement("td");
    const delBtn = createEl("button", "btn btn-danger btn-sm", "Delete");
    delBtn.onclick = async () => {
      try {
        if (String(cat.id).startsWith("builtin_")) {
          await setDoc(
            doc(db, "categories", cat.id),
            {
              id: cat.id,
              name: cat.name,
              scope: cat.scope || "ALL",
              order: Number(cat.order || 1),
              isDeleted: true,
              updatedAtMs: Date.now(),
              updatedAt: serverTimestamp()
            },
            { merge: true }
          );
        } else {
          await deleteDoc(doc(db, "categories", cat.id));
        }
        setStatus(`Deleted category "${cat.name}".`);
      } catch (err) {
        setStatus(`Delete failed: ${err.message}`, false);
      }
    };
    td.appendChild(delBtn);
    tr.appendChild(td);
    els.catTableBody.appendChild(tr);
  });
}

els.vodForm.addEventListener("submit", async (e) => {
  e.preventDefault();
  const title = els.vodTitle.value.trim();
  const docId = sanitizeDocId(els.vodId.value || title, "vod");
  const isPinned = els.vodPinned.checked;
  const pinOrder = Number(els.vodPinOrder.value || 1);
  const selectedCats = [...els.vodCategoryChecks.querySelectorAll("input:checked")].map((c) => c.value);
  const genres = splitCommaList(els.vodGenres.value);
  const cast = splitCommaList(els.vodCast.value);

  const payload = {
    id: docId,
    title: title.slice(0, 200),
    type: els.vodType.value === "SHORT_DRAMA" ? "SHORT_DRAMA" : "MOVIE",
    posterUrl: els.vodPosterUrl.value.trim().slice(0, 2048),
    backdropUrl: els.vodBackdropUrl.value.trim().slice(0, 2048),
    rating: Math.min(10, Math.max(0, Number(els.vodRating.value || 8.5))),
    year: els.vodYear.value.trim().slice(0, 20),
    duration: els.vodDuration.value.trim().slice(0, 60),
    synopsis: els.vodSynopsis.value.trim().slice(0, 2000),
    genres: genres.slice(0, 15),
    categories: selectedCats.slice(0, 15),
    director: els.vodDirector.value.trim().slice(0, 240),
    cast: cast.slice(0, 30),
    videoUrl: els.vodVideoUrl.value.trim().slice(0, 2048),
    sourceType: els.vodSourceType.value,
    externalPackageName: els.vodExternalPkg.value.trim().slice(0, 200),
    fallbackUrl: els.vodFallbackUrl.value.trim().slice(0, 2048),
    provider: "XtreamGO Admin Web",
    showFirstOnHome: isPinned,
    homePriority: isPinned ? pinOrder : 999,
    pinSection: els.vodPinSection.value === "SPOTLIGHT" ? "SPOTLIGHT" : "HERO",
    pinOrder: isPinned ? pinOrder : 0,
    isDeleted: false,
    updatedAtMs: Date.now(),
    updatedAt: serverTimestamp()
  };

  if (!els.vodId.value) {
    payload.createdAtMs = Date.now();
  }

  try {
    await setDoc(doc(db, "catalog", docId), payload, { merge: true });
    setStatus(`Saved "${title}" to Cloud Firestore! Live in the Android & Web apps now.`);
    resetVodForm();
  } catch (err) {
    setStatus(`Save failed (check Admin permission): ${err.message}`, false);
  }
});

els.vodResetBtn.onclick = resetVodForm;

els.liveForm.addEventListener("submit", async (e) => {
  e.preventDefault();
  const name = els.liveName.value.trim();
  const docId = sanitizeDocId(els.liveId.value || name, "live");
  const cat = els.liveCategory.value.trim() || "Entertainment";
  const payload = {
    id: docId,
    name: name.slice(0, 200),
    streamUrl: els.liveStreamUrl.value.trim().slice(0, 2048),
    country: (els.liveCountry.value.trim() || "US").slice(0, 20),
    category: cat.slice(0, 60),
    categories: [cat],
    logo: els.liveLogo.value.trim().slice(0, 2048),
    currentShow: els.liveCurrentShow.value.trim().slice(0, 180),
    isLive: true,
    showFirstOnHome: false,
    homePriority: 50,
    pinSection: "SPOTLIGHT",
    pinOrder: 0,
    isDeleted: false,
    updatedAtMs: Date.now(),
    updatedAt: serverTimestamp()
  };
  if (!els.liveId.value) {
    payload.createdAtMs = Date.now();
  }

  try {
    await setDoc(doc(db, "channels", docId), payload, { merge: true });
    setStatus(`Saved Live TV channel "${name}".`);
    els.liveForm.reset();
    els.liveId.value = "";
    els.liveFormTitle.textContent = "Add Live TV Channel";
  } catch (err) {
    setStatus(`Save channel failed: ${err.message}`, false);
  }
});

els.liveResetBtn.onclick = () => {
  els.liveForm.reset();
  els.liveId.value = "";
  els.liveFormTitle.textContent = "Add Live TV Channel";
};

els.catForm.addEventListener("submit", async (e) => {
  e.preventDefault();
  const name = els.catName.value.trim();
  const docId = sanitizeDocId(name, "cat");
  try {
    await setDoc(
      doc(db, "categories", docId),
      {
        id: docId,
        name: name.slice(0, 60),
        scope: els.catScope.value,
        order: Number(els.catOrder.value || 1),
        isDeleted: false,
        createdAtMs: Date.now(),
        updatedAtMs: Date.now(),
        updatedAt: serverTimestamp()
      },
      { merge: true }
    );
    setStatus(`Saved category "${name}".`);
    els.catForm.reset();
  } catch (err) {
    setStatus(`Save category failed: ${err.message}`, false);
  }
});

els.bannerForm.addEventListener("submit", async (e) => {
  e.preventDefault();
  try {
    await setDoc(
      doc(db, "app_config", "banner"),
      {
        id: "banner",
        title: els.bannerTitle.value.trim().slice(0, 120),
        message: els.bannerMessage.value.trim().slice(0, 500),
        active: els.bannerActive.checked,
        timestamp: Date.now(),
        updatedAt: serverTimestamp()
      },
      { merge: true }
    );
    setStatus("Updated global Home announcement banner!");
  } catch (err) {
    setStatus(`Banner update failed: ${err.message}`, false);
  }
});

els.adminSubTabs.addEventListener("click", (e) => {
  const btn = e.target.closest(".nav-pill");
  if (!btn) return;
  els.adminSubTabs.querySelectorAll(".nav-pill").forEach((b) => b.classList.remove("active"));
  btn.classList.add("active");
  const pane = btn.dataset.pane;
  els.paneVOD.classList.toggle("hidden", pane !== "VOD");
  els.paneLIVE.classList.toggle("hidden", pane !== "LIVE");
  els.paneCATEGORIES.classList.toggle("hidden", pane !== "CATEGORIES");
  const paneStats = document.getElementById("paneSTATS");
  if (paneStats) {
    paneStats.classList.toggle("hidden", pane !== "STATS");
    if (pane === "STATS") renderAdminStats();
  }
});

const ALLOWED_ADMIN_EMAILS = new Set([
  "kingkanxa001@gmail.com",
  "admin.xtreamgo@secure.com"
]);

function isAllowedAdmin(user) {
  const email = String(user?.email || "").trim().toLowerCase();
  return Boolean(email && ALLOWED_ADMIN_EMAILS.has(email));
}

function renderAdminStats() {
  const grid = document.getElementById("adminStatsGrid");
  if (!grid) return;
  clearChildren(grid);
  const catalog = Array.isArray(state.catalog) ? state.catalog : [];
  const channels = Array.isArray(state.channels) ? state.channels : [];
  const categories = Array.isArray(state.categories) ? state.categories : [];
  const cards = [
    { label: "कुल फ़िल्में", value: catalog.filter((i) => i.type === "MOVIE").length },
    { label: "शॉर्ट ड्रामा", value: catalog.filter((i) => i.type === "SHORT_DRAMA").length },
    { label: "लाइव टीवी चैनल", value: channels.length },
    { label: "सक्रिय श्रेणियाँ", value: categories.length }
  ];
  cards.forEach((c) => {
    const card = createEl("div", "db-link-card");
    card.appendChild(createEl("span", "", c.label));
    const num = createEl("strong", "", String(c.value));
    num.style.fontSize = "26px";
    num.style.color = "var(--gold)";
    card.appendChild(num);
    grid.appendChild(card);
  });
}

const forgotBtn = document.getElementById("adminForgotBtn");
if (forgotBtn) {
  forgotBtn.onclick = async () => {
    const email = els.adminEmail.value.trim();
    if (!email) {
      setStatus("कृपया पहले एडमिन ईमेल दर्ज करें।", false);
      els.adminEmail.focus();
      return;
    }
    try {
      await sendPasswordResetEmail(auth, email);
      setStatus("पासवर्ड रीसेट लिंक आपके ईमेल पर भेज दिया गया है।");
    } catch (err) {
      setStatus(err.message || "पासवर्ड रीसेट भेजने में समस्या आई।", false);
    }
  };
}

const forbiddenSignOutBtn = document.getElementById("adminForbiddenSignOutBtn");
if (forbiddenSignOutBtn) {
  forbiddenSignOutBtn.onclick = () => signOut(auth);
}

els.adminLoginForm.addEventListener("submit", async (e) => {
  e.preventDefault();
  try {
    await signInWithEmailAndPassword(auth, els.adminEmail.value.trim(), els.adminPassword.value);
    setStatus("XtreamGO एडमिन पैनल में साइन इन हो गया।");
  } catch (err) {
    setStatus(err.message || "एडमिन साइन इन विफल रहा।", false);
  }
});

els.adminGoogleBtn.onclick = async () => {
  try {
    await signInWithPopup(auth, new GoogleAuthProvider());
    setStatus("Google से साइन इन हो गया।");
  } catch (err) {
    setStatus(err.message || "Google साइन इन विफल रहा।", false);
  }
};

els.adminAuthBtn.onclick = async () => {
  if (state.user) {
    await signOut(auth);
  } else {
    els.adminEmail.focus();
  }
};

onAuthStateChanged(auth, (user) => {
  state.user = user;
  const forbiddenPanel = document.getElementById("adminForbiddenPanel");
  if (user && isAllowedAdmin(user)) {
    els.adminLoginPanel.classList.add("hidden");
    if (forbiddenPanel) forbiddenPanel.classList.add("hidden");
    els.adminWorkspace.classList.remove("hidden");
    els.adminUserBadge.textContent = user.email || "एडमिन";
    els.adminUserBadge.classList.remove("hidden");
    els.adminAuthBtn.textContent = "साइन आउट";
    startAdminListeners();
    renderAdminStats();
  } else if (user) {
    stopListeners();
    els.adminLoginPanel.classList.add("hidden");
    els.adminWorkspace.classList.add("hidden");
    if (forbiddenPanel) forbiddenPanel.classList.remove("hidden");
    els.adminUserBadge.textContent = user.email || "उपयोगकर्ता";
    els.adminUserBadge.classList.remove("hidden");
    els.adminAuthBtn.textContent = "साइन आउट";
  } else {
    stopListeners();
    if (forbiddenPanel) forbiddenPanel.classList.add("hidden");
    els.adminLoginPanel.classList.remove("hidden");
    els.adminWorkspace.classList.add("hidden");
    els.adminUserBadge.classList.add("hidden");
    els.adminAuthBtn.textContent = "एडमिन साइन इन";
  }
});
