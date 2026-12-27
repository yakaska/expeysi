const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const {
  doc,
  setDoc,
  getDoc,
  serverTimestamp,
  writeBatch,
  collection,
  getDocs,
  query,
  orderBy,
  documentId,
  startAt,
  limit,
  deleteDoc,
  runTransaction,
  updateDoc,
} = require("firebase/firestore");
const { randomUUID } = require("node:crypto");
const assert = require("node:assert/strict");
async function main() {
  const env = await initializeTestEnvironment({ projectId: "demo-expeysi" });
  try {
    const db = (u) => env.authenticatedContext(u).firestore();
    const a = db("a"),
      b = db("b"),
      x = db("x");
    const family = "families/f",
      book = family + "/ledgers/l",
      account = book + "/accounts/c";
    const write = (d, p, data) => setDoc(doc(d, p), data);
    const value = (updatedAt, updatedBy = "a", extra = {}) => ({
      schemaVersion: 1,
      updatedBy,
      updatedAt,
      createdBy: "a",
      createdAt: 1,
      mutationId: randomUUID(),
      deleted: false,
      archived: false,
      syncedAt: serverTimestamp(),
      ...extra,
    });
    const invite = randomUUID();
    await write(a, family, {
      schemaVersion: 2,
      creator: "a",
      name: "f",
      invite,
    });
    await write(a, family + "/members/a", {});
    await assertFails(write(x, family + "/members/x", {}));
    await assertFails(getDoc(doc(x, family)));
    await write(b, family + "/members/b", { invite });
    await assertFails(write(b, "config/app", { minVersionCode: 1 }));
    const batch = writeBatch(a);
    batch.set(doc(a, book), value(1));
    batch.set(doc(a, account), value(1));
    await assertSucceeds(batch.commit());
    await assertFails(getDoc(doc(x, account)));
    await assertFails(write(x, account, value(10, "x")));
    await assertFails(write(a, family + "/accounts/c", value(1)));
    await assertSucceeds(getDocs(collection(b, book + "/accounts")));
    await write(b, account, value(2, "b"));
    await assertFails(write(a, account, value(2)));
    await assertFails(write(a, account, value(1)));
    const group = writeBatch(a);
    group.set(doc(a, account), value(1));
    group.set(doc(a, book + "/categories/new"), value(3));
    await assertFails(group.commit());
    assert.equal(
      (await getDoc(doc(b, book + "/categories/new"))).exists(),
      false,
    );
    for (const [i, key] of ["archived", "deleted"].entries()) {
      await write(b, book, value(3 + i * 2, "b", { [key]: true }));
      await assertFails(write(a, account, value(4 + i * 2)));
      await write(a, book, value(4 + i * 2));
    }
    await write(a, account, value(9));
    const marker = book + "/control/bulk";
    await assertFails(getDoc(doc(x, marker)));
    const groupId = randomUUID();
    async function part(n) {
      const current = await getDoc(doc(a, marker));
      if (current.exists() && current.data().next > n) return false;
      const partBatch = writeBatch(a);
      partBatch.set(doc(a, marker), {
        group: groupId,
        next: n + 1,
        done: n === 1,
      });
      partBatch.set(
        doc(a, book + "/accounts/part" + n),
        value(10 + n, "a", { changeGroupId: groupId }),
      );
      await partBatch.commit();
      return true;
    }
    assert.equal(await part(0), true);
    assert.equal((await getDoc(doc(b, marker))).data().done, false);
    assert.equal(await part(0), false);
    assert.equal(await part(1), true);
    assert.equal((await getDoc(doc(b, marker))).data().done, true);
    await assertFails(write(a, account, value(20, "b")));
    await assertFails(write(a, account, value(20, "a", { schemaVersion: 2 })));
    await assertFails(
      write(
        a,
        book + "/events/invalid",
        value(20, "a", { type: "UNKNOWN", note: "", date: 1 }),
      ),
    );
    await assertFails(
      write(
        a,
        book + "/events/long",
        value(20, "a", { type: "INCOME", note: "a".repeat(501), date: 1 }),
      ),
    );
    await assertFails(write(a, account, value(20, "a", { syncedAt: 0 })));
    console.log("S08-S10 S14 OK");
    const path = book + "/events";
    const seed = async (start, count) => {
      for (let n = start; n < start + count; n += 200) {
        const batch = writeBatch(a);
        for (let i = n; i < Math.min(start + count, n + 200); i++) {
          batch.set(
            doc(a, path + "/" + i),
            value(i + start, "a", { type: "EXPENSE", note: "", date: 1 }),
          );
        }
        await batch.commit();
      }
    };
    await seed(0, 10000);
    let cursor;
    async function measure(label) {
      const start = Date.now();
      let after,
        count = 0,
        pages = 0,
        last;
      do {
        const args = [orderBy("syncedAt"), orderBy(documentId()), limit(200)];
        if (after) args.push(require("firebase/firestore").startAfter(after));
        else if (cursor) args.push(startAt(cursor));
        const snap = await getDocs(query(collection(b, path), ...args));
        pages++;
        count += snap.size;
        after = snap.docs.at(-1);
        if (after) last = after.get("syncedAt");
        if (snap.size < 200) break;
      } while (after);
      cursor = last || cursor;
      console.log(label, count, pages, Date.now() - start);
      return count;
    }
    assert.equal(await measure("cold"), 10000);
    assert.equal(await measure("repeat"), 200);
    const oldStart = Date.now();
    const old = await getDocs(collection(b, path));
    assert.equal(old.size, 10000);
    console.log("unbounded", old.size, Date.now() - oldStart);
    const edits = writeBatch(a);
    for (let i = 0; i < 5; i++)
      edits.set(
        doc(a, path + "/" + i),
        value(20000, "a", { type: "EXPENSE", note: "edit", date: 1 }),
      );
    await edits.commit();
    assert.equal(await measure("five"), 205);
    assert.equal(await measure("return"), 5);
    console.log("S11 OK");

    // Этап 5: создание семьи и первого участника одним batch, секрет приглашения,
    // одинаковые права участников, архив/корзина и запрет доступа постороннему.
    const c = db("c"),
      d = db("d"),
      e = db("e");
    const family5 = "families/stage5family";
    const invite5 = randomUUID();
    const book5 = family5 + "/ledgers/book5";
    const account5 = book5 + "/accounts/a5";
    const valueFor = (updatedAt, who, extra = {}) =>
      value(updatedAt, who, { createdBy: who, ...extra });

    await assertFails(
      write(c, "families/shortinvite", {
        schemaVersion: 2,
        creator: "c",
        name: "x",
        invite: "too-short",
      }),
    );
    await assertFails(
      write(c, "families/wrongcreator", {
        schemaVersion: 2,
        creator: "someone-else",
        name: "x",
        invite: invite5,
      }),
    );

    const createFamily5 = writeBatch(c);
    createFamily5.set(doc(c, family5), {
      schemaVersion: 2,
      creator: "c",
      name: "stage5",
      invite: invite5,
      createdAt: serverTimestamp(),
    });
    createFamily5.set(doc(c, family5 + "/members/c"), {
      invite: invite5,
      joinedAt: serverTimestamp(),
    });
    await assertSucceeds(createFamily5.commit());
    await assertSucceeds(getDoc(doc(c, family5)));
    await assertFails(getDoc(doc(d, family5)));

    // Без секрета или с чужим секретом вступить нельзя.
    await assertFails(write(d, family5 + "/members/d", {}));
    await assertFails(write(d, family5 + "/members/d", { invite: randomUUID() }));
    await assertSucceeds(write(d, family5 + "/members/d", { invite: invite5 }));
    await assertSucceeds(getDoc(doc(d, family5)));

    // Оба участника имеют одинаковые права на книги и их состояния.
    await assertSucceeds(write(c, book5, valueFor(1, "c")));
    await assertSucceeds(write(d, book5, valueFor(2, "d")));
    await assertSucceeds(write(d, account5, valueFor(3, "d")));
    await assertSucceeds(write(c, book5 + "/categories/c5", valueFor(4, "c")));
    await assertSucceeds(getDoc(doc(d, account5)));

    // Архив: чтение членом разрешено, запись содержимого и оформления — нет.
    await assertSucceeds(write(c, book5, valueFor(5, "c", { archived: true })));
    await assertSucceeds(getDoc(doc(d, account5)));
    await assertFails(write(d, book5 + "/accounts/a6", valueFor(6, "d")));
    await assertSucceeds(write(d, book5, valueFor(7, "d", { archived: false })));

    // Корзина: член читает и может восстановить, содержимое писать нельзя.
    await assertSucceeds(write(c, book5, valueFor(8, "c", { deleted: true })));
    await assertFails(getDoc(doc(e, family5 + "/members/e")));
    await assertSucceeds(getDoc(doc(d, account5)));
    await assertFails(write(d, book5 + "/accounts/a7", valueFor(9, "d")));
    await assertSucceeds(write(d, book5, valueFor(10, "d", { deleted: false })));

    // Посторонний не читает ни книгу, ни содержимое, ни архив/корзину.
    await assertFails(getDoc(doc(e, book5)));
    await assertFails(getDocs(collection(e, book5 + "/accounts")));
    await assertFails(write(e, book5, valueFor(11, "e")));

    // Текущие правила не разрешают современной семье менять документ или удалять его.
    await assertFails(
      write(c, family5, {
        schemaVersion: 2,
        creator: "c",
        name: "renamed",
        invite: invite5,
      }),
    );
    await assertFails(deleteDoc(doc(c, family5)));

    // S10: конфигурацию минимальной версии читает только аутентифицированный
    // клиент, изменить её обычный участник не может.
    await env.withSecurityRulesDisabled(async (context) => {
      await setDoc(doc(context.firestore(), "config/app"), { minVersionCode: 4 });
    });
    await assertSucceeds(getDoc(doc(c, "config/app")));
    await assertFails(getDoc(doc(env.unauthenticatedContext().firestore(), "config/app")));
    await assertFails(write(c, "config/app", { minVersionCode: 5 }));

    // Выход: участник удаляет только свой member и после этого теряет доступ.
    const leaveFamily = "families/stage5leave";
    const leaveInvite = randomUUID();
    const g = db("g"),
      h = db("h");
    const createLeave = writeBatch(g);
    createLeave.set(doc(g, leaveFamily), {
      schemaVersion: 2,
      creator: "g",
      name: "leave",
      invite: leaveInvite,
    });
    createLeave.set(doc(g, leaveFamily + "/members/g"), { invite: leaveInvite });
    await assertSucceeds(createLeave.commit());
    await assertSucceeds(write(h, leaveFamily + "/members/h", { invite: leaveInvite }));
    const leaveBook = leaveFamily + "/ledgers/leavebook";
    await assertSucceeds(write(g, leaveBook, valueFor(20, "g")));
    await assertSucceeds(getDoc(doc(h, leaveBook)));
    await assertFails(deleteDoc(doc(h, leaveFamily + "/members/g")));
    await assertSucceeds(deleteDoc(doc(h, leaveFamily + "/members/h")));
    await assertFails(getDoc(doc(h, leaveFamily)));
    await assertFails(getDoc(doc(h, leaveBook)));
    await assertSucceeds(getDoc(doc(g, leaveBook)));

    console.log("STAGE5 RULES OK");

    // Этап 10: регистрация попытки импорта, дочерние документы до заголовка,
    // атомарное завершение и повтор того же файла под другим attemptId.
    const importerOwner = "backup-one";
    const importerMember = "backup-two";
    const importer = db(importerOwner);
    const importer2 = db(importerMember);
    const importerOutsider = db("backup-outsider");
    const backupFamily = "families/backup10";
    const backupFamilyInvite = randomUUID();
    const createBackupRulesFamily = writeBatch(importer);
    createBackupRulesFamily.set(doc(importer, backupFamily), {
      schemaVersion: 2,
      creator: importerOwner,
      name: "backup rules",
      invite: backupFamilyInvite,
    });
    createBackupRulesFamily.set(
      doc(importer, backupFamily + "/members/" + importerOwner),
      { invite: backupFamilyInvite },
    );
    await assertSucceeds(createBackupRulesFamily.commit());
    await assertSucceeds(
      write(importer2, backupFamily + "/members/" + importerMember, {
        invite: backupFamilyInvite,
      }),
    );
    await assertFails(getDoc(doc(importerOutsider, backupFamily)));
    const ordinaryBook10 = backupFamily + "/ledgers/ordinary10";
    await assertSucceeds(write(importer, ordinaryBook10, valueFor(500, importerOwner)));
    await assertSucceeds(
      write(
        importer,
        ordinaryBook10 + "/accounts/ordinary-account",
        valueFor(501, importerOwner),
      ),
    );

    const backupId = randomUUID();
    const statePath = backupFamily + "/backupImports/" + backupId;
    const digest = "a".repeat(64);
    const started = Date.now();
    const targetA = randomUUID();
    const targetB = randomUUID();
    const targetC = randomUUID();
    const sourceA = randomUUID();
    const sourceB = randomUUID();
    const namesA = { [sourceA]: "Book A (copy)", [sourceB]: "Book B (copy)" };
    const fieldsFor = (attempt, targets, names) => ({
      attempt,
      digest,
      started,
      names,
      targets,
      total: targets.length,
      next: 0,
      finished: null,
    });
    const attempt1 = randomUUID();
    const history1 = statePath + "/attempts/" + attempt1;
    const start1 = fieldsFor(attempt1, [targetA, targetB], namesA);
    await assertSucceeds(
      runTransaction(importer, async (tx) => {
        await tx.get(doc(importer, statePath));
        tx.set(doc(importer, statePath), start1);
        tx.set(doc(importer, history1), start1);
      }),
    );
    await assertSucceeds(getDoc(doc(importer2, statePath)));
    await assertSucceeds(getDoc(doc(importer2, history1)));
    await assertFails(getDoc(doc(importerOutsider, statePath)));
    await assertFails(getDoc(doc(importerOutsider, history1)));
    await assertFails(
      write(importerOutsider, statePath, start1),
    );
    await assertFails(
      write(
        importerOutsider,
        backupFamily + "/ledgers/" + targetA + "/accounts/outsider",
        valueFor(601, "backup-outsider", { backupId }),
      ),
    );

    // Некорректные initial-поля и попытка создать историю без состояния.
    const invalidAttempt = (patch) => ({
      attempt: randomUUID(),
      digest,
      started,
      names: { [sourceA]: "Only one" },
      targets: [targetA],
      total: 1,
      next: 0,
      finished: null,
      ...patch,
    });
    for (const invalid of [
      invalidAttempt({ targets: [], names: {}, total: 0 }),
      invalidAttempt({ names: { [sourceA]: "A", [sourceB]: "B" } }),
      invalidAttempt({ next: 1 }),
      invalidAttempt({ finished: serverTimestamp() }),
      invalidAttempt({ total: 1000001 }),
      invalidAttempt({ attempt: "not-a-uuid" }),
      invalidAttempt({ digest: "abc" }),
      invalidAttempt({ started: "now" }),
    ]) {
      await assertFails(
        write(
          importer,
          backupFamily + "/backupImports/" + randomUUID(),
          invalid,
        ),
      );
    }
    await assertFails(
      write(
        importer,
        backupFamily + "/backupImports/" + randomUUID() + "/attempts/" + randomUUID(),
        invalidAttempt({}),
      ),
    );

    // Первый пакет: владелец резервирует попытку и пишет дочерний документ.
    const childA = backupFamily + "/ledgers/" + targetA + "/accounts/import-child-a";
    await assertSucceeds(
      runTransaction(importer, async (tx) => {
        await tx.get(doc(importer, statePath));
        tx.set(
          doc(importer, childA),
          valueFor(602, importerOwner, { backupId, archived: false }),
        );
        tx.update(doc(importer, statePath), { next: 1 });
      }),
    );
    assert.equal(
      (await getDoc(doc(importer2, backupFamily + "/ledgers/" + targetA))).exists(),
      false,
    );
    await assertSucceeds(getDoc(doc(importer2, childA)));
    assert.deepEqual(
      (await getDocs(collection(importer2, backupFamily + "/ledgers"))).docs
        .map((d) => d.id)
        .sort(),
      ["ordinary10"],
    );
    // Пока попытка не завершена, её нельзя перезаписать другим attemptId.
    await assertFails(
      runTransaction(importer2, async (tx) => {
        await tx.get(doc(importer2, statePath));
        const nextAttempt = randomUUID();
        const next = fieldsFor(nextAttempt, [targetC], { [sourceA]: "C copy" });
        tx.set(doc(importer2, statePath), next);
      }),
    );
    // Раннее завершение и ранний заголовок запрещены.
    await assertFails(
      updateDoc(doc(importer, statePath), { finished: serverTimestamp() }),
    );
    await assertFails(
      write(
        importer,
        backupFamily + "/ledgers/" + targetA,
        valueFor(603, importerOwner, { backupId, archived: false }),
      ),
    );
    await assertFails(
      write(
        importer,
        backupFamily + "/ledgers/" + targetC + "/accounts/not-target",
        valueFor(604, importerOwner, { backupId }),
      ),
    );
    await assertFails(
      write(
        importer,
        backupFamily + "/ledgers/" + targetA + "/accounts/without-import",
        valueFor(605, importerOwner),
      ),
    );

    // Второй участник продолжает прерванную попытку с той же позиции.
    const childB = backupFamily + "/ledgers/" + targetB + "/accounts/import-child-b";
    await assertSucceeds(
      runTransaction(importer2, async (tx) => {
        await tx.get(doc(importer2, statePath));
        tx.set(
          doc(importer2, childB),
          valueFor(606, importerMember, { backupId, archived: false }),
        );
        tx.update(doc(importer2, statePath), { next: 2 });
      }),
    );

    // Завершение одной транзакцией: все заголовки, включая архивный, и обе отметки finished.
    await assertSucceeds(
      runTransaction(importer2, async (tx) => {
        await tx.get(doc(importer2, statePath));
        await tx.get(doc(importer2, history1));
        tx.set(
          doc(importer2, backupFamily + "/ledgers/" + targetA),
          valueFor(610, importerMember, { backupId, archived: false }),
        );
        tx.set(
          doc(importer2, backupFamily + "/ledgers/" + targetB),
          valueFor(611, importerMember, { backupId, archived: true }),
        );
        tx.update(doc(importer2, statePath), {
          next: 2,
          finished: serverTimestamp(),
        });
        tx.update(doc(importer2, history1), {
          next: 2,
          finished: serverTimestamp(),
        });
      }),
    );
    const finishedState = await getDoc(doc(importer2, statePath));
    const finishedHistory = await getDoc(doc(importer2, history1));
    assert.equal(finishedState.data().finished !== null, true);
    assert.equal(finishedHistory.data().finished !== null, true);
    await assertSucceeds(getDoc(doc(importer2, backupFamily + "/ledgers/" + targetA)));
    await assertSucceeds(getDoc(doc(importer2, backupFamily + "/ledgers/" + targetB)));
    await assertSucceeds(getDoc(doc(importer2, childA)));
    await assertSucceeds(getDoc(doc(importer2, childB)));
    await assertFails(getDoc(doc(importerOutsider, childA)));
    await assertFails(
      getDoc(doc(importerOutsider, backupFamily + "/ledgers/" + targetA)),
    );
    assert.deepEqual(
      (await getDocs(collection(importer2, backupFamily + "/ledgers"))).docs
        .map((d) => d.id)
        .sort(),
      ["ordinary10", targetA, targetB].sort(),
    );

    // Завершённые импортные документы и история неизменяемы; новые дочерние записи
    // с backupId после завершения запрещены.
    await assertFails(
      updateDoc(doc(importer, statePath), { finished: serverTimestamp() }),
    );
    await assertFails(
      updateDoc(doc(importer, history1), { finished: serverTimestamp() }),
    );
    await assertFails(
      write(
        importer,
        backupFamily + "/ledgers/" + targetC + "/accounts/after-finish",
        valueFor(612, importerOwner, { backupId }),
      ),
    );
    await assertFails(
      write(
        importer,
        backupFamily + "/ledgers/" + randomUUID(),
        valueFor(613, importerOwner, { backupId, archived: false }),
      ),
    );

    // Повтор того же backupId с другим attemptId разрешён только после finished
    // и с тем же digest; отпечаток другого файла запрещён.
    const otherAttempt = randomUUID();
    const otherFields = fieldsFor(otherAttempt, [targetC], {
      [sourceA]: "Book C (copy)",
    });
    await assertFails(
      runTransaction(importer2, async (tx) => {
        await tx.get(doc(importer2, statePath));
        tx.set(doc(importer2, statePath), {
          ...otherFields,
          digest: "b".repeat(64),
        });
      }),
    );
    const historyOther = statePath + "/attempts/" + otherAttempt;
    await assertSucceeds(
      runTransaction(importer2, async (tx) => {
        await tx.get(doc(importer2, statePath));
        tx.set(doc(importer2, statePath), otherFields);
        tx.set(doc(importer2, historyOther), otherFields);
      }),
    );
    await assertSucceeds(getDoc(doc(importer2, history1)));
    await assertFails(getDoc(doc(importerOutsider, historyOther)));

    // Обычная синхронизация в той же семье не изменилась.
    await assertSucceeds(
      write(importer2, ordinaryBook10, valueFor(700, importerMember, { archived: false })),
    );
    await assertSucceeds(
      write(
        importer2,
        ordinaryBook10 + "/accounts/ordinary-account-2",
        valueFor(701, importerMember, { changeGroupId: randomUUID() }),
      ),
    );
    await assertSucceeds(
      write(
        importer,
        ordinaryBook10 + "/categories/ordinary-category",
        valueFor(702, importerOwner),
      ),
    );
    await assertFails(
      write(
        importerOutsider,
        ordinaryBook10 + "/categories/ordinary-outsider",
        valueFor(703, "backup-outsider"),
      ),
    );
    console.log("STAGE10 RULES OK");
  } finally {
    await env.cleanup();
  }
}
main().catch((e) => {
  console.error(e);
  process.exitCode = 1;
});
