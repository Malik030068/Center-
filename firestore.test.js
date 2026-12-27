const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ADMIN_EMAIL = "technicalofficial001@gmail.com";
const ADMIN_UID = "admin_001";
const ALICE_UID = "alice_123";
const BOB_UID = "bob_456";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function past(ms = 5000) {
  return new Date(Date.now() - ms);
}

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
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  if (testEnv) await testEnv.clearFirestore();
});

function adminCtx() {
  return testEnv
    .authenticatedContext(ADMIN_UID, {
      email: ADMIN_EMAIL,
      email_verified: true,
    })
    .firestore();
}

test("Unauthenticated user cannot read or write any protected collection", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  await assertFails(db.collection("users").doc(ALICE_UID).get());
  await assertFails(
    db
      .collection("groupMessages")
      .where("groupId", "==", "center_support_main")
      .get()
  );
  await assertFails(
    db.collection("broadcasts").where("channelId", "==", "center_broadcast").get()
  );
  await assertFails(
    db.collection("blogPosts").where("channelId", "==", "center_blog").get()
  );
  await assertFails(
    db
      .collection("notifications")
      .where("targetUserId", "==", "ALL")
      .get()
  );
});

test("Email spoofing with email_verified=false is denied admin rights", async () => {
  const spoofDb = testEnv
    .authenticatedContext("attacker_1", {
      email: ADMIN_EMAIL,
      email_verified: false,
    })
    .firestore();
  const ts = past();
  await assertFails(
    spoofDb.collection("broadcasts").doc("bc_1").set({
      channelId: "center_broadcast",
      authorId: "attacker_1",
      authorName: "Spoof",
      title: "Fake Alert",
      body: "Hacked",
      category: "alert",
      messageType: "text",
      pinned: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Verified second admin email succeeds; unverified fails
  const unverifiedMalik = testEnv
    .authenticatedContext("attacker_2", {
      email: "malikasadmod@gmail.com",
      email_verified: false,
    })
    .firestore();
  await assertFails(
    unverifiedMalik.collection("broadcasts").doc("bc_2").set({
      channelId: "center_broadcast",
      authorId: "attacker_2",
      authorName: "Spoof",
      title: "Fake",
      body: "Hacked",
      category: "alert",
      messageType: "text",
      pinned: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  const verifiedMalik = testEnv
    .authenticatedContext("malik_uid", {
      email: "malikasadmod@gmail.com",
      email_verified: true,
    })
    .firestore();
  await assertSucceeds(
    verifiedMalik.collection("broadcasts").doc("bc_2").set({
      channelId: "center_broadcast",
      authorId: "malik_uid",
      authorName: "Admin",
      title: "Official Update",
      body: "Verified admin broadcast",
      category: "announcement",
      messageType: "text",
      pinned: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );
});

test("User profile enforces ownership, PII isolation, and admin-controlled passwordChangeAllowed", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const adminDb = adminCtx();
  const ts = past();

  // Alice creates her own profile as member with registration fields
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice Khan",
      username: "alice_khan",
      accountType: "center_support",
      email: "alice@example.com",
      role: "member",
      joinedGroup: true,
      accountStatus: "active",
      passwordChangeAllowed: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Admin can store hashed console credentials in /admins/{uid}
  await assertSucceeds(
    adminDb.collection("admins").doc(ADMIN_UID).set({
      adminUid: ADMIN_UID,
      displayName: "Chief Admin",
      title: "Chief Administrator",
      adminUsername: "center_admin",
      adminPasscodeHash: "e3b0c44298fc1c149afbf4c8996fb924",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Alice cannot self-escalate to admin
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      role: "admin",
      updatedAt: past(1000),
    })
  );

  // Bob cannot read Alice's PII profile
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());

  // Alice can update passcodeHash while passwordChangeAllowed is true
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      passcodeHash: "a1b2c3d4e5f6",
      updatedAt: past(1000),
    })
  );

  // Admin disables password change for Alice
  await assertSucceeds(
    adminDb.collection("users").doc(ALICE_UID).update({
      passwordChangeAllowed: false,
      updatedAt: past(500),
    })
  );

  // Now Alice CANNOT update passcodeHash
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      passcodeHash: "new_hash_blocked",
      updatedAt: past(200),
    })
  );

  // Alice cannot re-enable her own passwordChangeAllowed
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      passwordChangeAllowed: true,
      updatedAt: past(200),
    })
  );

  // Extra ghost field or @DocumentId `id` rejected
  await assertFails(
    bobDb.collection("users").doc(BOB_UID).set({
      id: BOB_UID,
      userId: BOB_UID,
      displayName: "Bob",
      role: "member",
      joinedGroup: true,
      accountStatus: "active",
      passwordChangeAllowed: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );
});

test("Group messages support filtered list and member/admin separation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const adminDb = adminCtx();
  const ts = past();

  await assertSucceeds(
    aliceDb.collection("groupMessages").doc("msg_1").set({
      groupId: "center_support_main",
      senderId: ALICE_UID,
      senderName: "Alice",
      senderRole: "member",
      messageType: "text",
      text: "Assalam o Alaikum, I need support!",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Member cannot forge admin senderRole
  await assertFails(
    aliceDb.collection("groupMessages").doc("msg_fake").set({
      groupId: "center_support_main",
      senderId: ALICE_UID,
      senderName: "Alice",
      senderRole: "admin",
      messageType: "text",
      text: "Fake admin",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Voice message with valid metadata succeeds
  await assertSucceeds(
    aliceDb.collection("groupMessages").doc("msg_voice").set({
      groupId: "center_support_main",
      senderId: ALICE_UID,
      senderName: "Alice",
      senderRole: "member",
      messageType: "voice",
      text: "Voice message (0:08)",
      attachmentMime: "audio/mp4",
      voiceDurationSec: 8,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Filtered query succeeds; unfiltered query fails
  await assertSucceeds(
    bobDb
      .collection("groupMessages")
      .where("groupId", "==", "center_support_main")
      .get()
  );
  await assertFails(bobDb.collection("groupMessages").get());

  // Bob cannot delete Alice's message; admin can
  await assertFails(bobDb.collection("groupMessages").doc("msg_1").delete());
  await assertSucceeds(adminDb.collection("groupMessages").doc("msg_1").delete());
});

test("Broadcasts, replies, blogs, notifications, services, and 7 support admins", async () => {
  const adminDb = adminCtx();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const ts = past();

  // Admin creates support admin slot 1
  await assertSucceeds(
    adminDb.collection("supportAdmins").doc("slot_1").set({
      groupId: "center_support_main",
      slotNumber: 1,
      name: "Lead Admin",
      title: "Chief Coordinator",
      department: "Operations",
      onlineStatus: "online",
      bio: "Main center support lead",
      updatedBy: ADMIN_UID,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Member cannot create broadcast
  await assertFails(
    aliceDb.collection("broadcasts").doc("bc_1").set({
      channelId: "center_broadcast",
      authorId: ALICE_UID,
      authorName: "Alice",
      title: "Unauthorized",
      body: "Nope",
      category: "announcement",
      messageType: "text",
      pinned: false,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Admin creates broadcast
  await assertSucceeds(
    adminDb.collection("broadcasts").doc("bc_1").set({
      channelId: "center_broadcast",
      authorId: ADMIN_UID,
      authorName: "Center Admin",
      title: "New Service Launched",
      body: "24/7 document verification support is now live.",
      category: "new_service",
      messageType: "text",
      pinned: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Member posts media reply inside broadcast
  await assertSucceeds(
    aliceDb.collection("broadcastReplies").doc("rep_1").set({
      broadcastId: "bc_1",
      channelId: "center_broadcast",
      senderId: ALICE_UID,
      senderName: "Alice",
      senderRole: "member",
      messageType: "document",
      text: "Uploaded my request form",
      attachmentName: "form.pdf",
      attachmentMime: "application/pdf",
      attachmentSizeBytes: 24500,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Admin creates published blog post
  await assertSucceeds(
    adminDb.collection("blogPosts").doc("post_1").set({
      channelId: "center_blog",
      authorId: ADMIN_UID,
      authorName: "Center Admin",
      title: "Welcome to Center Support Chat",
      summary: "How to reach all 7 support admins quickly.",
      content: "Full guide content goes here.",
      category: "Support Guide",
      coverKey: "welcome",
      published: true,
      featured: true,
      readMinutes: 3,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Member queries published blog posts
  await assertSucceeds(
    aliceDb
      .collection("blogPosts")
      .where("channelId", "==", "center_blog")
      .where("published", "==", true)
      .get()
  );

  // Admin creates notification for ALL & Alice reads it
  await assertSucceeds(
    adminDb.collection("notifications").doc("n_1").set({
      channelId: "center_notifications",
      targetUserId: "ALL",
      title: "New Service Added",
      body: "Fast Track Support is live!",
      notificationType: "new_service",
      createdBy: ADMIN_UID,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    aliceDb
      .collection("notifications")
      .where("targetUserId", "in", ["ALL", ALICE_UID])
      .get()
  );

  // Admin creates global settings; member can read global but cannot modify
  await assertSucceeds(
    adminDb.collection("appSettings").doc("global").set({
      appTitle: "Center Support Chat",
      adminAppTitle: "Admin Management",
      groupName: "Center Support Official Group",
      groupDescription: "Official 7-admin support & broadcast hub.",
      allowUserPasswordChange: true,
      allowUserBroadcastMedia: true,
      allowUserGroupChat: true,
      activeServiceNotice: "All 7 admins online",
      updatedBy: ADMIN_UID,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(aliceDb.collection("appSettings").doc("global").get());
  await assertFails(
    aliceDb.collection("appSettings").doc("global").update({
      allowUserPasswordChange: false,
      updatedAt: past(500),
    })
  );

  // Admin adds service item
  await assertSucceeds(
    adminDb.collection("serviceItems").doc("srv_1").set({
      channelId: "center_services",
      name: "Priority Verification",
      description: "Fast verification for verified members.",
      category: "Support",
      status: "active",
      createdBy: ADMIN_UID,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    aliceDb
      .collection("serviceItems")
      .where("channelId", "==", "center_services")
      .get()
  );
});

test("Tampered future timestamp is rejected", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const futureTs = new Date(Date.now() + 60000);
  await assertFails(
    aliceDb.collection("groupMessages").doc("msg_future").set({
      groupId: "center_support_main",
      senderId: ALICE_UID,
      senderName: "Alice",
      senderRole: "member",
      messageType: "text",
      text: "From the future",
      createdAt: futureTs,
      updatedAt: futureTs,
    })
  );
});
