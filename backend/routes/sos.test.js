const { test } = require('node:test');
const assert = require('node:assert/strict');
const express = require('express');
const { randomUUID } = require('node:crypto');
const { PinpointSMSVoiceV2Client } = require('@aws-sdk/client-pinpoint-sms-voice-v2');
const { auth } = require('../config/firebase');

test('local SOS HTTP contract (no provider network)', async t => {
    const calls = [];
    let outcome = 'ok';
    t.mock.method(auth, 'verifyIdToken', async token => {
        if (token !== 'fixture') throw Error();
        return { uid: 'test-user' };
    });
    t.mock.method(PinpointSMSVoiceV2Client.prototype, 'send', async command => {
        calls.push(command.input);
        if (outcome === 'rejected') throw { $metadata: { httpStatusCode: 400 } };
        if (outcome === 'timeout') throw Error('timeout');
        return { MessageId: randomUUID() };
    });
    const app = express();
    app.use(express.json(), require('./sos'));
    const server = app.listen(0, '127.0.0.1');
    t.after(() => server.close());
    await new Promise(resolve => server.once('listening', resolve));
    const send = async (overrides = {}, token = 'fixture') => {
        const response = await fetch('http://127.0.0.1:' + server.address().port + '/alert', {
            method: 'POST',
            headers: { 'content-type': 'application/json', authorization: 'Bearer ' + token },
            body: JSON.stringify({ incidentId: randomUUID(), contacts: ['+12025550101'], ...overrides })
        });
        return { code: response.status, ...await response.json() };
    };
    delete process.env.SOS_ORIGINATION_IDENTITY;
    await t.test('authentication required', async () => assert.equal((await send({}, 'bad')).code, 401));
    await t.test('missing configuration never acknowledges submission', async () => {
        const r = await send();
        assert.equal(r.code, 503);
        assert.equal(r.success, false);
        assert.equal(r.notSubmitted, true);
    });
    process.env.AWS_REGION = 'us-east-1';
    process.env.SOS_ORIGINATION_IDENTITY = 'test-only';
    await t.test('rejects malformed or multiple numbers and invalid coordinates', async () => {
        for (const payload of [{ contacts: ['123'] }, { contacts: ['+12025550101', '+12025550102'] },
            { location: { lat: 91, lng: 0 } }, { incidentId: 'bad' }]) {
            assert.equal((await send(payload)).code, 400);
        }
        assert.equal(calls.length, 0);
    });
    await t.test('concurrent duplicates send once, accepts zero coordinates', async () => {
        const payload = { incidentId: randomUUID(), location: { lat: 0, lng: 0 }, note: 'untrusted' };
        const results = await Promise.all([send(payload), send(payload)]);
        assert.ok(results.every(r => r.code === 202 && r.status === 'accepted'));
        assert.equal(calls.length, 1);
        assert.match(calls[0].MessageBody, /q=0,0/);
        assert.doesNotMatch(calls[0].MessageBody, /untrusted/);
        await send({ ...payload, contacts: ['+12025550102'] });
        assert.equal(calls.length, 2);
    });
    await t.test('missing GPS does not fabricate coordinates', async () => {
        await send();
        assert.match(calls.at(-1).MessageBody, /Location unavailable/);
    });
    await t.test('provider rejection permits fallback, timeout does not', async () => {
        outcome = 'rejected';
        assert.equal((await send()).notSubmitted, true);
        outcome = 'timeout';
        const r = await send();
        assert.equal(r.success, false);
        assert.equal(r.notSubmitted, false);
    });
    await t.test('rate limit', async () => {
        for (let i = 0; i < 20; i++) await send({ contacts: [] });
        assert.equal((await send()).code, 429);
    });
});
