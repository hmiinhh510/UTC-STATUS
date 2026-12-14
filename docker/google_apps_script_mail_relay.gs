/**
 * Google Apps Script HTTPS Mail Relay cho UTH STATUS.
 * Deploy dạng Web App (Execute as: Me, Who has access: Anyone) và gắn URL vào UTH_MAIL_WEBHOOK_URL.
 */
const RELAY_SECRET = 'REPLACE_WITH_STRONG_RANDOM_SECRET';

function jsonResponse(payload) {
  return ContentService
    .createTextOutput(JSON.stringify(payload))
    .setMimeType(ContentService.MimeType.JSON);
}

function doPost(e) {
  try {
    const raw = (e && e.postData && e.postData.contents) ? e.postData.contents : '{}';
    const data = JSON.parse(raw);

    if (!RELAY_SECRET || data.secret !== RELAY_SECRET) {
      return jsonResponse({ ok: false, error: 'Unauthorized relay secret.' });
    }

    const toEmail = String(data.to_email || '').trim();
    const subject = String(data.subject || '').trim();
    const textBody = String(data.text || '');
    const htmlBody = String(data.html || '');

    if (!toEmail || !subject) {
      return jsonResponse({ ok: false, error: 'Missing required email fields.' });
    }

    MailApp.sendEmail({
      to: toEmail,
      subject: subject,
      body: textBody || 'UTH STATUS OTP',
      htmlBody: htmlBody || undefined,
      name: 'UTH STATUS'
    });

    return jsonResponse({ ok: true });
  } catch (err) {
    return jsonResponse({ ok: false, error: String(err) });
  }
}
