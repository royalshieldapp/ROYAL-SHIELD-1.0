const express = require('express');
const router = express.Router();
const nodemailer = require('nodemailer');
const { db } = require('../config/firebase');

// POST /api/business/quote
router.post('/quote', async (req, res) => {
    const {
        contactName,
        companyName,
        typeOfUse,
        devicesCount,
        region,
        features,
        email,
        phone,
        employees,
        requirements
    } = req.body;

    if (!email || typeof email !== 'string' || !email.includes('@')) {
        return res.status(400).json({ success: false, error: 'Valid email is required' });
    }

    const ticketId = 'Q-' + Date.now();
    const leadData = {
        ticketId,
        contactName: contactName || '',
        companyName: companyName || '',
        typeOfUse: typeOfUse || '',
        devicesCount: devicesCount || '',
        region: region || '',
        features: Array.isArray(features) ? features : [],
        email: email.trim(),
        phone: phone || '',
        employees: employees || '',
        requirements: requirements || '',
        createdAt: new Date().toISOString()
    };

    console.log('Received Business Quote Request:', { ticketId, email: leadData.email });

    // Persist to Firestore if initialized
    if (db) {
        try {
            await db.collection('business_quotes').doc(ticketId).set(leadData);
        } catch (dbError) {
            console.error('Failed to save business quote to Firestore:', dbError.message);
        }
    }

    // Dispatch email if SMTP settings are configured
    if (process.env.SMTP_HOST && process.env.SMTP_USER && process.env.SMTP_PASS) {
        try {
            const transporter = nodemailer.createTransport({
                host: process.env.SMTP_HOST,
                port: parseInt(process.env.SMTP_PORT || '587', 10),
                secure: process.env.SMTP_PORT === '465',
                auth: {
                    user: process.env.SMTP_USER,
                    pass: process.env.SMTP_PASS
                }
            });
            await transporter.sendMail({
                from: process.env.SMTP_USER,
                to: process.env.BUSINESS_LEAD_EMAIL || 'sales@royalshield.app',
                subject: `Royal Shield Business Quote: ${ticketId}`,
                text: `New quote request received:\nTicket: ${ticketId}\nEmail: ${leadData.email}\nDetails:\n${JSON.stringify(leadData, null, 2)}`
            });
        } catch (emailError) {
            console.warn('Failed to send lead email notification:', emailError.message);
        }
    }

    res.json({
        success: true,
        message: 'Quote request received successfully. Our team will contact you shortly.',
        ticketId
    });
});

module.exports = router;

