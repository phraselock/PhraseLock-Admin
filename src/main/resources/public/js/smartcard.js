// SmartCards: QR code and P12 file of a certificate. The addresses are in data-url of the buttons.

function downloadP12(url, serial, upn)
{
  var pw = prompt('Password for the PKCS#12 of ' + upn + ':');
  if (!pw) return;
  fetch(url,
    {
      method: 'POST',
      headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
      body: new URLSearchParams({ serial: serial, password: pw })
    })
    .then(function (r) { return r.ok ? r.blob() : r.text().then(function (t) { throw new Error(t); }); })
    .then(function (b)
    {
      var a = document.createElement('a');
      a.href = URL.createObjectURL(b);
      a.download = upn + '.p12';
      a.click();
      URL.revokeObjectURL(a.href);
    })
    .catch(function (e) { alert('Error: ' + e.message); });
}

function genEnrollQR(url, serial)
{
  var ttl = parseInt(document.getElementById('qr-ttl').value, 10) || 1;
  fetch(url + '?serial=' + encodeURIComponent(serial) + '&ttl=' + ttl)
    .then(function (r) { return r.ok ? r.json() : r.text().then(function (t) { throw new Error(t); }); })
    .then(function (d)
    {
      var img = document.getElementById('enroll-qr');
      img.src = 'data:image/png;base64,' + d.png;
      img.style.display = 'block';
      document.getElementById('enroll-json').textContent = JSON.stringify(d.payload, null, 2);
      var e = new Date(Date.now() + ttl * 60000);
      document.getElementById('enroll-exp').textContent = 'Valid until ' + e.toLocaleString();
      openDialog('qr-modal');
    })
    .catch(function (e) { alert('Error: ' + e.message); });
}

document.querySelectorAll('.cert-qr').forEach(function (btn)
{
  btn.addEventListener('click', function () { genEnrollQR(btn.dataset.url, btn.dataset.serial); });
});
document.querySelectorAll('.cert-p12').forEach(function (btn)
{
  btn.addEventListener('click', function () { downloadP12(btn.dataset.url, btn.dataset.serial, btn.dataset.upn); });
});
