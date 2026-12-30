// iSport Tunisie. Only the iSport API determines the recipient and verification code.
function doPost(e) {
  const reject = () => ContentService.createTextOutput('rejected');
  try {
    const ticket = JSON.parse(e.postData.contents).ticket;
    if (typeof ticket !== 'string' || !/^[A-Za-z0-9_-]{43}$/.test(ticket)) return reject();
    const reply = UrlFetchApp.fetch('https://isport-equipe3-9498.pages.dev/api/auth/mail/deliver', {
      method: 'post', contentType: 'application/json', payload: JSON.stringify({ticket}),
      muteHttpExceptions: true, followRedirects: false
    });
    if (reply.getResponseCode() !== 200) return reject();
    const proof = JSON.parse(reply.getContentText());
    if (typeof proof.email !== 'string' || !/^[a-zA-Z0-9._%+'-]{1,64}@[a-zA-Z0-9.-]+\.[a-zA-Z]{2,63}$/.test(proof.email)) return reject();
    if (typeof proof.code !== 'string' || !/^[0-9]{6}$/.test(proof.code) || proof.expires <= Date.now()) return reject();
    MailApp.sendEmail({
      to: proof.email, name: 'iSport Tunisie', subject: 'Ton code de vérification iSport',
      body: 'Bonjour,\n\nTon code iSport est ' + proof.code + '. Il est valable 10 minutes, une seule fois.\n\nSaisis-le uniquement sur le site iSport. Ne le communique à personne. Si tu n’as pas demandé ce code, ignore ce message.\n\nL’équipe iSport Tunisie'
    });
    return ContentService.createTextOutput('sent');
  } catch (_) {
    return reject();
  }
}
