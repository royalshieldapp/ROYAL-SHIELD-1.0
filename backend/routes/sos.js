const express = require('express');
const { createHash } = require('node:crypto');
const rateLimit = require('express-rate-limit');
const { PinpointSMSVoiceV2Client, SendTextMessageCommand } = require('@aws-sdk/client-pinpoint-sms-voice-v2');
const { auth } = require('../config/firebase');

const router = express.Router();
const incidents = new Map();
const ttl = 15 * 60 * 1000;
const cleanup = setInterval(() => {
    for (const [key, entry] of incidents) {
        if (entry.expires <= Date.now()) incidents.delete(key);
    }
}, 60000);
cleanup.unref();

let client;
async function dispatch(to, body) {
    client ||= new PinpointSMSVoiceV2Client({ region: process.env.AWS_REGION, maxAttempts: 1 });
    const command = new SendTextMessageCommand({
        DestinationPhoneNumber: to,
        OriginationIdentity: process.env.SOS_ORIGINATION_IDENTITY,
        ConfigurationSetName: process.env.SOS_CONFIGURATION_SET || undefined,
        MessageType: 'TRANSACTIONAL',
        MessageBody: body
    });
    try {
        const result = await client.send(command, { abortSignal: AbortSignal.timeout(7000) });
        return result.MessageId ? 'accepted' : 'unknown';
    } catch (error) {
        const status = error.$metadata?.httpStatusCode;
        if (error.name === 'CredentialsProviderError' || [400, 401, 403, 404, 429].includes(status)) {
            return 'rejected';
        }
        return 'unknown';
    }
}

async function authenticate(req, res, next) {
    const token = /^Bearer (\S+)$/i.exec(req.get('authorization') || '')?.[1];
    if (!auth || !token) return res.status(401).json({ success: false, notSubmitted: true });
    try {
        const claims = await auth.verifyIdToken(token);
        if (!claims.uid || claims.firebase?.sign_in_provider === 'anonymous') {
            return res.status(403).json({ success: false, notSubmitted: true });
        }
        req.sosUid = claims.uid;
    } catch {
        return res.status(401).json({ success: false, notSubmitted: true });
    }
    next();
}

const limit = rateLimit({
    windowMs: ttl, max: 20, keyGenerator: req => req.sosUid,
    message: { success: false, notSubmitted: true }
});

// One recipient per request so Android can fall back without duplicating accepted messages.
router.post('/alert', authenticate, limit, async (req, res) => {
    const { location, type = 'EMERGENCY', contacts, incidentId } = req.body || {};
    const validLocation = location == null || (
        Number.isFinite(location.lat) && Math.abs(location.lat) <= 90 &&
        Number.isFinite(location.lng) && Math.abs(location.lng) <= 180
    );
    if (!validLocation || !['EMERGENCY', 'IMPACT', 'MEDICAL', 'FIRE'].includes(type) ||
        typeof incidentId !== 'string' || !/^[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}$/i.test(incidentId) ||
        !Array.isArray(contacts) || contacts.length !== 1 || typeof contacts[0] !== 'string' ||
        !/^\+[1-9]\d{6,14}$/.test(contacts[0])) {
        return res.status(400).json({ success: false, notSubmitted: true });
    }
    if (!process.env.AWS_REGION || !process.env.SOS_ORIGINATION_IDENTITY) {
        return res.status(503).json({ success: false, notSubmitted: true, smsSent: 0 });
    }
    const key = createHash('sha256').update(JSON.stringify([req.sosUid, incidentId, contacts[0]])).digest('hex');
    const position = location ? 'Last known location: https://maps.google.com/?q=' + location.lat + ',' + location.lng :
        'Location unavailable.';
    const body = 'Royal Shield SOS (' + type + '): A trusted contact needs help. Please check on them. ' + position;
    if (!incidents.has(key)) {
        incidents.set(key, { expires: Date.now() + ttl, result: dispatch(contacts[0], body).catch(() => 'unknown') });
    }
    const status = await incidents.get(key).result;
    const accepted = status === 'accepted';
    return res.status(accepted ? 202 : 502).json({
        incidentId, success: accepted, smsSent: accepted ? 1 : 0, status, notSubmitted: status === 'rejected'
    });
});

module.exports = router;
