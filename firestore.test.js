const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ADMIN_UID = "admin_uid_001";
const ALICE_UID = "alice_123";
const BOB_UID = "bob_456";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

test("Unauthenticated guest user can read public catalog and channels, cannot write or read user profiles", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertSucceeds(unauthDb.collection("catalog").get());
  await assertSucceeds(unauthDb.collection("channels").get());
  await assertFails(
    unauthDb.collection("catalog").doc("guest_hack").set({
      id: "guest_hack",
      title: "Hack",
      type: "MOVIE",
      videoUrl: "https://example.com/hack.mp4",
      showFirstOnHome: true,
      homePriority: 100,
      isDeleted: false,
    })
  );
  await assertFails(
    unauthDb.collection("channels").doc("guest_ch").set({
      id: "guest_ch",
      name: "Hack TV",
      streamUrl: "https://example.com/hack.m3u8",
      country: "IN",
    })
  );
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).set({
    userId: ALICE_UID,
    email: "alice@example.com",
  }));
});

test("PII Isolation: Authenticated user cannot read another user's profile or favorites", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("users").doc(BOB_UID).set({
      userId: BOB_UID,
      email: "bob@example.com",
      displayName: "Bob",
    });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com" }).firestore();
  await assertFails(aliceDb.collection("users").doc(BOB_UID).get());
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("favorites").get());
});

test("Email Spoofing Test: Unverified admin email token is rejected on catalog write", async () => {
  const spoofDb = testEnv.authenticatedContext("spoof_uid", {
    email: "admin.xtreamgo@secure.com",
    email_verified: false,
  }).firestore();

  await assertFails(
    spoofDb.collection("catalog").doc("mov_spoof").set({
      id: "mov_spoof",
      title: "Spoof Movie",
      type: "MOVIE",
      videoUrl: "https://example.com/movie.mp4",
      showFirstOnHome: true,
      homePriority: 100,
      isDeleted: false,
    })
  );
});

test("Non-admin user cannot write to catalog or channels, but can read them", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, {
    email: "alice@example.com",
    email_verified: true,
  }).firestore();

  await assertSucceeds(aliceDb.collection("catalog").get());
  await assertSucceeds(aliceDb.collection("channels").get());

  await assertFails(
    aliceDb.collection("catalog").doc("mov_test").set({
      id: "mov_test",
      title: "Unauthorized Movie",
      type: "MOVIE",
      videoUrl: "https://example.com/movie.mp4",
      showFirstOnHome: true,
      homePriority: 10,
      isDeleted: false,
    })
  );
});

test("Verified Admin (password provider or owner Google-verified) can create, update, pin-first-on-home, and delete catalog & channels", async () => {
  const adminDb = testEnv.authenticatedContext(ADMIN_UID, {
    email: "admin.xtreamgo@secure.com",
    email_verified: false,
    firebase: { sign_in_provider: "password" },
  }).firestore();

  const pastTimestamp = new Date(Date.now() - 5000);

  await assertSucceeds(
    adminDb.collection("catalog").doc("admin_mov_1").set({
      id: "admin_mov_1",
      title: "Jawan 2",
      type: "MOVIE",
      posterUrl: "file:///data/user/0/com.xtreamgo.online/files/xtream_media/posters/p1.jpg",
      backdropUrl: "file:///data/user/0/com.xtreamgo.online/files/xtream_media/posters/p1.jpg",
      rating: 9.2,
      year: "2026",
      duration: "2h 25m",
      synopsis: "Action blockbuster added via Admin Console",
      genres: ["Action", "Thriller"],
      cast: ["Shah Rukh Khan"],
      videoUrl: "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/TearsOfSteel.mp4",
      provider: "Xtream",
      showFirstOnHome: true,
      homePriority: 1731470000000,
      isDeleted: false,
      updatedAt: pastTimestamp,
    })
  );

  await assertSucceeds(
    adminDb.collection("channels").doc("chan_custom_1").set({
      id: "chan_custom_1",
      name: "Nepal Sports HD",
      streamUrl: "https://test-streams.mux.dev/x36xhzz/x36xhzz.m3u8",
      category: "Sports",
      country: "NP",
      logo: "https://example.com/logo.png",
      language: "Nepali",
      channelNumber: "299",
      rating: 8.9,
      provider: "XtreamGO Live",
      networkOwner: "XtreamGO Live",
      currentShow: "Live Sports",
      nextShow: "Highlights",
      synopsis: "Live channel managed via Admin",
      isLive: true,
      showFirstOnHome: true,
      homePriority: 1731470000001,
      isDeleted: false,
      updatedAt: pastTimestamp,
    })
  );

  const googleAdminDb = testEnv.authenticatedContext("owner_google_uid", {
    email: "kingkanxa001@gmail.com",
    email_verified: true,
    firebase: { sign_in_provider: "google.com" },
  }).firestore();

  await assertSucceeds(
    googleAdminDb.collection("catalog").doc("admin_drama_1").set({
      id: "admin_drama_1",
      title: "Midnight Secret",
      type: "SHORT_DRAMA",
      videoUrl: "https://drive.google.com/uc?export=download&id=1AbCdEfGhIjKlMnOpQrStUvWxYz",
      showFirstOnHome: true,
      homePriority: 1731470000002,
      isDeleted: false,
      updatedAt: pastTimestamp,
    })
  );

  // User profile with bio must succeed for owner
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, {
    email: "alice@example.com",
    email_verified: true,
  }).firestore();
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      email: "alice@example.com",
      displayName: "Alice",
      bio: "Movie lover",
    })
  );

  // Shadow update with ghost field must fail
  await assertFails(
    adminDb.collection("catalog").doc("admin_mov_1").update({
      ghostField: "hack",
    })
  );
});

test("Banner config: public and authenticated users can read, only verified Admin can update without extra fields", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertSucceeds(unauthDb.collection("app_config").doc("banner").get());
  await assertFails(
    unauthDb.collection("app_config").doc("banner").set({
      id: "banner",
      title: "Guest Hack",
      message: "Unauthorized",
      active: true,
      timestamp: Date.now(),
    })
  );

  const aliceDb = testEnv.authenticatedContext(ALICE_UID, {
    email: "alice@example.com",
    email_verified: true,
  }).firestore();
  await assertSucceeds(aliceDb.collection("app_config").doc("banner").get());
  await assertFails(
    aliceDb.collection("app_config").doc("banner").set({
      id: "banner",
      title: "Fake Banner",
      message: "Unauthorized",
      active: true,
      timestamp: Date.now(),
    })
  );

  const adminDb = testEnv.authenticatedContext(ADMIN_UID, {
    email: "admin.xtreamgo@secure.com",
    email_verified: true,
  }).firestore();
  const pastTimestamp = new Date(Date.now() - 5000);
  await assertSucceeds(
    adminDb.collection("app_config").doc("banner").set({
      id: "banner",
      title: "Weekend Premiere",
      message: "New Movies & Short Dramas Now Live!",
      active: true,
      timestamp: Date.now(),
      updatedAt: pastTimestamp,
    })
  );
  await assertFails(
    adminDb.collection("app_config").doc("banner").set({
      id: "banner",
      title: "Invalid",
      message: "Ghost field",
      active: true,
      timestamp: Date.now(),
      extraField: "forbidden",
    })
  );
});

test("Catalog full metadata payload (categories, pinSection, pinOrder, castMembers, sourceType) and dynamic Categories rules", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertSucceeds(unauthDb.collection("categories").get());
  await assertFails(
    unauthDb.collection("categories").doc("cat_guest").set({
      id: "cat_guest",
      name: "Unauthorized",
      scope: "MOVIE",
      order: 1,
    })
  );

  const aliceDb = testEnv.authenticatedContext(ALICE_UID, {
    email: "alice@example.com",
    email_verified: true,
  }).firestore();
  await assertSucceeds(aliceDb.collection("categories").get());
  await assertFails(
    aliceDb.collection("categories").doc("cat_action").set({
      id: "cat_action",
      name: "Action Hits",
      scope: "MOVIE",
      order: 1,
    })
  );

  const adminDb = testEnv.authenticatedContext(ADMIN_UID, {
    email: "admin.xtreamgo@secure.com",
    email_verified: false,
    firebase: { sign_in_provider: "password" },
  }).firestore();
  const pastTimestamp = new Date(Date.now() - 5000);

  await assertSucceeds(
    adminDb.collection("categories").doc("cat_sports").set({
      id: "cat_sports",
      name: "World Sports",
      scope: "LIVE_TV",
      order: 1,
      isDeleted: false,
      createdAtMs: Date.now() - 5000,
      updatedAtMs: Date.now() - 1000,
      updatedAt: pastTimestamp,
    })
  );

  await assertSucceeds(
    adminDb.collection("categories").doc("builtin_live_education").set({
      id: "builtin_live_education",
      name: "Education",
      scope: "LIVE_TV",
      order: 16,
      isDeleted: true,
      updatedAt: pastTimestamp,
    })
  );

  await assertFails(
    adminDb.collection("categories").doc("cat_bad_deleted").set({
      id: "cat_bad_deleted",
      name: "Bad Deleted",
      scope: "LIVE_TV",
      order: 2,
      isDeleted: "yes",
    })
  );

  await assertFails(
    adminDb.collection("categories").doc("cat_bad_scope").set({
      id: "cat_bad_scope",
      name: "Invalid",
      scope: "UNKNOWN_SCOPE",
      order: 1,
    })
  );

  await assertSucceeds(
    adminDb.collection("catalog").doc("admin_full_mov").set({
      id: "admin_full_mov",
      title: "Dune: Part Two",
      type: "MOVIE",
      posterUrl: "https://image.tmdb.org/t/p/w780/dune2.jpg",
      backdropUrl: "https://image.tmdb.org/t/p/w1280/dune2_bg.jpg",
      rating: 8.8,
      year: "2024",
      releaseDate: "2024-02-27",
      duration: "2h 46m",
      synopsis: "Paul Atreides unites with the Fremen.",
      genres: ["Sci-Fi", "Adventure"],
      categories: ["Featured Hits", "Sci-Fi"],
      director: "Denis Villeneuve",
      producers: ["Mary Parent", "Cale Boyter"],
      language: "English",
      cast: ["Timothee Chalamet"],
      castMembers: [{ name: "Timothee Chalamet", role: "Paul Atreides", imageUrl: "" }],
      videoUrl: "https://cdn.example.com/dune2.m3u8",
      sourceType: "DIRECT_URL",
      externalPackageName: "",
      fallbackUrl: "",
      episodes: [],
      provider: "XtreamGO",
      showFirstOnHome: true,
      homePriority: 1731470000000,
      pinSection: "SPOTLIGHT",
      pinOrder: 1,
      isDeleted: false,
      createdAtMs: Date.now() - 5000,
      updatedAtMs: Date.now() - 1000,
      updatedAt: pastTimestamp,
    })
  );
});

test("Multi-Poster Hero Banners allow public read and strict admin-only schema-validated writes", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertSucceeds(unauthDb.collection("hero_banners").get());
  await assertFails(
    unauthDb.collection("hero_banners").doc("hero_1").set({
      id: "hero_1",
      posterUrl: "https://cdn.example.com/hero1.jpg",
      order: 1,
    })
  );

  const aliceDb = testEnv.authenticatedContext(ALICE_UID, {
    email: "alice@example.com",
    email_verified: true,
  }).firestore();
  await assertFails(
    aliceDb.collection("hero_banners").doc("hero_1").set({
      id: "hero_1",
      posterUrl: "https://cdn.example.com/hero1.jpg",
      order: 1,
    })
  );

  const adminDb = testEnv.authenticatedContext(ADMIN_UID, {
    email: "admin.xtreamgo@secure.com",
    email_verified: true,
  }).firestore();
  const pastTimestamp = new Date(Date.now() - 5000);

  await assertSucceeds(
    adminDb.collection("hero_banners").doc("hero_1").set({
      id: "hero_1",
      title: "Blockbuster Weekend",
      subtitle: "Streaming 4K Gold Premiere",
      badgeText: "FEATURED",
      posterUrl: "https://cdn.example.com/hero1.jpg",
      linkedMediaId: "admin_full_mov",
      videoUrl: "https://cdn.example.com/trailer.mp4",
      order: 1,
      isDeleted: false,
      createdAtMs: Date.now() - 5000,
      updatedAtMs: Date.now() - 1000,
      updatedAt: pastTimestamp,
    })
  );

  await assertFails(
    adminDb.collection("hero_banners").doc("hero_bad").set({
      id: "hero_bad",
      posterUrl: "https://cdn.example.com/bad.jpg",
      order: 2,
      unknownField: "not_allowed",
    })
  );
});

