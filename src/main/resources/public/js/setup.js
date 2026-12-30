// Page Setup while plp-admin restarts: waits until it answers again, then opens the page.
//
// It first has to be gone: until then the old process answers. The restart ends it half a second after this page was sent.

var FIRST_WAIT_MS = 2500;
var POLL_MS       = 1000;
var TIMEOUT_MS    = 90000;

var note  = document.getElementById('restarting');
var start = Date.now();

async function check()
{
  try
  {
    // 401: the session has ended, the page then leads to the login
    var response = await fetch(note.dataset.page, {cache: 'no-store'});
    if (response.ok || response.status === 401)
    {
      location.replace(note.dataset.next);
      return;
    }
  }
  catch (ignored)
  {
    // not reachable yet
  }
  if (Date.now() - start > TIMEOUT_MS) note.textContent = note.dataset.failed;
  else                                 setTimeout(check, POLL_MS);
}

setTimeout(check, FIRST_WAIT_MS);
