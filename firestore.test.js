const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_uid_001";
const BOB_UID = "bob_uid_002";
const CHARLIE_UID = "charlie_uid_003";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function pastDate(msOffset = 5000) {
  return new Date(Date.now() - msOffset);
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
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

test("Unauthenticated users cannot read or write any FriendMap collections", async () => {
  const unauth = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauth.collection("users").doc(ALICE_UID).get());
  await assertFails(unauth.collection("usernames").doc("alice_fm").get());
  await assertFails(unauth.collection("friend_codes").doc("FM-ALICE1").get());
  await assertFails(unauth.collection("live_locations").doc(ALICE_UID).get());
  await assertFails(unauth.collection("friend_requests").get());
  await assertFails(unauth.collection("groups").get());
  await assertFails(unauth.collection("meetups").get());
});

test("User profile & PII isolation: owner can create/update profile and private account; cross-user PII blocked", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = pastDate();

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      username: "alice_fm",
      displayName: "Alice",
      friendMapId: "FM-ALC101",
      bio: "Exploring NYC",
      avatarColorHex: "#3B82F6",
      online: true,
      locationSharingEnabled: true,
      lastSeenAt: now,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Private PII doc
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("private")
      .doc("account")
      .set({
        userId: ALICE_UID,
        email: "alice@example.com",
        shareWithGroupsOnly: false,
        createdAt: now,
        updatedAt: now,
      })
  );

  // Bob can read Alice's public profile (exact doc get), NOT list all users, NOT read private PII
  await assertSucceeds(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").get());
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("private")
      .doc("account")
      .get()
  );

  // Ghost field & immutable friendMapId tampering must fail
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      friendMapId: "FM-HACKED",
      updatedAt: pastDate(1000),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: pastDate(1000),
    })
  );

  // Valid partial update succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      online: false,
      bio: "Offline for now",
      updatedAt: pastDate(1000),
    })
  );
});

test("Username & FriendMap ID uniqueness registries enforce ownership", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = pastDate();

  await assertSucceeds(
    aliceDb.collection("usernames").doc("alice_fm").set({
      userId: ALICE_UID,
      friendMapId: "FM-ALC101",
      displayName: "Alice",
      createdAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("friend_codes").doc("FM-ALC101").set({
      userId: ALICE_UID,
      username: "alice_fm",
      displayName: "Alice",
      createdAt: now,
    })
  );

  // Bob cannot steal Alice's username or friendMapId
  await assertFails(
    bobDb.collection("usernames").doc("alice_fm").set({
      userId: BOB_UID,
      friendMapId: "FM-BOB202",
      displayName: "Bob",
      createdAt: now,
    })
  );
  await assertFails(
    bobDb.collection("friend_codes").doc("FM-ALC101").delete()
  );

  // Bob can look up Alice's exact username / code
  await assertSucceeds(bobDb.collection("usernames").doc("alice_fm").get());
  await assertSucceeds(bobDb.collection("friend_codes").doc("FM-ALC101").get());
  // Unfiltered listing of registries is denied
  await assertFails(bobDb.collection("usernames").get());
  await assertFails(bobDb.collection("friend_codes").get());
});

test("Voluntary live locations: visible only to allowedViewerUids when sharingActive == true", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const now = pastDate();

  await assertSucceeds(
    aliceDb.collection("live_locations").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      username: "alice_fm",
      friendMapId: "FM-ALC101",
      latitude: 40.7128,
      longitude: -74.006,
      accuracyMeters: 12.0,
      sharingActive: true,
      statusNote: "At Bryant Park",
      allowedViewerUids: [BOB_UID],
      createdAt: now,
      updatedAt: now,
    })
  );

  // Bob is allowed and can query with exact repository filter
  await assertSucceeds(
    bobDb
      .collection("live_locations")
      .where("allowedViewerUids", "array-contains", BOB_UID)
      .where("sharingActive", "==", true)
      .get()
  );

  // Charlie is NOT in allowedViewerUids
  await assertFails(charlieDb.collection("live_locations").doc(ALICE_UID).get());
  await assertFails(
    charlieDb
      .collection("live_locations")
      .where("allowedViewerUids", "array-contains", BOB_UID)
      .get()
  );

  // Alice pauses sharing -> Bob can no longer read it
  await assertSucceeds(
    aliceDb.collection("live_locations").doc(ALICE_UID).update({
      sharingActive: false,
      updatedAt: pastDate(1000),
    })
  );
  await assertFails(bobDb.collection("live_locations").doc(ALICE_UID).get());
});

test("Friend requests: sender creates PENDING, receiver accepts/declines, terminal lock prevents re-opening", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const now = pastDate();
  const reqId = `${ALICE_UID}_${BOB_UID}`;

  await assertSucceeds(
    aliceDb.collection("friend_requests").doc(reqId).set({
      senderUid: ALICE_UID,
      senderUsername: "alice_fm",
      senderDisplayName: "Alice",
      senderFriendMapId: "FM-ALC101",
      receiverUid: BOB_UID,
      receiverUsername: "bob_fm",
      receiverDisplayName: "Bob",
      receiverFriendMapId: "FM-BOB202",
      participantUids: [ALICE_UID, BOB_UID],
      status: "PENDING",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Sender cannot self-accept
  await assertFails(
    aliceDb.collection("friend_requests").doc(reqId).update({
      status: "ACCEPTED",
      updatedAt: pastDate(1000),
    })
  );

  // Outsider Charlie cannot read or accept
  await assertFails(charlieDb.collection("friend_requests").doc(reqId).get());
  await assertFails(
    charlieDb.collection("friend_requests").doc(reqId).update({
      status: "ACCEPTED",
      updatedAt: pastDate(1000),
    })
  );

  // Receiver Bob accepts
  await assertSucceeds(
    bobDb.collection("friend_requests").doc(reqId).update({
      status: "ACCEPTED",
      updatedAt: pastDate(1000),
    })
  );

  // Terminal lock: cannot revert ACCEPTED back to PENDING
  await assertFails(
    bobDb.collection("friend_requests").doc(reqId).update({
      status: "PENDING",
      updatedAt: pastDate(500),
    })
  );

  // Scoped participant query succeeds
  await assertSucceeds(
    aliceDb
      .collection("friend_requests")
      .where("participantUids", "array-contains", ALICE_UID)
      .get()
  );
});

test("Groups & Meetups: scoped membership and tiered host vs attendee updates", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const now = pastDate();

  // Group
  await assertSucceeds(
    aliceDb.collection("groups").doc("grp_nyc").set({
      name: "NYC Crew",
      description: "Weekend city hangouts",
      ownerUid: ALICE_UID,
      memberUids: [ALICE_UID, BOB_UID],
      accentHex: "#6366F1",
      locationSharingVisible: true,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    bobDb.collection("groups").where("memberUids", "array-contains", BOB_UID).get()
  );
  await assertFails(charlieDb.collection("groups").doc("grp_nyc").get());
  await assertFails(
    bobDb.collection("groups").doc("grp_nyc").update({
      name: "Hijacked",
      updatedAt: pastDate(1000),
    })
  );

  // Meetup
  await assertSucceeds(
    aliceDb.collection("meetups").doc("mt_coffee").set({
      title: "Midnight Espresso",
      placeName: "SoHo Roasters",
      notes: "Table near the window",
      hostUid: ALICE_UID,
      hostDisplayName: "Alice",
      latitude: 40.7233,
      longitude: -74.003,
      scheduledTimeText: "Tonight, 9:00 PM",
      invitedUids: [ALICE_UID, BOB_UID],
      attendingUids: [ALICE_UID],
      status: "UPCOMING",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Bob (invited) can RSVP by updating attendingUids only
  await assertSucceeds(
    bobDb.collection("meetups").doc("mt_coffee").update({
      attendingUids: [ALICE_UID, BOB_UID],
      updatedAt: pastDate(1000),
    })
  );
  // Bob cannot rename or cancel Alice's meetup
  await assertFails(
    bobDb.collection("meetups").doc("mt_coffee").update({
      status: "ENDED",
      updatedAt: pastDate(500),
    })
  );
  // Host Alice ends meetup -> terminal state locks further edits
  await assertSucceeds(
    aliceDb.collection("meetups").doc("mt_coffee").update({
      status: "ENDED",
      updatedAt: pastDate(500),
    })
  );
  await assertFails(
    bobDb.collection("meetups").doc("mt_coffee").update({
      attendingUids: [ALICE_UID],
      updatedAt: pastDate(200),
    })
  );
});
