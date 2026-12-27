const { initializeApp, getApps, cert } = require('firebase-admin/app');
const { getFirestore, FieldValue } = require('firebase-admin/firestore');
const { getAuth } = require('firebase-admin/auth');

let app;
try {
    const json = process.env.FIREBASE_SERVICE_ACCOUNT_JSON;
    app = getApps()[0] || (json ? initializeApp({ credential: cert(JSON.parse(json)) }) : initializeApp());
} catch {
    console.error('Firebase initialization failed. Check server credentials.');
}

module.exports = {
    db: app ? getFirestore(app) : null,
    auth: app ? getAuth(app) : null,
    FieldValue
};
