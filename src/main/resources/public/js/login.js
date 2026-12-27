// Login with a FIDO key. The addresses and texts are in data-... of the button.

function bytes(s)
{
  s = atob(s.replace(/-/g, '+').replace(/_/g, '/'));
  return Uint8Array.from(s, function (c) { return c.charCodeAt(0); });
}

function b64(b)
{
  return btoa(String.fromCharCode.apply(null, new Uint8Array(b))).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '');
}

function post(url, data)
{
  return fetch(url, { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(data) });
}

async function signIn(btn)
{
  var note = document.getElementById('login-note');
  btn.disabled = true;
  note.hidden  = true;
  try
  {
    if (!window.PublicKeyCredential) throw new Error(btn.dataset.https);
    var r = await post(btn.dataset.options, {});
    if (!r.ok) throw new Error(await r.text());
    var o = await r.json();
    var a = await navigator.credentials.get(
    {
      publicKey: { challenge: bytes(o.challenge), rpId: o.rpId, timeout: o.timeout, userVerification: o.userVerification }
    });
    r = await post(btn.dataset.verify,
    {
      id: a.id,
      rawId: b64(a.rawId),
      type: a.type,
      response:
      {
        authenticatorData: b64(a.response.authenticatorData),
        clientDataJSON: b64(a.response.clientDataJSON),
        signature: b64(a.response.signature),
        userHandle: a.response.userHandle ? b64(a.response.userHandle) : null
      }
    });
    if (!r.ok)
    {
      var t = await r.text();
      try { t = JSON.parse(t).reason; } catch (ignored) {}
      throw new Error(t);
    }
    location.href = btn.dataset.next;
  }
  catch (e)
  {
    var why = e.name === 'NotAllowedError' ? btn.dataset.cancelled : e.message;
    document.getElementById('login-error').textContent = btn.dataset.failed.replace('{0}', function () { return why; });
    note.hidden  = false;
    btn.disabled = false;
  }
}

var signInButton = document.getElementById('login-fido');
if (signInButton) signInButton.addEventListener('click', function () { signIn(signInButton); });
