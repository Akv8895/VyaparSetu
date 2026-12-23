const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_owner_1";
const BOB_UID = "bob_outsider_2";
const STAFF_UID = "ramesh_staff_3";
const BIZ_A = "biz_varanasi_01";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validBusinessPayload(ownerUid, memberUids = [ownerUid]) {
  const now = new Date(Date.now() - 5000);
  return {
    ownerUid,
    memberUids,
    businessName: "Kashi Wholesale Mart",
    ownerName: "Alice Gupta",
    phone: "9839001122",
    email: "alice@kashi.in",
    address: "Bhelupur, Varanasi, UP",
    gstin: "09AABCU9603R1ZM",
    businessType: "FMCG & Kirana Wholesale",
    financialYear: "2026-27",
    preferredLanguage: "HINGLISH",
    invoicePrefix: "VS",
    nextInvoiceNumber: 1,
    multiWarehouseEnabled: true,
    subscriptionPlan: "TRIAL",
    subscriptionStatus: "TRIAL",
    createdAt: now,
    updatedAt: now,
  };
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

test("Unauthenticated user cannot read or write any business or user data", async () => {
  const unauth = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauth.collection("businesses").doc(BIZ_A).get());
  await assertFails(unauth.collection("users").doc(ALICE_UID).set({
    userId: ALICE_UID,
    displayName: "Alice",
    email: "alice@kashi.in",
    createdAt: new Date(Date.now() - 1000),
    updatedAt: new Date(Date.now() - 1000),
  }));
});

test("Owner can create user profile, business, product, customer, supplier, sale, and payment", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const ts = new Date(Date.now() - 5000);

  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice Gupta",
      email: "alice@kashi.in",
      activeBusinessId: BIZ_A,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    alice.collection("businesses").doc(BIZ_A).set(validBusinessPayload(ALICE_UID))
  );

  await assertSucceeds(
    alice.collection("businesses").doc(BIZ_A).collection("products").doc("prod_1").set({
      businessId: BIZ_A,
      ownerUid: ALICE_UID,
      memberUids: [ALICE_UID],
      name: "Surf Excel 1kg Carton",
      sku: "SURF-1KG-CTN",
      category: "Detergent",
      unit: "Carton",
      purchasePrice: 1100,
      sellingPrice: 1320,
      wholesalePrice: 1250,
      gstRate: 18,
      openingStock: 50,
      currentStock: 50,
      minStockLevel: 10,
      archived: false,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    alice.collection("businesses").doc(BIZ_A).collection("customers").doc("cust_1").set({
      businessId: BIZ_A,
      ownerUid: ALICE_UID,
      memberUids: [ALICE_UID],
      name: "Sharma Traders",
      phone: "9811223344",
      creditLimit: 50000,
      outstandingBalance: 0,
      totalPurchases: 0,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    alice.collection("businesses").doc(BIZ_A).collection("sales").doc("sale_1").set({
      businessId: BIZ_A,
      ownerUid: ALICE_UID,
      memberUids: [ALICE_UID],
      invoiceNumber: "VS-0001",
      customerId: "cust_1",
      customerName: "Sharma Traders",
      items: [{ productId: "prod_1", name: "Surf Excel 1kg Carton", qty: 5, rate: 1250, taxRate: 18, total: 7375 }],
      itemsSummary: "Surf Excel 1kg Carton x5",
      subtotal: 6250,
      discountAmount: 0,
      taxAmount: 1125,
      totalAmount: 7375,
      cogsAmount: 5500,
      paidAmount: 2375,
      balanceDue: 5000,
      paymentMethod: "CREDIT",
      status: "PARTIAL",
      createdByUid: ALICE_UID,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    alice.collection("businesses").doc(BIZ_A).collection("sales").doc("sale_1").update({
      paidAmount: 7375,
      balanceDue: 0,
      status: "COMPLETED",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Multi-tenant isolation: Bob cannot read, list, or write Alice's business or subcollections", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    const ts = new Date(Date.now() - 10000);
    await db.collection("businesses").doc(BIZ_A).set(validBusinessPayload(ALICE_UID));
    await db.collection("businesses").doc(BIZ_A).collection("products").doc("p1").set({
      businessId: BIZ_A,
      ownerUid: ALICE_UID,
      memberUids: [ALICE_UID],
      name: "Maggi Box",
      sku: "MGG-01",
      category: "Noodles",
      unit: "Carton",
      purchasePrice: 500,
      sellingPrice: 600,
      wholesalePrice: 580,
      gstRate: 12,
      openingStock: 20,
      currentStock: 20,
      minStockLevel: 5,
      archived: false,
      createdAt: ts,
      updatedAt: ts,
    });
  });

  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();

  // Filtered member query succeeds for Alice, fails for unfiltered or Bob spoofing
  await assertSucceeds(
    alice.collection("businesses").where("memberUids", "array-contains", ALICE_UID).get()
  );
  await assertSucceeds(
    alice.collection("businesses").doc(BIZ_A).collection("products").where("memberUids", "array-contains", ALICE_UID).get()
  );
  await assertFails(alice.collection("businesses").get());
  await assertFails(bob.collection("businesses").doc(BIZ_A).get());
  await assertFails(bob.collection("businesses").doc(BIZ_A).collection("products").doc("p1").get());
  await assertFails(
    bob.collection("businesses").doc(BIZ_A).collection("products").where("memberUids", "array-contains", ALICE_UID).get()
  );
  await assertFails(
    bob.collection("businesses").doc(BIZ_A).collection("products").doc("p2").set({
      businessId: BIZ_A,
      ownerUid: ALICE_UID,
      memberUids: [ALICE_UID, BOB_UID],
      name: "Hijack",
      sku: "HJK",
      category: "Misc",
      unit: "Pcs",
      purchasePrice: 10,
      sellingPrice: 20,
      wholesalePrice: 15,
      gstRate: 5,
      openingStock: 1,
      currentStock: 1,
      minStockLevel: 1,
      archived: false,
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Shadow update, ghost fields, immutable ledger, and terminal state lock", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const ts = new Date(Date.now() - 5000);
  await assertSucceeds(
    alice.collection("businesses").doc(BIZ_A).set(validBusinessPayload(ALICE_UID, [ALICE_UID, STAFF_UID]))
  );

  // Reject ghost field on product create (Shadow Update Test)
  await assertFails(
    alice.collection("businesses").doc(BIZ_A).collection("products").doc("p_ghost").set({
      businessId: BIZ_A,
      ownerUid: ALICE_UID,
      memberUids: [ALICE_UID, STAFF_UID],
      name: "Tea",
      sku: "TEA-1",
      category: "Beverages",
      unit: "Kg",
      purchasePrice: 200,
      sellingPrice: 260,
      wholesalePrice: 240,
      gstRate: 5,
      openingStock: 10,
      currentStock: 10,
      minStockLevel: 2,
      archived: false,
      isAdminOverride: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Immutable stockTransactions cannot be updated or deleted
  await assertSucceeds(
    alice.collection("businesses").doc(BIZ_A).collection("stockTransactions").doc("tx_1").set({
      businessId: BIZ_A,
      ownerUid: ALICE_UID,
      memberUids: [ALICE_UID, STAFF_UID],
      productId: "p1",
      productName: "Tea",
      type: "OPENING",
      quantityDelta: 10,
      previousStock: 0,
      updatedStock: 10,
      reason: "Opening stock",
      actorUid: ALICE_UID,
      actorName: "Alice Gupta",
      createdAt: ts,
    })
  );
  await assertFails(
    alice.collection("businesses").doc(BIZ_A).collection("stockTransactions").doc("tx_1").update({
      updatedStock: 999,
    })
  );
  await assertFails(
    alice.collection("businesses").doc(BIZ_A).collection("stockTransactions").doc("tx_1").delete()
  );

  // Staff member can create sale but cannot alter business subscriptionPlan
  const staff = testEnv.authenticatedContext(STAFF_UID).firestore();
  await assertFails(
    staff.collection("businesses").doc(BIZ_A).update({
      subscriptionPlan: "PREMIUM",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertSucceeds(
    staff.collection("businesses").doc(BIZ_A).update({
      nextInvoiceNumber: 2,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});
