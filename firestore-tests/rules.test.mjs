// Run with: cd firestore-tests && npm install && npm test   (needs Java 11+ on PATH)
// Local verification of ChatApp firestore.rules using the Firestore emulator.
import { readFileSync } from 'node:fs';
import {
  initializeTestEnvironment, assertSucceeds, assertFails,
} from '@firebase/rules-unit-testing';
import {
  doc, getDoc, setDoc, collection, getDocs, query, where, orderBy, writeBatch,
  serverTimestamp, updateDoc, deleteDoc,
} from 'firebase/firestore';

const rulesPath = process.argv[2] ?? new URL("../firestore.rules", import.meta.url);
const env = await initializeTestEnvironment({
  projectId: 'demo-chatapp',
  firestore: { rules: readFileSync(rulesPath, 'utf8'), host: '127.0.0.1', port: 8080 },
});

// Firebase UIDs sorted so that alice < bob.
const A = 'aliceUid0001', B = 'bobUid000002', C = 'carolUid0003';
const convId = [A, B].sort().join('_');
const db = (uid, email) => env.authenticatedContext(uid, { email }).firestore();
const alice = db(A, 'alice@example.com');
const bob = db(B, 'bob@example.com');
const carol = db(C, 'carol@example.com');
const anon = env.unauthenticatedContext().firestore();

let passed = 0, failed = 0;
async function check(name, fn) {
  try { await fn(); passed++; console.log('PASS', name); }
  catch (e) { failed++; console.log('FAIL', name, '-', e.message); }
}

function sendBatch(fs, from, to, text, extra = {}) {
  const b = writeBatch(fs);
  const participants = [from, to].sort();
  b.set(doc(fs, 'conversations', convId), {
    participants, lastMessage: text, lastSenderId: from, updatedAt: serverTimestamp(),
  }, { merge: true });
  b.set(doc(collection(fs, 'conversations', convId, 'messages')), {
    senderId: from, receiverId: to, message: text, timestamp: serverTimestamp(), ...extra,
  });
  return b.commit();
}

// Seed a Lab 4 legacy profile for carol (only combined name).
await env.withSecurityRulesDisabled(async (ctx) => {
  await setDoc(doc(ctx.firestore(), 'users', C), { name: 'Carol Legacy', email: 'carol@example.com', image: '' });
});

// --- profiles
await check('owner writes own profile with first/last names', () =>
  assertSucceeds(setDoc(doc(alice, 'users', A), { firstName: 'Alice', lastName: 'A', name: 'Alice A', email: 'alice@example.com', image: '', createdAt: serverTimestamp() })));
await check('owner reads own private profile', () => assertSucceeds(getDoc(doc(alice, 'users', A))));
await check('other user cannot read private profile', () => assertFails(getDoc(doc(bob, 'users', A))));
await check('legacy owner can still read own profile', () => assertSucceeds(getDoc(doc(carol, 'users', C))));
await check('cannot write someone else\'s profile', () => assertFails(setDoc(doc(bob, 'users', A), { name: 'x' })));

// --- directory
const card = (f, l) => ({ firstName: f, lastName: l, name: `${f} ${l}`.trim(), image: '', updatedAt: serverTimestamp() });
await check('publish own public card', () => assertSucceeds(setDoc(doc(alice, 'publicProfiles', A), card('Alice', 'A'))));
await check('publish bob card', () => assertSucceeds(setDoc(doc(bob, 'publicProfiles', B), card('Bob', 'B'))));
await check('legacy user publishes card from combined name', () => assertSucceeds(setDoc(doc(carol, 'publicProfiles', C), card('', 'Carol Legacy'))));
await check('card rejects extra fields like email', () => assertFails(setDoc(doc(alice, 'publicProfiles', A), { ...card('Alice', 'A'), email: 'alice@example.com' })));
await check('cannot publish card for another uid', () => assertFails(setDoc(doc(bob, 'publicProfiles', A), card('Evil', 'X'))));
await check('signed-in user gets a card by uid', () => assertSucceeds(getDoc(doc(bob, 'publicProfiles', A))));
await check('cannot list public cards', () => assertFails(getDocs(collection(bob, 'publicProfiles'))));
await check('anonymous cannot get a card', () => assertFails(getDoc(doc(anon, 'publicProfiles', A))));

await check('claim own lowercase email lookup', () => assertSucceeds(setDoc(doc(alice, 'emailLookup', 'alice@example.com'), { userId: A, updatedAt: serverTimestamp() })));
await check('bob claims own email lookup', () => assertSucceeds(setDoc(doc(bob, 'emailLookup', 'bob@example.com'), { userId: B, updatedAt: serverTimestamp() })));
await check('cannot claim someone else\'s email', () => assertFails(setDoc(doc(bob, 'emailLookup', 'alice@example.com'), { userId: B, updatedAt: serverTimestamp() })));
await check('cannot point own email at another uid', () => assertFails(setDoc(doc(bob, 'emailLookup', 'bob@example.com'), { userId: A, updatedAt: serverTimestamp() })));
await check('exact email get works', () => assertSucceeds(getDoc(doc(bob, 'emailLookup', 'alice@example.com'))));
await check('email lookup cannot be listed', () => assertFails(getDocs(collection(bob, 'emailLookup'))));
await check('anonymous cannot look up email', () => assertFails(getDoc(doc(anon, 'emailLookup', 'alice@example.com'))));

// --- conversations and messages
await check('alice sends to bob (batch: summary + message)', () => assertSucceeds(sendBatch(alice, A, B, 'Hello Bob')));
await check('bob replies to alice', () => assertSucceeds(sendBatch(bob, B, A, 'Welcome to new world!')));
await check('alice reads conversation doc', () => assertSucceeds(getDoc(doc(alice, 'conversations', convId))));
await check('bob reads messages ordered by timestamp', async () => {
  const snap = await assertSucceeds(getDocs(query(collection(bob, 'conversations', convId, 'messages'), orderBy('timestamp'))));
  if (snap.size !== 2) throw new Error('expected 2 messages, got ' + snap.size);
  const fields = Object.keys(snap.docs[0].data()).sort().join(',');
  if (fields !== 'message,receiverId,senderId,timestamp') throw new Error('fields ' + fields);
});
await check('participant lists own conversations (array-contains)', () =>
  assertSucceeds(getDocs(query(collection(bob, 'conversations'), where('participants', 'array-contains', B)))));
await check('third account cannot get the conversation', () => assertFails(getDoc(doc(carol, 'conversations', convId))));
await check('third account cannot read messages', () => assertFails(getDocs(collection(carol, 'conversations', convId, 'messages'))));
await check('third account cannot query others\' conversations', () =>
  assertFails(getDocs(query(collection(carol, 'conversations'), where('participants', 'array-contains', A)))));
await check('unfiltered conversation list denied', () => assertFails(getDocs(collection(alice, 'conversations'))));
await check('third account cannot post into the conversation', () => assertFails(sendBatch(carol, C, B, 'intrude')));
await check('spoofed senderId rejected', () => assertFails(sendBatch(alice, B, A, 'pretend to be bob')));
await check('receiver must be the other participant', () => assertFails((() => {
  const b = writeBatch(alice);
  b.set(doc(collection(alice, 'conversations', convId, 'messages')), { senderId: A, receiverId: C, message: 'x', timestamp: serverTimestamp() });
  return b.commit();
})()));
await check('blank message rejected', () => assertFails(sendBatch(alice, A, B, '   ')));
await check('message over 2000 chars rejected', () => assertFails(sendBatch(alice, A, B, 'x'.repeat(2001))));
await check('client-chosen timestamp rejected', () => assertFails((() => {
  const b = writeBatch(alice);
  b.set(doc(collection(alice, 'conversations', convId, 'messages')), { senderId: A, receiverId: B, message: 'x', timestamp: new Date(0) });
  return b.commit();
})()));
await check('extra message fields rejected', () => assertFails(sendBatch(alice, A, B, 'hi', { senderName: 'x' })));
await check('messages cannot be edited', async () => {
  const snap = await getDocs(collection(alice, 'conversations', convId, 'messages'));
  await assertFails(updateDoc(snap.docs[0].ref, { message: 'edited' }));
});
await check('messages cannot be deleted', async () => {
  const snap = await getDocs(collection(alice, 'conversations', convId, 'messages'));
  await assertFails(deleteDoc(snap.docs[0].ref));
});
await check('conversation participants must match the ID', () => assertFails(setDoc(doc(alice, 'conversations', convId), {
  participants: [A, C], lastMessage: 'x', lastSenderId: A, updatedAt: serverTimestamp() })));
await check('reversed (unsorted) conversation ID denied', () => assertFails(getDoc(doc(alice, 'conversations', `${B}_${A}`))));
await check('anonymous cannot read messages', () => assertFails(getDocs(collection(anon, 'conversations', convId, 'messages'))));
await check('FCM device docs remain owner-only', async () => {
  await assertSucceeds(setDoc(doc(alice, 'users', A, 'devices', 'install1'), { fcmToken: 't', platform: 'android', updatedAt: serverTimestamp() }));
  await assertFails(getDoc(doc(bob, 'users', A, 'devices', 'install1')));
});

console.log(`\n${passed} passed, ${failed} failed`);
await env.cleanup();
process.exit(failed ? 1 : 0);
