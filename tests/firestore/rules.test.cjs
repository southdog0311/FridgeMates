const { readFileSync } = require('node:fs');
const { resolve } = require('node:path');
const { test, before, after, beforeEach } = require('node:test');
const assert = require('node:assert/strict');
const { randomUUID } = require('node:crypto');
const { initializeTestEnvironment, assertSucceeds, assertFails } = require('@firebase/rules-unit-testing');
const { doc, setDoc, getDoc, updateDoc, runTransaction, arrayUnion, deleteDoc } = require('firebase/firestore');

const group = 'a'.repeat(32);
const other = 'b'.repeat(32);
const today = Math.floor((Date.now() + 28800000) / 86400000);
const path = `groups/${group}/foods/milk`;
let env;
let owner;
let member;
let outsider;
let admin;

function food(overrides = {}) {
    return { ownerId: 'owner', name: 'Milk', ownerName: 'Owner', location: 'Shelf',
        expiryDay: today + 2, shared: true, quantity: 2, photo: '', state: 'active', history: [],
        ...overrides };
}
function change(current, actor, kind = 'TAKE', overrides = {}) {
    const quantity = current.quantity ?? 1;
    const amount = kind === 'TAKE' ? 1 : quantity;
    const remaining = quantity - amount;
    const event = { operationId: randomUUID(), actorId: actor, actorName: actor,
        kind, quantity: amount, atMillis: Date.now(), ...overrides };
    return { quantity: remaining, state: remaining ? 'active' : (kind === 'DISCARD' ? 'discarded' : 'eaten'),
        history: [...(current.history ?? []), event] };
}
before(async () => {
    env = await initializeTestEnvironment({ projectId: 'demo-fridgemates',
        firestore: { host: '127.0.0.1', port: 8089,
            rules: readFileSync(resolve(__dirname, '../../firestore.rules'), 'utf8') } });
    owner = env.authenticatedContext('owner').firestore();
    member = env.authenticatedContext('member').firestore();
    outsider = env.authenticatedContext('outsider').firestore();
    admin = env.authenticatedContext('admin').firestore();
});
beforeEach(async () => {
    await env.clearFirestore();
    await env.withSecurityRulesDisabled(async context => {
        const db = context.firestore();
        await setDoc(doc(db, `groups/${group}`), { name: 'Lab', adminId: 'admin', members: ['admin', 'owner', 'member'] });
        await setDoc(doc(db, `groups/${other}`), { name: 'Other', adminId: 'outsider', members: ['outsider'] });
        await setDoc(doc(db, path), food());
    });
});
after(async () => { if (env) await env.cleanup(); });

test('only group members read food', async () => {
    await assertSucceeds(getDoc(doc(member, path)));
    await assertFails(getDoc(doc(outsider, path)));
    await assertFails(getDoc(doc(env.unauthenticatedContext().firestore(), path)));
});
test('invitation allows self join but forbids adding a different account or changing admin', async () => {
    await assertFails(updateDoc(doc(member, `groups/${group}`), { members: arrayUnion('outsider') }));
    await assertFails(updateDoc(doc(member, `groups/${group}`), { adminId: 'member' }));
    await assertSucceeds(updateDoc(doc(outsider, `groups/${group}`), { members: arrayUnion('outsider') }));
    await assertSucceeds(getDoc(doc(outsider, path)));
});
test('member takes shared food with an append-only authenticated record', async () => {
    const next = change(food(), 'member');
    await assertSucceeds(updateDoc(doc(member, path), next));
    assert.equal((await getDoc(doc(owner, path))).data().quantity, 1);
    await assertFails(updateDoc(doc(member, path), { ...next, history: [] }));
    await assertFails(updateDoc(doc(owner, path), { history: [] }));
});
test('private food cannot be taken by another member', async () => {
    await updateDoc(doc(owner, path), { shared: false });
    await assertFails(updateDoc(doc(member, path), change(food({ shared: false }), 'member')));
    await assertSucceeds(updateDoc(doc(owner, path), change(food({ shared: false }), 'owner')));
});
test('stock cannot be increased or consumed without a record', async () => {
    await assertFails(updateDoc(doc(owner, path), { quantity: 3 }));
    await assertFails(updateDoc(doc(member, path), { quantity: 1 }));
    await assertFails(updateDoc(doc(member, path), change(food(), 'member', 'TAKE', { actorId: 'owner' })));
    await assertFails(updateDoc(doc(member, path), change(food(), 'member', 'TAKE', { quantity: 2 })));
    await assertFails(updateDoc(doc(member, path), change(food(), 'member', 'TAKE', { atMillis: 0 })));
});
test('members cannot edit metadata, owner can without rewriting history', async () => {
    await assertFails(updateDoc(doc(member, path), { name: 'Changed' }));
    await assertSucceeds(updateDoc(doc(owner, path), { name: 'Changed', photo: 'small-thumbnail' }));
    await assertFails(updateDoc(doc(owner, path), { photo: 'x'.repeat(80001) }));
    await assertFails(updateDoc(doc(owner, path), { ownerId: 'member' }));
});
test('owner finishes food and archived records cannot be consumed or revived', async () => {
    await assertFails(updateDoc(doc(member, path), change(food(), 'member', 'EAT')));
    const result = change(food(), 'owner', 'EAT');
    await assertSucceeds(updateDoc(doc(owner, path), result));
    await assertFails(updateDoc(doc(owner, path), { state: 'active', quantity: 2 }));
    await assertFails(updateDoc(doc(member, path), change({ ...food(), ...result }, 'member')));
});
test('admin can discard and delete expired food only', async () => {
    await assertFails(updateDoc(doc(admin, path), change(food(), 'admin', 'DISCARD')));
    await assertFails(deleteDoc(doc(admin, path)));
    await updateDoc(doc(owner, path), { expiryDay: today - 1 });
    await assertSucceeds(updateDoc(doc(admin, path), change(food(), 'admin', 'DISCARD')));
    await assertSucceeds(deleteDoc(doc(admin, path)));
});
test('legacy food defaults to one portion and supports new operations', async () => {
    const legacy = food();
    for (const field of ['quantity', 'photo', 'state', 'history']) delete legacy[field];
    await env.withSecurityRulesDisabled(context => setDoc(doc(context.firestore(), path), legacy));
    await assertSucceeds(updateDoc(doc(member, path), change(legacy, 'member')));
    assert.equal((await getDoc(doc(owner, path))).data().state, 'eaten');
});
test('simultaneous clients cannot consume the last portion twice', async () => {
    await env.withSecurityRulesDisabled(context => setDoc(doc(context.firestore(), path), food({ quantity: 1 })));
    async function take(db, actor) {
        return runTransaction(db, async transaction => {
            const ref = doc(db, path);
            const current = (await transaction.get(ref)).data();
            if (current.state !== 'active' || current.quantity < 1) throw new Error('Out of stock');
            transaction.update(ref, change(current, actor));
        });
    }
    const results = await Promise.allSettled([take(owner, 'owner'), take(member, 'member')]);
    assert.equal(results.filter(result => result.status === 'fulfilled').length, 1);
    const saved = (await getDoc(doc(owner, path))).data();
    assert.equal(saved.quantity, 0);
    assert.equal(saved.history.length, 1);
});

test('only admin rotates invitations, expires legacy access and transfers to a member', async () => {
    const token = 'c'.repeat(32);
    const ref = db => doc(db, 'groups/' + group);
    await assertFails(updateDoc(ref(member), {invite: token, until: Date.now()+600000}));
    await assertSucceeds(updateDoc(ref(admin), {invite: token, until: Date.now()+600000}));
    await assertFails(getDoc(ref(outsider)));
    await assertFails(updateDoc(ref(outsider), {members: arrayUnion('outsider')}));
    const join = key => {
        const batch = require('firebase/firestore').writeBatch(outsider);
        batch.set(doc(outsider,'groups/'+group+'/proofs/outsider'), {token:key});
        batch.update(ref(outsider), {members:arrayUnion('outsider')});
        return batch.commit();
    };
    await assertFails(join('bad'));
    await assertSucceeds(join(token));
    await assertSucceeds(updateDoc(ref(admin), {members:['admin','member','owner'],invite:'d'.repeat(32),until:Date.now()+600000}));
    await assertFails(join(token));
    await assertFails(updateDoc(ref(admin), {adminId:'outsider'}));
    await assertSucceeds(updateDoc(ref(admin), {adminId:'member'}));
    await assertFails(updateDoc(ref(admin), {adminId:'admin'}));
});
test('board isolates identities, shopping claims and admin notices', async () => {
    const ref = (db,id) => doc(db,'groups/'+group+'/board/'+id);
    let item = {kind:'buy',text:'Milk',value:'open',author:'owner',at:Date.now()};
    await assertSucceeds(setDoc(ref(owner,'buy_1'),item));
    await assertFails(getDoc(ref(outsider,'buy_1')));
    await assertSucceeds(setDoc(ref(member,'buy_1'),{...item,value:'claimed',author:'member'}));
    await assertFails(setDoc(ref(owner,'buy_1'),{...item,value:'done'}));
    await assertSucceeds(setDoc(ref(member,'buy_1'),{...item,value:'done',author:'member'}));
    await assertFails(setDoc(ref(owner,'profile_member'),{...item,kind:'profile'}));
    await assertFails(setDoc(ref(owner,'notice_1'),{...item,kind:'notice'}));
    await assertSucceeds(setDoc(ref(admin,'notice_1'),{...item,author:'admin',kind:'notice'}));
});
test('trash is reversible and undo only reverses latest own action', async () => {
    await assertFails(updateDoc(doc(member,path),{trashed:true}));
    await assertSucceeds(updateDoc(doc(owner,path),{trashed:true}));
    await assertFails(updateDoc(doc(member,path),change(food(),'member')));
    await assertSucceeds(updateDoc(doc(owner,path),{trashed:false}));
    const next = change(food(),'member');
    await updateDoc(doc(member,path), next);
    const undo = {...next.history[0],kind:'UNDO',operationId:randomUUID()};
    const result = {quantity:2,state:'active',history:[...next.history,undo]};
    await assertFails(updateDoc(doc(owner,path),result));
    await assertFails(updateDoc(doc(member,path),{...result,quantity:3}));
    await assertSucceeds(updateDoc(doc(member,path),result));
});
