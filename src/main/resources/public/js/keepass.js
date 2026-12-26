// KeePass users: preview of the JSON, QR code and Clone. The signature key and the service UUID are in data-... of the preview.

function currentTags()
{
  return document.getElementById('f-tags').value.split('\n')
    .map(function (t) { return t.trim(); })
    .filter(function (t) { return t.length > 0; });
}

function updatePreview()
{
  var preview = document.getElementById('jsonPreview');
  var obj =
  {
    bes:
    {
      protokol: 'KDBX_V4',
      name: document.getElementById('f-qrlabel').value,
      serveruuid: preview.dataset.uuid,
      tags: currentTags(),
      service_sign: { publ_x: preview.dataset.x, publ_y: preview.dataset.y }
    }
  };
  preview.textContent = JSON.stringify(obj, null, 2);
}

function generateQR(url)
{
  var img = document.getElementById('qrImage');
  img.src = url + '?name=' + encodeURIComponent(document.getElementById('f-qrlabel').value) +
    '&tags=' + encodeURIComponent(currentTags().join(','));
  img.style.display = 'block';
  updatePreview();
  openDialog('qr-modal');
}

/** The form becomes a new entry with the same values; the email has to be another one. */
function cloneEntry()
{
  document.getElementById('f-id').value    = '';
  document.getElementById('f-email').value = '';
  document.getElementById('f-email').focus();
}

document.getElementById('f-qrlabel').addEventListener('input', updatePreview);
document.getElementById('f-tags').addEventListener('input', updatePreview);
document.getElementById('keepass-qr').addEventListener('click', function (e) { generateQR(e.currentTarget.dataset.url); });

var cloneButton = document.getElementById('keepass-clone');
if (cloneButton) cloneButton.addEventListener('click', cloneEntry);

updatePreview();
