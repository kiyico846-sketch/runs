const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_uid";
const BOB_UID = "bob_uid";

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

test("Unauthenticated context is denied all reads and writes", async () => {
  const unauth = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauth.collection("users").doc(ALICE_UID).get());
  await assertFails(unauth.collection("users").doc(ALICE_UID).collection("goals").get());
  await assertFails(
    unauth.collection("users").doc(ALICE_UID).collection("restrictions").doc("r1").set({
      userId: ALICE_UID,
      kind: "domain",
      target: "example.com",
      category: "personalizado",
      source: "usuario",
      enabled: true,
      dailyLimitMinutes: 0,
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Owner can create and update profile, goals, habits, schedules and cross-user access fails", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const past = new Date(Date.now() - 5000);

  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Livio",
      mascotName: "Winner",
      dailyFocusGoalMinutes: 60,
      mcpBridgeId: "runs-bridge-1234",
      mcpAgentLink: "runs://mcp/runs-bridge-1234",
      sleepStartHour: 23,
      sleepEndHour: 7,
      sleepModeEnabled: true,
      strictProtectionLocked: true,
      createdAt: past,
      updatedAt: past,
    })
  );

  // Future timestamp tampered rejected
  await assertFails(
    alice.collection("users").doc(ALICE_UID).update({
      dailyFocusGoalMinutes: 90,
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).collection("goals").doc("g1").set({
      userId: ALICE_UID,
      title: "Ler 20 paginas",
      description: "Antes de dormir",
      frequency: "diaria",
      completed: false,
      createdAt: past,
      updatedAt: past,
    })
  );

  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).collection("goals").doc("g1").update({
      completed: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Bob cannot read or mutate Alice data
  await assertFails(bob.collection("users").doc(ALICE_UID).get());
  await assertFails(bob.collection("users").doc(ALICE_UID).collection("goals").get());
  await assertFails(
    bob.collection("users").doc(ALICE_UID).collection("goals").doc("g1").update({
      completed: false,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Restrictions collection is strictly append-only and cannot be deleted or retargeted", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const past = new Date(Date.now() - 5000);
  const resRef = alice.collection("users").doc(ALICE_UID).collection("restrictions").doc("domain_example_com");

  await assertSucceeds(
    resRef.set({
      userId: ALICE_UID,
      kind: "domain",
      target: "example.com",
      category: "personalizado",
      source: "usuario",
      enabled: true,
      dailyLimitMinutes: 0,
      createdAt: past,
      updatedAt: past,
    })
  );

  // Cannot delete restriction item
  await assertFails(resRef.delete());

  // Cannot mutate target or kind
  await assertFails(
    resRef.update({
      target: "other.com",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Can toggle enabled state with valid timestamp
  await assertSucceeds(
    resRef.update({
      enabled: false,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("24/7 MCP messages and coach commands enforce schema and disallow deletion", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const past = new Date(Date.now() - 3000);

  const msgRef = alice.collection("users").doc(ALICE_UID).collection("mcp_messages").doc("m1");
  await assertSucceeds(
    msgRef.set({
      userId: ALICE_UID,
      sender: "coach",
      content: "Foco ativo em 25m.",
      sourceAgent: "Claude MCP",
      createdAt: past,
      updatedAt: past,
    })
  );
  await assertFails(msgRef.update({ content: "tampered", updatedAt: new Date(Date.now() - 1000) }));
  await assertFails(msgRef.delete());

  const cmdRef = alice.collection("users").doc(ALICE_UID).collection("coach_commands").doc("c1");
  await assertSucceeds(
    cmdRef.set({
      userId: ALICE_UID,
      actionType: "START_FOCUS",
      actionTitle: "Iniciar foco 25m",
      payloadJson: "{\"minutes\":25}",
      status: "PENDENTE",
      createdAt: past,
      updatedAt: past,
    })
  );
  await assertSucceeds(
    cmdRef.update({
      status: "EXECUTADO",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(cmdRef.delete());
});

test("Focus sessions are owner-scoped and immutable while habit check-ins enforce owner isolation", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const past = new Date(Date.now() - 4000);

  const fsRef = alice.collection("users").doc(ALICE_UID).collection("focus_sessions").doc("fs_1");
  await assertSucceeds(
    fsRef.set({
      userId: ALICE_UID,
      label: "Foco profundo",
      durationMinutes: 25,
      completedAtEpochMs: Date.now() - 2000,
      dayEpoch: 20450,
      source: "app",
      createdAt: past,
      updatedAt: past,
    })
  );

  // Immutable focus history cannot be modified or deleted, and Bob cannot read
  await assertFails(fsRef.update({ durationMinutes: 90, updatedAt: new Date(Date.now() - 1000) }));
  await assertFails(fsRef.delete());
  await assertFails(bob.collection("users").doc(ALICE_UID).collection("focus_sessions").get());

  // Invalid focus duration rejected
  await assertFails(
    alice.collection("users").doc(ALICE_UID).collection("focus_sessions").doc("fs_bad").set({
      userId: ALICE_UID,
      label: "Inválido",
      durationMinutes: 999,
      completedAtEpochMs: Date.now() - 1000,
      dayEpoch: 20450,
      source: "app",
      createdAt: past,
      updatedAt: past,
    })
  );

  // Habit check-in scoped to Alice
  const hcRef = alice.collection("users").doc(ALICE_UID).collection("habit_checkins").doc("hc_1");
  await assertSucceeds(
    hcRef.set({
      userId: ALICE_UID,
      habitTitle: "Meditar",
      epochDay: 20450,
      streakAtCheckin: 4,
      createdAt: past,
      updatedAt: past,
    })
  );
  await assertFails(bob.collection("users").doc(ALICE_UID).collection("habit_checkins").get());
  await assertFails(
    bob.collection("users").doc(ALICE_UID).collection("habit_checkins").doc("hc_1").set({
      userId: ALICE_UID,
      habitTitle: "Invasao",
      epochDay: 20450,
      streakAtCheckin: 1,
      createdAt: past,
      updatedAt: past,
    })
  );
});

test("Extended account preferences and terms acceptance succeed while addiction diagnosis fields are rejected", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const past = new Date(Date.now() - 4000);
  const profileRef = alice.collection("users").doc(ALICE_UID);

  await assertSucceeds(
    profileRef.set({
      userId: ALICE_UID,
      accountEmail: "alice@example.com",
      displayName: "Alice",
      mascotName: "Winners",
      dailyFocusGoalMinutes: 75,
      mcpBridgeId: "runs-bridge-abcd",
      mcpAgentLink: "runs://mcp/runs-bridge-abcd",
      sleepStartHour: 23,
      sleepEndHour: 7,
      sleepModeEnabled: true,
      strictProtectionLocked: true,
      themeMode: "DARK",
      protectionPreset: "EQUILIBRADO",
      mascotEmotion: "FELIZ",
      mascotVisualStyle: "AURA_GLASS",
      showArmsAndLegs: true,
      selectedFocusTags: ["foco", "sono"],
      visualScanIntervalSeconds: 10,
      pinterestLinkBlockEnabled: true,
      settingsSelfProtectEnabled: true,
      proactiveMascotEnabled: true,
      overlayAutoHideEnabled: true,
      overlayAutoHideSeconds: 8,
      notificationsEnabled: true,
      autoStartOnBoot: true,
      restoreOverlayOnBoot: true,
      bootNotifyEnabled: true,
      termsAcceptedVersion: "2.0.1",
      termsAcceptedAt: past,
      createdAt: past,
      updatedAt: past,
    })
  );

  // Addiction diagnosis fields MUST be rejected from cloud storage
  await assertFails(
    profileRef.update({
      diagnosisScore: 80,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    profileRef.update({
      diagnosisLevel: "ALTO",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  // Invalid visual scan interval or theme enum rejected
  await assertFails(
    profileRef.update({
      visualScanIntervalSeconds: 2,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    profileRef.update({
      themeMode: "NEON",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});
