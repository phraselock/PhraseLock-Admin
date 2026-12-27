// SmartCards: QR code and P12 file of a certificate. The addresses and texts are in data-... of the buttons.

function showError(btn, e)
{
  alert(btn.dataset.error.replace('{0}', function () { return e.message; }));
}

function downloadP12(btn)
{
  var upn = btn.dataset.upn;
  var pw  = prompt(btn.dataset.question);
  if (!pw) return;
  fetch(btn.dataset.url,
    {
      method: 'POST',
      headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
      body: new URLSearchParams({ serial: btn.dataset.serial, password: pw })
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
    .catch(function (e) { showError(btn, e); });
}

function genEnrollQR(btn)
{
  var ttl = parseInt(document.getElementById('qr-ttl').value, 10) || 1;
  fetch(btn.dataset.url + '?serial=' + encodeURIComponent(btn.dataset.serial) + '&ttl=' + ttl)
    .then(function (r) { return r.ok ? r.json() : r.text().then(function (t) { throw new Error(t); }); })
    .then(function (d)
    {
      var img = document.getElementById('enroll-qr');
      img.src = 'data:image/png;base64,' + d.png;
      img.style.display = 'block';
      document.getElementById('enroll-json').textContent = JSON.stringify(d.payload, null, 2);
      var e = new Date(Date.now() + ttl * 60000);
      var end = document.getElementById('enroll-exp');
      end.textContent = end.dataset.text.replace('{0}', e.toLocaleString());
      openDialog('qr-modal');
    })
    .catch(function (e) { showError(btn, e); });
}

document.querySelectorAll('.cert-qr').forEach(function (btn)
{
  btn.addEventListener('click', function () { genEnrollQR(btn); });
});
document.querySelectorAll('.cert-p12').forEach(function (btn)
{
  btn.addEventListener('click', function () { downloadP12(btn); });
});
